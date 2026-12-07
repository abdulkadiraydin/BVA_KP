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
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Veri Seti Yönetimi yaşam döngüsü testleri.
 *
 * <p>Her test kendi veri setini oluşturur. Testin konusu olmayan ön adımlar (KVKK onayı, yayınlama)
 * yardımcı metotlarla yapılır; her test yalnızca kendi adımını açıkça yazar. Testler birbirinden
 * bağımsızdır ve paralel çalışabilir.
 */
public class OpenDataPublishTest extends AvpBaseTest {

  /** Detay ekranının Genel Bilgi sekmesinde bulunması gereken alanlar. */
  private static final List<String> DETAY_ALANLARI =
      List.of("Açıklama", "Sorumlu Birim", "Kategori", "Versiyon", "Lisans");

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
   * Açıklama girilmeden verilen KVKK onayının tamamlandığını ve veri setinin Yayın Onayında
   * durumuna geçtiğini doğrular.
   */
  @Test
  public void veriSetiKvkkOnaylama() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_kvkk_onay");

    ctx.publishFlow().aciklamasizKvkkOnayiVerme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Yayın Onayında");

    ReportManager.pass("Açıklamasız KVKK onayı sonrası veri seti Yayın Onayında: " + veriSeti);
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
   * Yayındaki veri seti manuel güncellenince versiyonun bir arttığını ve portala aktarıldığını
   * doğrular.
   */
  @Test
  public void veriSetiManuelGuncelleme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_manuel_guncelleme");
    yayinaKadarGetirme(ctx, veriSeti);

    int eskiVersiyon =
        Integer.parseInt(ctx.publishPage().guncelVersiyonAlma(veriSeti).replace("v", "").trim());
    int yeniVersiyon = eskiVersiyon + 1;

    ctx.publishFlow().manuelGuncellemeBaslatma(veriSeti);
    Assert.assertTrue(
        ctx.publishPage().versiyonaGectiMi(veriSeti, yeniVersiyon),
        veriSeti + " manuel güncelleme sonrası v" + yeniVersiyon + " olmadı.");
    portalAktarimiDogrulama(ctx, veriSeti);

    ReportManager.pass(
        "Manuel güncelleme sonrası versiyon arttı ve portala aktarıldı: v"
            + eskiVersiyon
            + " → v"
            + yeniVersiyon);
  }

  // =====================================================================
  // Arşivleme ve silme
  // =====================================================================

  /** Yayındaki veri setinin arşivlendiğini ve kamuya açık portaldan kalktığını doğrular. */
  @Test
  public void veriSetiArsiveAlma() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_arsivleme");
    yayinaKadarGetirme(ctx, veriSeti);

    ctx.publishFlow().veriSetiArsivleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Arşivlendi");
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketKalkanaKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Arşivlenen veri seti hâlâ kamuya açık portalda: " + veriSeti);

    ReportManager.pass("Veri seti arşivlendi: " + veriSeti);
  }

  /** KVKK Onayındaki (yayınlanmamış) veri setinin silinip listeden kalktığını doğrular. */
  @Test
  public void veriSetiYayinOncesiSilme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayin_oncesi_silme");

    ctx.publishFlow().yayinOncesiSilme(veriSeti);
    Assert.assertTrue(
        ctx.publishPage().listedenKalktiMi(veriSeti),
        "Silinen veri seti listeden kalkmadı: " + veriSeti);

    ReportManager.pass("Veri seti yayın öncesinde silindi: " + veriSeti);
  }

  /**
   * Yayınlanıp arşivlenen veri setinin silinip listeden ve kamuya açık portaldan kalktığını
   * doğrular.
   */
  @Test
  public void veriSetiYayinSonrasiSilme() {

    TestContext ctx = testHazirligi();
    String veriSeti = kvkkOnayindaVeriSetiOlusturma(ctx, "otomasyon_yayin_sonrasi_silme");
    yayinaKadarGetirme(ctx, veriSeti);

    // Yayındaki veri seti doğrudan silinemez; önce arşivlenir.
    ctx.publishFlow().veriSetiArsivleme(veriSeti);
    durumDogrulama(ctx, veriSeti, "Arşivlendi");

    ctx.publishFlow().yayinSonrasiSilme(veriSeti);
    Assert.assertTrue(
        ctx.publishPage().listedenKalktiMi(veriSeti),
        "Silinen veri seti listeden kalkmadı: " + veriSeti);
    Assert.assertTrue(
        PublicPortalApi.portaldan().paketKalkanaKadarBekleme(veriSeti, PORTAL_BEKLEME_SN),
        "Silinen veri seti hâlâ kamuya açık portalda: " + veriSeti);

    ReportManager.pass("Arşivlenen veri seti silindi: " + veriSeti);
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
