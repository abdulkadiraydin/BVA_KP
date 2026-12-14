package com.bvakp.automation.tests.openData;

import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.config.TestDataConfig;
import com.bvakp.automation.flows.avpFlows.OpenDataCreateFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataPublishFlow;
import com.bvakp.automation.model.YayinAyarlari;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.pages.openData.OpenDataUpdateCalendarPage;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Veri Seti Yönetimi yaşam döngüsü testleri.
 *
 * <p>Her test kendi veri setini oluşturur. Testin konusu olmayan ön adımlar (KVKK onayı, yayınlama)
 * yardımcı metotlarla yapılır; her test yalnızca kendi adımını açıkça yazar. Testler birbirinden
 * bağımsızdır ve paralel çalışabilir.
 */
public class OpenDataPublishTest extends AvpBaseTest {

  /** Arşivde verisi saklanan son versiyon sayısı (aktif versiyon dahil). */
  private static final int SAKLANAN_VERSIYON = 3;

  /** Detay ekranının Genel Bilgi sekmesinde bulunması gereken alanlar. */
  private static final List<String> DETAY_ALANLARI =
      List.of("Açıklama", "Sorumlu Birim", "Kategori", "Versiyon", "Lisans");

  private static final String REVIZE_GEREKCESI = "Otomasyon testi kapsamında revize istenmiştir.";

  /** Kamuya açık portala yansıma süresi (arama indeksi birkaç saniye geride kalabilir). */
  private static final int PORTAL_BEKLEME_SN = 60;

  /** Yayınla penceresindeki indirilebilir formatlar; hepsi varsayılan olarak seçili gelir. */
  private static final List<String> TANIMLI_FORMATLAR =
      List.of("CSV", "TSV", "JSON", "XML", "XLSX");

  /** Tek bir testin kullandığı sayfa ve flow nesneleri. */
  private record TestContext(
      OpenDataPublishPage publishPage,
      OpenDataPublishFlow publishFlow,
      OpenDataCreateFlow createFlow) {}

  /** Oturumu açar, Açık Veri Portalına geçer ve testin kullanacağı nesneleri oluşturur. */
  private TestContext testHazirligi() {

    avpOturumuHazirlama(PortalRol.HAZIRLAYAN);
    new OpenDataPage(page()).acikVeriPortalinaGitme();

    OpenDataPublishPage publishPage = new OpenDataPublishPage(page());

    return new TestContext(
        publishPage, new OpenDataPublishFlow(publishPage), new OpenDataCreateFlow(page()));
  }

  // =====================================================================
  // KVKK
  // =====================================================================

  /**
   * Açıklama girilmeden verilen KVKK onayının tamamlandığını, veri setinin Yayın Onayında durumuna
   * geçtiğini ve bu değişikliğin İşlem Geçmişi'nde önceki/yeni durum, tarih ve kullanıcıyla
   * göründüğünü doğrular.
   */
  @Test
  public void veriSetiKvkkOnaylama() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_kvkk_onay");

    ctx.publishFlow().aciklamasizKvkkOnayiVerme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayın Onayında");

    ReportManager.step("İşlem Geçmişi kontrol ediliyor.");
    ctx.publishFlow().veriSetiDetayiAcma(veriSeti);
    ctx.publishPage().detaySekmesineGecme("İşlem Geçmişi");
    List<OpenDataPublishPage.IslemKaydi> gecmis = ctx.publishPage().islemGecmisiniOkuma();

    Assert.assertFalse(gecmis.isEmpty(), "İşlem Geçmişi'nde kayıt yok.");
    OpenDataPublishPage.IslemKaydi son = gecmis.get(gecmis.size() - 1);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(son.oncekiDurum(), "KVKK Onayında", "Son kaydın önceki durumu yanlış.");
    soft.assertEquals(son.yeniDurum(), "Yayın Onayında", "Son kaydın yeni durumu yanlış.");
    soft.assertTrue(
        son.tarih().matches("\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}"),
        "Son kaydın tarih-saati okunamadı: " + son.tarih());
    soft.assertFalse(son.kullanici().isBlank(), "Son kaydı yapan kullanıcı görünmüyor.");
    soft.assertAll();

    ReportManager.pass(
        "KVKK onayı İşlem Geçmişi'nde görünüyor: "
            + son.oncekiDurum()
            + " → "
            + son.yeniDurum()
            + " | "
            + son.tarih()
            + " | "
            + son.kullanici());
  }

  /** KVKK onayı reddedilen veri setinin Düzenleme Bekliyor durumuna geçtiğini doğrular. */
  @Test
  public void veriSetiKvkkReddetme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_kvkk_red");

    ctx.publishFlow().kvkkReddetme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Düzenleme Bekliyor");

    ReportManager.pass("KVKK reddi sonrası veri seti Düzenleme Bekliyor: " + veriSeti);
  }

  /**
   * KVKK'da reddedilip düzenlenen veri setinin tekrar KVKK Onayında durumuna döndüğünü doğrular.
   */
  @Test
  public void veriSetiKvkkOnayiDuzenleme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_kvkk_duzenleme");

    ctx.publishFlow().kvkkReddetme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Düzenleme Bekliyor");

    ctx.publishFlow().kvkkRedSonrasiDuzenleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "KVKK Onayında");

    ReportManager.pass("Düzenleme sonrası veri seti tekrar KVKK Onayında: " + veriSeti);
  }

  /** Ret nedeni girilmeden KVKK reddinin tamamlanmadığını ve durumun korunduğunu doğrular. */
  @Test
  public void kvkkRedRetNedeniZorunlu() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_kvkk_red_bos");

    ctx.publishFlow().kvkkRedPenceresiniAcma(veriSeti);
    retNedeniBosReddetmeDenemesi(ctx, veriSeti, "KVKK Onayında");

    ReportManager.pass("Ret nedeni boşken KVKK reddi tamamlanmadı: " + veriSeti);
  }

  // =====================================================================
  // Yayın
  // =====================================================================

  /**
   * Yayınla penceresinde tanımlı çıktı formatlarının seçili geldiğini; veri setinin yayınlandığını,
   * portala aktarıldığını ve kamuya açık portalda göründüğünü doğrular.
   */
  @Test
  public void veriSetiYayinlama() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayinlama");
    yayinOnayinaKadarGetirme(ctx, veriSeti);

    YayinAyarlari ayarlar = ctx.publishFlow().veriSetiYayinlama(veriSeti);
    ReportManager.info("Yayınla penceresinde seçili formatlar: " + ayarlar.formatlar());
    Assert.assertEquals(
        Set.copyOf(ayarlar.formatlar()),
        Set.copyOf(TANIMLI_FORMATLAR),
        "Yayınla penceresinde tanımlı formatlar seçili gelmedi.");
    for (String format : ayarlar.formatlar()) {
      Assert.assertTrue(
          TANIMLI_FORMATLAR.stream()
              .anyMatch(tanimli -> format.toUpperCase(Locale.ROOT).contains(tanimli)),
          "Tanımlı olmayan format seçili geldi: " + format);
    }

    durumDogrulama(ctx, veriSeti, "Yayında");
    portalAktarimiDogrulama(ctx, veriSeti);
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketGorunenKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Yayınlanan veri seti kamuya açık portalda bulunamadı: " + veriSeti);

    ReportManager.pass("Veri seti yayınlandı ve portala aktarıldı: " + veriSeti);
  }

  /**
   * "Belirtilen tarihte yayınla" ile yayının ileri bir tarihe planlandığını doğrular: veri seti
   * Yayın Onayında kalır ve listede seçilen tarihle "Planlandı" etiketi görünür.
   */
  @Test
  public void yayinTarihiSecilebilir() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayin_tarihi");
    yayinOnayinaKadarGetirme(ctx, veriSeti);

    ctx.publishFlow().yayinlaPenceresiniAcma(veriSeti);
    String tarih =
        LocalDateTime.now(ZoneId.of("Europe/Istanbul"))
            .plusDays(7)
            .withHour(10)
            .withMinute(0)
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));

    ReportManager.step("Belirtilen tarihte yayınla seçiliyor: " + tarih);
    ctx.publishPage().yayinTarihiSecme(tarih);

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
        ctx.publishPage().zamanliYayinSeciliMi(), "'Belirtilen tarihte yayınla' seçilmedi.");
    soft.assertEquals(ctx.publishPage().yayinTarihiOkuma(), tarih, "Seçilen yayın tarihi.");

    ReportManager.step("Yayınla'ya basılıyor; yayın " + tarih + " için planlanıyor.");
    ctx.publishPage().popupYayinlaTiklama();
    ctx.publishPage().popupKapanmaBekleme();
    soft.assertAll();

    durumDogrulama(ctx, veriSeti, "Yayın Onayında");
    Assert.assertTrue(
        ctx.publishPage().yayinPlanlandiMi(veriSeti, tarih),
        "Listede '" + tarih + " tarihinde yayınlanacak' Planlandı etiketi görünmedi.");

    ReportManager.pass("Yayın planlandı: " + veriSeti + " | " + tarih);
  }

  /** Yayını reddedilen veri setinin Düzenleme Bekliyor durumuna geçtiğini doğrular. */
  @Test
  public void veriSetiYayiniReddetme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayin_red");
    yayinOnayinaKadarGetirme(ctx, veriSeti);

    ctx.publishFlow().yayiniReddetme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Düzenleme Bekliyor");

    ReportManager.pass("Yayın reddi sonrası veri seti Düzenleme Bekliyor: " + veriSeti);
  }

  /** Ret nedeni girilmeden yayın reddinin tamamlanmadığını ve durumun korunduğunu doğrular. */
  @Test
  public void yayinRedRetNedeniZorunlu() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayin_red_bos");
    yayinOnayinaKadarGetirme(ctx, veriSeti);

    ctx.publishFlow().yayinRedPenceresiniAcma(veriSeti);
    retNedeniBosReddetmeDenemesi(ctx, veriSeti, "Yayın Onayında");

    ReportManager.pass("Ret nedeni boşken yayın reddi tamamlanmadı: " + veriSeti);
  }

  /**
   * Yayında reddedilip düzenlenen veri setinin tekrar KVKK Onayında durumuna döndüğünü doğrular.
   */
  @Test
  public void veriSetiYayinOnayiDuzenleme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayin_duzenleme");
    yayinOnayinaKadarGetirme(ctx, veriSeti);

    ctx.publishFlow().yayiniReddetme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Düzenleme Bekliyor");

    ctx.publishFlow().yayinRedSonrasiDuzenleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "KVKK Onayında");

    ReportManager.pass(
        "Yayın reddi ve düzenleme sonrası veri seti tekrar KVKK Onayında: " + veriSeti);
  }

  /**
   * Yayındaki veri seti her manuel güncellemede versiyonun bir arttığını ve portala aktarıldığını;
   * dört versiyona ulaşınca son üç versiyonun verisinin arşivde saklandığını ve
   * görüntülenebildiğini, daha eski versiyonun verisinin saklanmadığını doğrular.
   */
  @Test
  public void veriSetiManuelGuncelleme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_manuel_guncelleme");
    yayinaKadarGetirme(ctx, veriSeti);

    int eskiVersiyon =
        Integer.parseInt(ctx.publishPage().guncelVersiyonAlma(veriSeti).replace("v", "").trim());
    int hedefVersiyon = SAKLANAN_VERSIYON + 1;

    for (int versiyon = eskiVersiyon + 1; versiyon <= hedefVersiyon; versiyon++) {
      ctx.publishFlow().manuelGuncellemeBaslatma(veriSeti);
      Assert.assertTrue(
          ctx.publishPage().versiyonaGectiMi(veriSeti, versiyon),
          veriSeti + " manuel güncelleme sonrası v" + versiyon + " olmadı.");
    }
    portalAktarimiDogrulama(ctx, veriSeti);

    ReportManager.step("Versiyonlar sekmesinde arşivde saklanan veriler kontrol ediliyor.");
    ctx.publishFlow().veriSetiDetayiAcma(veriSeti);
    ctx.publishPage().detaySekmesineGecme("Versiyonlar");
    List<OpenDataPublishPage.VersiyonVerisi> versiyonlar =
        ctx.publishPage().versiyonVerileriniOkuma().stream()
            .sorted(
                Comparator.comparingInt(OpenDataPublishPage.VersiyonVerisi::versiyon).reversed())
            .toList();

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
        versiyonlar.size(), hedefVersiyon, "Versiyon Geçmişi'nde her versiyon yok: " + versiyonlar);
    for (int i = 0; i < versiyonlar.size(); i++) {
      OpenDataPublishPage.VersiyonVerisi v = versiyonlar.get(i);
      soft.assertEquals(v.durum(), i == 0 ? "Aktif" : "Arşiv", "v" + v.versiyon() + " durumu.");
      soft.assertEquals(
          v.veriSaklaniyor(),
          i < SAKLANAN_VERSIYON,
          "v"
              + v.versiyon()
              + (i < SAKLANAN_VERSIYON ? " verisi saklanmıyor." : " verisi hâlâ saklanıyor."));
    }

    String enEskiSaklanan = "v" + (hedefVersiyon - SAKLANAN_VERSIYON + 1);
    ReportManager.step("Arşivde saklanan en eski versiyonun verileri açılıyor: " + enEskiSaklanan);
    OpenDataUpdateCalendarPage versiyonEkrani = new OpenDataUpdateCalendarPage(page());
    versiyonEkrani.versiyonVerileriniGoruntuleme(enEskiSaklanan);
    soft.assertTrue(
        versiyonEkrani.versiyonVerileriAcikMi(enEskiSaklanan),
        "Arşivdeki " + enEskiSaklanan + " verileri açılmadı.");
    soft.assertTrue(
        versiyonEkrani.versiyonOnizlemeSatirSayisi() > 0,
        "Arşivdeki " + enEskiSaklanan + " verilerinde kayıt görünmüyor.");
    soft.assertAll();

    ReportManager.pass(
        "Manuel güncelleme sonrası versiyon arttı (v"
            + eskiVersiyon
            + " → v"
            + hedefVersiyon
            + "), son "
            + SAKLANAN_VERSIYON
            + " versiyonun verisi arşivde saklanıyor: "
            + veriSeti);
  }

  // =====================================================================
  // Arşivleme ve silme
  // =====================================================================

  /**
   * Birden fazla versiyonu olan yayındaki veri setinin arşivlendiğini, kamuya açık portaldan
   * kalktığını ve arşivlemeden sonra versiyon geçmişinin eksiksiz korunduğunu doğrular.
   */
  @Test
  public void veriSetiArsiveAlma() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_arsivleme");
    yayinaKadarGetirme(ctx, veriSeti);

    ReportManager.step("Ön koşul: ikinci versiyon için manuel güncelleme yapılıyor.");
    ctx.publishFlow().manuelGuncellemeBaslatma(veriSeti);
    Assert.assertTrue(
        ctx.publishPage().versiyonaGectiMi(veriSeti, 2), "Ön koşul: veri seti v2 olmadı.");
    portalAktarimiDogrulama(ctx, veriSeti);

    List<OpenDataPublishPage.VersiyonKaydi> oncekiVersiyonlar = versiyonGecmisiOkuma(ctx, veriSeti);
    Assert.assertTrue(
        oncekiVersiyonlar.size() >= 2,
        "Ön koşul: arşivlemeden önce birden fazla versiyon yok: " + oncekiVersiyonlar);

    ctx.publishFlow().veriSetiArsivleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Arşivlendi");
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketKalkanaKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Arşivlenen veri seti hâlâ kamuya açık portalda: " + veriSeti);

    List<OpenDataPublishPage.VersiyonKaydi> sonrakiVersiyonlar =
        versiyonGecmisiOkuma(ctx, veriSeti);
    Assert.assertEquals(
        sonrakiVersiyonlar, oncekiVersiyonlar, "Arşivlemeden sonra versiyon geçmişi korunmadı.");

    ReportManager.pass(
        "Veri seti arşivlendi, versiyon geçmişi korundu ("
            + sonrakiVersiyonlar.size()
            + " versiyon): "
            + veriSeti);
  }

  /**
   * Arşivlenen veri setinin silinemediğini ve "Yeniden Yayınla" ile onay sürecine girmeden tekrar
   * yayına alındığını doğrular: durum Yayında olur, portala aktarılır, versiyon değişmez ve kamuya
   * açık portalda yeniden görünür.
   */
  @Test
  public void arsivlenenYenidenYayinlanir() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yeniden_yayin");
    yayinaKadarGetirme(ctx, veriSeti);
    String versiyon = ctx.publishPage().guncelVersiyonAlma(veriSeti);

    ctx.publishFlow().veriSetiArsivleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Arşivlendi");
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketKalkanaKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Arşivlenen veri seti hâlâ kamuya açık portalda: " + veriSeti);

    ctx.publishFlow().yenidenYayinlama(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayında");
    portalAktarimiDogrulama(ctx, veriSeti);
    Assert.assertEquals(
        ctx.publishPage().guncelVersiyonAlma(veriSeti),
        versiyon,
        "Yeniden yayından sonra versiyon değişti.");
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketGorunenKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Yeniden yayınlanan veri seti kamuya açık portalda bulunamadı: " + veriSeti);

    ReportManager.pass("Arşivlenen veri seti yeniden yayınlandı (" + versiyon + "): " + veriSeti);
  }

  /**
   * Yayındaki veri seti için revize akışını doğrular: gerekçe zorunludur; yayıncının revize
   * talebiyle veri seti Düzenleme Bekliyor olur ve portaldan kalkar; detayda gerekçe ve talep eden
   * görünür; hazırlayan düzenleyip onaya gönderince KVKK ve yayın onayından geçer ve yeni
   * versiyonla tekrar yayınlanır.
   */
  @Test
  public void veriSetiRevizeEdilir() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_revize");
    yayinaKadarGetirme(ctx, veriSeti);
    int versiyon =
        Integer.parseInt(ctx.publishPage().guncelVersiyonAlma(veriSeti).replace("v", "").trim());

    ctx.publishFlow().revizeEkraniniAcma(veriSeti);
    ReportManager.step("Revize Gerekçesi boşken Revize Talep Et'e basılıyor.");
    ctx.publishPage().revizeTalepEtTiklama();
    Assert.assertTrue(
        ctx.publishPage().revizeEkraniAcikKaldiMi(),
        "Gerekçe boşken revize talebi gönderildi: " + veriSeti);

    ctx.publishFlow().revizeTalepEtme(REVIZE_GEREKCESI);
    durumDogrulama(ctx, veriSeti, "Düzenleme Bekliyor");
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketKalkanaKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Revize istenen veri seti hâlâ kamuya açık portalda: " + veriSeti);

    ctx.publishFlow().veriSetiDetayiAcma(veriSeti);
    String uyari = ctx.publishPage().revizeUyarisiOkuma();
    ReportManager.info("Revize uyarısı: " + uyari.replace('\n', ' '));
    SoftAssert soft = new SoftAssert();
    soft.assertTrue(uyari.contains(REVIZE_GEREKCESI), "Revize uyarısında gerekçe yok.");
    soft.assertTrue(
        uyari.contains(PortalRol.YAYIN.kullaniciAdi()), "Revize uyarısında talep eden yok.");
    ctx.publishPage().geriDonTiklama();
    soft.assertAll();

    ctx.publishFlow().revizeSonrasiDuzenleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "KVKK Onayında");

    ctx.publishFlow().kvkkOnayiVerme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayın Onayında");
    ctx.publishFlow().veriSetiYayinlama(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayında");
    Assert.assertTrue(
        ctx.publishPage().versiyonaGectiMi(veriSeti, versiyon + 1),
        "Revize sonrası yayında versiyon v" + (versiyon + 1) + " olmadı.");
    portalAktarimiDogrulama(ctx, veriSeti);
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketGorunenKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Revize sonrası veri seti kamuya açık portalda bulunamadı: " + veriSeti);

    ReportManager.pass(
        "Revize akışı tamamlandı: v" + versiyon + " → v" + (versiyon + 1) + " | " + veriSeti);
  }

  // =====================================================================
  // Görüntüleme ve arama
  // =====================================================================

  /**
   * Veri seti detay ekranının temel alanlarıyla açıldığını ve Geri Dön ile listeye dönüldüğünü
   * doğrular.
   */
  @Test
  public void veriSetiGoruntuleme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_goruntuleme");

    ctx.publishFlow().veriSetiDetayiAcma(veriSeti);
    Assert.assertTrue(
        ctx.publishPage().detayEkraniAcikMi(veriSeti),
        "Veri seti detay ekranı açılmadı: " + veriSeti);
    for (String alan : DETAY_ALANLARI) {
      Assert.assertTrue(
          ctx.publishPage().detayAlaniGorunurMu(alan),
          "Detay ekranında '" + alan + "' alanı görüntülenmedi.");
    }

    ctx.publishPage().geriDonTiklama();
    Assert.assertTrue(
        ctx.publishPage().veriSetiYonetimiAcikMi(), "Veri Seti Yönetimi ekranına dönülemedi.");

    ReportManager.pass("Veri seti detay ekranı açıldı ve listeye geri dönüldü: " + veriSeti);
  }

  /** Veri seti adıyla aramada ilgili kaydın listede bulunduğunu doğrular. */
  @Test
  public void veriSetiArama() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_arama");

    ctx.publishFlow().veriSetiAramaYapma(veriSeti);

    Assert.assertTrue(
        ctx.publishPage().aramaSonucuEslesiyorMu(veriSeti),
        "Aranan veri seti listede bulunamadı: " + veriSeti);

    ReportManager.pass("Aranan veri seti listede bulundu: " + veriSeti);
  }

  // =====================================================================
  // Yardımcılar: ön adımlar ve tekrar eden doğrulamalar
  // =====================================================================

  /**
   * Kaynak ve veri seti oluşturup KVKK onayına gönderir, KVKK Onayında durumunu doğrular ve veri
   * seti adını döner. Her testin ortak başlangıcıdır.
   */
  private String kvkkOnayindaVeriSetiOlusturma(TestContext ctx, String adOnEki) {

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_kaynak");
    String veriSeti = TestDataUtil.dinamikAdOlusturma(adOnEki);

    ctx.createFlow()
        .createSource(
            kaynakAdi, TestDataConfig.kaynakTablosu(), "Otomasyon kaynağı - " + kaynakAdi);
    ctx.createFlow()
        .createDataSetForApproval(
            kaynakAdi,
            veriSeti,
            TestDataConfig.sorumluBirim(),
            TestDataConfig.kategori(),
            TestDataConfig.kullanimLisansi(),
            "Otomasyon veri seti - " + veriSeti,
            List.of(TestDataConfig.maskelenecekKolon()));

    durumDogrulama(ctx, veriSeti, "KVKK Onayında");
    return veriSeti;
  }

  /** KVKK onayı verir ve Yayın Onayında durumunu doğrular. */
  private void yayinOnayinaKadarGetirme(TestContext ctx, String veriSeti) {
    ctx.publishFlow().kvkkOnayiVerme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayın Onayında");
  }

  /** KVKK onayı verip yayınlar; Yayında durumunu ve portala aktarımı doğrular. */
  private void yayinaKadarGetirme(TestContext ctx, String veriSeti) {
    yayinOnayinaKadarGetirme(ctx, veriSeti);
    ctx.publishFlow().veriSetiYayinlama(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayında");
    portalAktarimiDogrulama(ctx, veriSeti);
  }

  /**
   * Açık ret penceresinde ret nedeni boşken Reddet'e basar; zorunlu alan uyarısının çıktığını,
   * pencerenin açık kaldığını ve pencere kapatılınca durumun değişmediğini doğrular.
   */
  private void retNedeniBosReddetmeDenemesi(TestContext ctx, String veriSeti, String durum) {

    OpenDataPublishPage publishPage = ctx.publishPage();

    Assert.assertEquals(
        publishPage.popupAciklamaAlma(), "", "Ön koşul: Ret Nedeni alanı boş gelmedi.");

    ReportManager.step("Ret Nedeni boşken Reddet'e basılıyor.");
    publishPage.popupReddetTiklama();

    Assert.assertTrue(
        publishPage.retNedeniZorunluMesajiVarMi(),
        "Ret Nedeni boşken 'Ret nedeni zorunludur.' uyarısı görüntülenmedi.");
    Assert.assertTrue(
        publishPage.popupAcikKaldiMi(),
        "Ret Nedeni boşken ret işlemi tamamlandı, pencere kapandı.");

    publishPage.popupIptalTiklama();
    Assert.assertFalse(
        publishPage.popupAcikKaldiMi(), "İptal'e basıldığı halde pencere kapanmadı.");
    durumDogrulama(ctx, veriSeti, durum);
  }

  /** Veri setinin detayını açar, Versiyonlar sekmesini okur ve listeye geri döner. */
  private List<OpenDataPublishPage.VersiyonKaydi> versiyonGecmisiOkuma(
      TestContext ctx, String veriSeti) {
    ctx.publishFlow().veriSetiDetayiAcma(veriSeti);
    ctx.publishPage().detaySekmesineGecme("Versiyonlar");
    List<OpenDataPublishPage.VersiyonKaydi> versiyonlar =
        ctx.publishPage().versiyonGecmisiniOkuma();
    ctx.publishPage().geriDonTiklama();
    return versiyonlar;
  }

  /** Veri setinin beklenen statüye geçtiğini doğrular; son görülen değer logdadır. */
  private void durumDogrulama(TestContext ctx, String veriSeti, String durum) {
    Assert.assertTrue(
        ctx.publishPage().durumaGectiMi(veriSeti, durum),
        veriSeti + " '" + durum + "' durumuna geçmedi (son görülen değer logda).");
  }

  /** Veri setinin kamuya açık portala aktarıldığını doğrular. */
  private void portalAktarimiDogrulama(TestContext ctx, String veriSeti) {
    Assert.assertTrue(
        ctx.publishPage().portalDurumunaGectiMi(veriSeti, "Aktarıldı"),
        veriSeti + " portala aktarılmadı (son görülen değer logda).");
  }
}
