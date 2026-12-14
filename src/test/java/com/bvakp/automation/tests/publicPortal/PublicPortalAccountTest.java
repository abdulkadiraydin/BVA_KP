package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.api.core.ApiYanit;
import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.core.auth.PublicPortalRol;
import com.bvakp.automation.pages.publicPortal.*;
import com.bvakp.automation.pages.publicPortal.PublicPortalAccountPage.SonTalep;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage.TalepKarti;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage.SonucKarti;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.FormData;
import com.microsoft.playwright.options.RequestOptions;
import com.bvakp.automation.pages.publicPortal.PublicPortalAccountPage.TalepZamani;


import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Kamuya açık portalda Hesabım testleri: Genel Bakış, veri talebi, talep yönetimi ve yetki, takip,
 * Profil Ayarları ve API anahtarları.
 *
 * <p>Talepler talep rolüyle ({@link PublicPortalRol#TALEP}) oluşturulur; onaylama, karşılama ve
 * reddetme için yönetici rolüne ({@link PublicPortalRol#ONAY}) geçilir. API anahtarı testleri de
 * yönetici rolüyle yapılır. Her test kendi verisini oluşturur (talep başlıkları ve anahtar adları
 * "otomasyon_" ile başlar). Oluşturulan API anahtarları test sonunda iptal edilir; anahtar değeri
 * hiçbir zaman log'a ve rapora yazılmaz.
 */
public class PublicPortalAccountTest extends BaseTest {

  private static final String TALEP_AMACI = "Otomasyon testi kapsamında oluşturulan talep.";
  private static final String TALEP_ONAY_BEKLIYOR = "Değerlendirme bekliyor";
  private static final String TALEP_ACIK = "Talep kabul edildi";
  private static final String TALEP_KARSILANDI = "Veri erişime hazır";
  private static final String TALEP_REDDEDILDI = "Talep reddedildi";
  private static final String RET_GEREKCESI = "Otomasyon testi ret gerekçesi.";
  private static final String HATALI_MEVCUT_SIFRE = "HataliSifre123!";
  private static final String VERI_TALEBI = "veri talebi";
  private static final String TAKIP_SAYISI = "takip edilen veri seti";
  private static final String KESFET_KARTI = "Veri setlerini keşfedin";
  private static final String KULLANICI_ADI_NOTU = "Kullanıcı adı değiştirilemez.";
  private static final String VARSAYILAN_AMAC = "Talep sahibi bir amaç belirtmedi.";
  private static final String ESLESME_YOK = "Eşleşen veri seti yok. Farklı bir ad deneyin.";
  private static final ZoneId TR_SAATI = ZoneId.of("Europe/Istanbul");

  /**
   * Genel Bakış'taki profil özetinde gösterilmesi beklenen sayılar. "API anahtarı" sayısı yalnız
   * yöneticide görünür; talep kullanıcısında yoktur.
   */
  private static final List<String> BEKLENEN_PROFIL_SAYILARI = List.of(VERI_TALEBI, TAKIP_SAYISI);

  /** Ekrandaki sırasıyla yönetici düğmeleri: bekleyen talepte ve onaylanmış (açık) talepte. */
  private static final List<String> BEKLEYEN_TALEP_DUGMELERI = List.of("Reddet", "Onayla");

  private static final List<String> ONAYLI_TALEP_DUGMELERI = List.of("Reddet", "Karşılandı");

  /** Tek bir testin kullandığı sayfa nesneleri ve girişte kullanılan rol. */
  private record TestContext(
          PublicPortalLoginPage loginPage, PublicPortalAccountPage hesapPage, PublicPortalRol rol) {

    /** Giriş yapılan kullanıcının adı; rol değişince kendiliğinden değişir. */
    String kullanici() {
      return rol.kullaniciAdi();
    }
  }

  /** Talep kullanıcısıyla giriş yapar ve Hesabım sayfasını açar. */
  private TestContext hesabimAcikHazirlik() {
    return hesabimAcikHazirlik(PublicPortalRol.TALEP);
  }

  /** Verilen rolün kullanıcısıyla giriş yapar ve Hesabım sayfasını açar. */
  private TestContext hesabimAcikHazirlik(PublicPortalRol rol) {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    PublicPortalAccountPage hesapPage = new PublicPortalAccountPage(page());
    String kullanici = rol.kullaniciAdi();

    ReportManager.step("Açık portala giriş yapılıyor: " + kullanici);
    loginPage.rolIleGirisYapma(rol);
    Assert.assertTrue(loginPage.girisYapildiMi(kullanici), "Ön koşul: giriş yapılamadı.");

    hesapPage.hesabimAcma(kullanici);
    Assert.assertTrue(hesapPage.hesabimAcikMi(kullanici), "Ön koşul: Hesabım açılmadı.");

    return new TestContext(loginPage, hesapPage, rol);
  }

  // =====================================================================
  // Veri talebi
  // =====================================================================

  /** Yeni talebin Taleplerim'de "Onay bekliyor" durumunda ve herkese açık göründüğünü doğrular. */
  @Test
  public void talepOlusturma() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");

    talepGonderme(ctx, baslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertTrue(
            ctx.hesapPage().talepListedeMi(baslik), "Talep Taleplerim'de bulunamadı: " + baslik);
    Assert.assertEquals(
            ctx.hesapPage().talepDurumuOkuma(baslik), TALEP_ONAY_BEKLIYOR, "Talep durumu farklı.");
    Assert.assertTrue(
            ctx.hesapPage().talepBilgisiOkuma(baslik).contains("Herkese açık"),
            "Talep herkese açık görünmüyor: " + ctx.hesapPage().talepBilgisiOkuma(baslik));

    ReportManager.step("Talep detayı açılıyor; girilen bilgiler kontrol ediliyor.");
    ctx.hesapPage().talepDetayiAcma(baslik);
    Map<String, String> bilgiler = ctx.hesapPage().talepEkBilgileriOkuma();
    ReportManager.info("Talep Ek Bilgiler: " + bilgiler);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ONAY_BEKLIYOR, "Detaydaki durum");
    soft.assertEquals(ctx.hesapPage().talepAmaciOkuma(), TALEP_AMACI, "Detaydaki amaç");
    soft.assertEquals(bilgiler.get("Oluşturan"), ctx.kullanici(), "Oluşturan");
    soft.assertFalse(
            bilgiler.getOrDefault("Oluşturulma tarihi", "").isBlank(), "Oluşturulma tarihi boş.");
    soft.assertEquals(bilgiler.get("Görünürlük"), "Herkese açık", "Görünürlük");
    soft.assertEquals(bilgiler.get("Organizasyon"), "Hiçbiri", "Organizasyon");
    soft.assertEquals(bilgiler.get("Kabul edilen veri seti"), "Hiçbiri", "Kabul edilen veri seti");
    soft.assertEquals(bilgiler.get("Kapanma tarihi"), "—", "Kapanma tarihi");
    soft.assertAll();

    ReportManager.pass("Talep oluşturuldu, Taleplerim'de ve detayda doğru görünüyor: " + baslik);
  }

  /**
   * "Ne için kullanacaksınız?" alanı boş bırakılarak talep oluşturulabildiğini ve talep detayında
   * amaç yerine "Talep sahibi bir amaç belirtmedi." bilgisinin gösterildiğini doğrular.
   */
  @Test
  public void aciklamasizTalepOlusturulur() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");

    talepGonderme(ctx, baslik, null, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertTrue(
            ctx.hesapPage().talepListedeMi(baslik), "Açıklamasız talep Taleplerim'de yok: " + baslik);

    ReportManager.step("Talep detayı açılıyor: " + baslik);
    ctx.hesapPage().talepDetayiAcma(baslik);
    String amac = ctx.hesapPage().talepAmaciOkuma();
    ReportManager.info("Detaydaki amaç: " + amac);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ONAY_BEKLIYOR, "Detaydaki durum");
    soft.assertEquals(amac, VARSAYILAN_AMAC, "Açıklamasız talepteki amaç bilgisi");
    soft.assertAll();

    ReportManager.pass("Açıklamasız talep oluşturuldu; detayda varsayılan amaç gösteriliyor.");
  }
  /**
   * Ana sayfadaki "Veri Talebi Oluştur" butonunun talep formunu açtığını, formun Veri Talepleri
   * sayfasındaki formla aynı alanları sunduğunu ve e-posta alanında oturum sahibinin e-postasının
   * değiştirilemez olarak gösterildiğini doğrular.
   */
  @Test
  public void anaSayfadanTalepFormuAcilir() {

    TestContext ctx = hesabimAcikHazirlik();
    String eposta = ctx.hesapPage().oturumEpostasiOkuma();

    ReportManager.step("Veri Talepleri sayfasındaki formun alanları okunuyor.");
    new PublicPortalRequestListPage(page()).listeyiAcma();
    ctx.hesapPage().talepFormunuAcma();
    Assert.assertTrue(
            ctx.hesapPage().talepFormuAcikMi(), "Ön koşul: Veri Talepleri'nde talep formu açılmadı.");
    List<String> listeFormu = ctx.hesapPage().talepFormuAlanlariOkuma();
    ctx.hesapPage().talepVazgecme();

    ReportManager.step("Ana sayfadaki Veri Talebi Oluştur butonuyla form açılıyor.");
    new PublicPortalHomePage(page()).anaSayfaAcma();
    ctx.hesapPage().talepFormunuAcma();
    Assert.assertTrue(ctx.hesapPage().talepFormuAcikMi(), "Ana sayfadan talep formu açılmadı.");
    List<String> anaSayfaFormu = ctx.hesapPage().talepFormuAlanlariOkuma();
    ReportManager.info("Form alanları: " + anaSayfaFormu);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            anaSayfaFormu, listeFormu, "Ana sayfadaki form alanları Veri Talepleri'ndekiyle aynı değil.");
    soft.assertEquals(
            ctx.hesapPage().talepEpostasiOkuma(), eposta, "Formdaki e-posta oturum sahibinin değil.");
    soft.assertFalse(
            ctx.hesapPage().talepEpostasiDuzenlenebilirMi(), "Formdaki e-posta değiştirilebiliyor.");
    ctx.hesapPage().talepVazgecme();
    soft.assertAll();

    ReportManager.pass("Ana sayfadan talep formu açılıyor; alanlar ve e-posta doğru.");
  }
  /**
   * Değerlendirme bekleyen talebin oturum açmamış ziyaretçiye gösterilmediğini doğrular: genel
   * listede "Değerlendirme bekliyor" sekmesi yok, aramada talep çıkmıyor, detay adresi açılmıyor.
   * Ziyaretçi Hesabım / Taleplerim alanına da erişemez.
   */
  @Test
  public void bekleyenTalepGizliKalir() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    talepGonderme(ctx, baslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertTrue(
            ctx.hesapPage().talepListedeMi(baslik), "Ön koşul: talep Taleplerim'de yok: " + baslik);
    String detayAdresi = ctx.hesapPage().talepDetayAdresiOkuma(baslik);

    Page anonim = oturumsuzSayfaAcma();
    try {
      PublicPortalRequestListPage liste = new PublicPortalRequestListPage(anonim);
      SoftAssert soft = new SoftAssert();

      ReportManager.step("Oturumsuz Veri Talepleri listesinde bekleyen talep aranıyor.");
      liste.listeyiAcma();
      soft.assertFalse(
              liste.durumSekmeleriniOkuma().contains(TALEP_ONAY_BEKLIYOR),
              "Ziyaretçiye 'Değerlendirme bekliyor' sekmesi gösteriliyor.");
      liste.talepArama(baslik);
      soft.assertTrue(
              liste.kartlariOkuma().isEmpty(), "Bekleyen talep genel listede görünüyor: " + baslik);

      ReportManager.step("Bekleyen talebin detay adresi oturumsuz açılıyor: " + detayAdresi);
      liste.talepDetayAdresiniAcma(detayAdresi);
      soft.assertFalse(
              liste.detayBasligiGorunurMu(baslik), "Bekleyen talebin detayı ziyaretçiye açıldı.");

      ReportManager.step("Oturumsuz Hesabım / Taleplerim açılmaya çalışılıyor.");
      PublicPortalAccountPage hesap = new PublicPortalAccountPage(anonim);
      String kullanici = ctx.kullanici();
      hesap.hesabimAcma(kullanici);
      soft.assertFalse(
              hesap.hesabimAcikMi(kullanici), "Ziyaretçi Hesabım / Taleplerim alanını açabildi.");
      soft.assertAll();
    } finally {
      anonim.context().close();
    }

    ReportManager.pass("Bekleyen talep ve Taleplerim oturumsuz ziyaretçiye gösterilmiyor.");
  }

  /** Başlık boşken talep formunun gönderilmediğini doğrular. */
  @Test
  public void talepBasligiZorunludur() {

    TestContext ctx = hesabimAcikHazirlik();

    ctx.hesapPage().talepFormunuAcma();
    ctx.hesapPage().talepBilgileriniGirme("", TALEP_AMACI, true);
    ctx.hesapPage().talebiGonderme();

    Assert.assertTrue(
            ctx.hesapPage().talepBasligiEksikMi(), "Başlık zorunlu alan olarak işaretlenmedi.");
    Assert.assertTrue(ctx.hesapPage().talepFormuAcikMi(), "Başlık boşken form gönderildi.");

    ReportManager.pass("Başlık boşken talep gönderilmedi.");
  }

  /** Görünürlük senaryoları: senaryo adı, "herkese açık" işaretli mi, Taleplerim'deki metin. */
  @DataProvider(name = "talepGorunurlukleri")
  public Object[][] talepGorunurlukleri() {
    return new Object[][] {
            {"Herkese açık", true, "Herkese açık"},
            {"Gizli", false, "Yalnız size görünür"}
    };
  }

  /** "Herkese açık" seçiminin Taleplerim'de doğru görünürlükle gösterildiğini doğrular. */
  @Test(dataProvider = "talepGorunurlukleri")
  public void talepGorunurlugu(String senaryo, boolean herkeseAcik, String beklenenMetin) {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");

    talepGonderme(ctx, baslik, herkeseAcik);
    ctx.hesapPage().sekmeAcma("Taleplerim");

    Assert.assertTrue(
            ctx.hesapPage().talepListedeMi(baslik), "Talep Taleplerim'de bulunamadı: " + baslik);
    String bilgi = ctx.hesapPage().talepBilgisiOkuma(baslik);
    Assert.assertTrue(
            bilgi.contains(beklenenMetin),
            senaryo + ": görünürlük \"" + beklenenMetin + "\" olmalıydı | " + bilgi);

    ReportManager.pass("Talep görünürlüğü doğru: " + senaryo);
  }

  /** Vazgeç ile kapatılan formdan talep oluşmadığını doğrular. */
  @Test
  public void talepVazgecme() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");

    ctx.hesapPage().talepFormunuAcma();
    ctx.hesapPage().talepBilgileriniGirme(baslik, TALEP_AMACI, true);
    ctx.hesapPage().talepVazgecme();

    Assert.assertTrue(ctx.hesapPage().talepFormuKapandiMi(), "Vazgeç'ten sonra form kapanmadı.");
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertTrue(
            ctx.hesapPage().talepListedeYokMu(baslik), "Vazgeçilen talep oluşturulmuş: " + baslik);

    ReportManager.pass("Vazgeçilen talep oluşturulmadı.");
  }

  /** Başlıktaki HTML etiketlerinin işlenmeden (kaçırılıp ya da silinip) gösterildiğini doğrular. */
  @Test
  public void talepBasligindakiHtmlIslenmez() {

    TestContext ctx = hesabimAcikHazirlik();
    String isaret = TestDataUtil.dinamikAdOlusturma("otomasyon_talep_html");
    String hamBaslik = "<b>" + isaret + "</b>";

    talepGonderme(ctx, hamBaslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");

    // Başlık link olarak gösterildiği için HTML'de <a> bulunur; aranan, gerçek bir <b> etiketi.
    String html = ctx.hesapPage().talepBasligiHtmlOkuma(isaret);
    Assert.assertFalse(
            html.toLowerCase().contains("<b>"), "Talep başlığındaki HTML işlendi: " + html);

    ReportManager.pass("Talep başlığındaki HTML işlenmedi: " + html);
  }

  private void talepGonderme(TestContext ctx, String baslik, boolean herkeseAcik) {
    talepGonderme(ctx, baslik, TALEP_AMACI, herkeseAcik);
  }

  /** Talep formunu açar, bilgileri girer ve gönderir; amaç null ise alan boş bırakılır. */
  private void talepGonderme(TestContext ctx, String baslik, String amac, boolean herkeseAcik) {
    ReportManager.step(
            "Veri talebi oluşturuluyor: " + baslik + (amac == null ? " (amaç boş)" : ""));
    ctx.hesapPage().talepFormunuAcma();
    Assert.assertTrue(ctx.hesapPage().talepFormuAcikMi(), "Ön koşul: talep formu açılmadı.");
    ctx.hesapPage().talepBilgileriniGirme(baslik, amac, herkeseAcik);
    ctx.hesapPage().talebiGonderme();
    Assert.assertTrue(
            ctx.hesapPage().talepAlindiMesajiGorunurMu(),
            "Ön koşul: talep gönderilemedi (\"Talebiniz alındı\" görünmedi): " + baslik);
  }

  // =====================================================================
  // Talep yönetimi
  //
  // Talep oluşturulunca "Onay bekliyor" durumuna düşer. Yönetici (onay rolü) talebi onaylayınca
  // "Açık" olur; sonra bir veri setiyle karşılandı olarak kapatılır ya da reddedilir.
  // =====================================================================

  /**
   * Yöneticinin bekleyen talebi onayladığını (talep oturumsuz ziyaretçiye görünür olur), yorum
   * eklediğini, veri seti seçmeden kapatamadığını, bir veri setiyle karşılandı olarak kapattığını
   * (kabul edilen veri seti bağlantısı detayı açar) ve talebi yeniden açabildiğini doğrular. Her
   * durumda yalnız o duruma uygun yönetici düğmeleri görünür; onay ve karşılama sonucu talep
   * sahibinin Taleplerim listesine yansır.
   */
  @Test
  public void talepOnaylanipKarsilanir() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    String yorum = "Otomasyon yorumu: " + baslik;
    talepGonderme(ctx, baslik, true);

    onayKullanicisiylaTalebiAcma(ctx, baslik);
    Assert.assertEquals(
            ctx.hesapPage().yoneticiDugmeleriniOkuma(),
            BEKLEYEN_TALEP_DUGMELERI,
            "Bekleyen talepteki yönetici düğmeleri farklı (Karşılandı olmamalı).");

    ReportManager.step("Talep onaylanıyor: " + baslik);
    ctx.hesapPage().talebiOnaylama();
    Assert.assertTrue(
            ctx.hesapPage().onaylandiMesajiGorunurMu(),
            "\"Talep onaylandı ve yayınlandı\" mesajı görünmedi.");
    Assert.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ACIK, "Onaylanan talebin durumu farklı.");
    Assert.assertEquals(
            ctx.hesapPage().yoneticiDugmeleriniOkuma(),
            ONAYLI_TALEP_DUGMELERI,
            "Onaylanan talepteki yönetici düğmeleri farklı (Onayla kalkmalı).");

    taleplerimdeDurumKontrolu(ctx, baslik, TALEP_ACIK);
    onaylananTalepOturumsuzGorunur(baslik);

    ReportManager.step("Talebe yorum ekleniyor.");
    ctx.hesapPage().yorumEkleme(yorum);
    Assert.assertTrue(ctx.hesapPage().yorumGorunurMu(yorum), "Eklenen yorum görünmedi.");

    ReportManager.step("Karşılandı paneli açılıyor; veri seti seçmeden kapatma denetleniyor.");
    ctx.hesapPage().karsilamaPaneliniAcma();
    Assert.assertFalse(
            ctx.hesapPage().karsilamaTamamlanabilirMi(),
            "Veri seti seçilmeden 'Karşılandı olarak kapat' tıklanabiliyor.");
    String veriSeti = ctx.hesapPage().ilkVeriSetiniSecme();
    Assert.assertTrue(
            ctx.hesapPage().karsilamaTamamlanabilirMi(),
            "Veri seti seçildiği halde 'Karşılandı olarak kapat' tıklanamıyor.");

    ReportManager.step("Talep karşılandı olarak kapatılıyor: " + baslik + " | " + veriSeti);
    ctx.hesapPage().karsilamayiTamamlama();
    Assert.assertTrue(
            ctx.hesapPage().karsilandiMesajiGorunurMu(),
            "\"Talep karşılandı olarak kapatıldı\" mesajı görünmedi.");
    Assert.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_KARSILANDI, "Karşılanan talebin durumu.");
    Assert.assertEquals(
            ctx.hesapPage().kabulEdilenVeriSetiOkuma(),
            veriSeti,
            "Kabul edilen veri seti seçilen veri seti değil.");
    kapanmisTalepteIslemYok(ctx);

    taleplerimdeDurumKontrolu(ctx, baslik, TALEP_KARSILANDI);

    ReportManager.step("Kabul edilen veri seti bağlantısı açılıyor: " + veriSeti);
    ctx.hesapPage().kabulEdilenVeriSetineGitme();
    Assert.assertTrue(
            new PublicPortalDataSetPage(page()).veriSetiSayfasiGoruntulendiMi(veriSeti),
            "Kabul edilen veri seti bağlantısı veri setinin detayını açmadı: " + veriSeti);
    page().goBack();

    ReportManager.step("Veri Talepleri > Tümü listesinde talebin durumu kontrol ediliyor.");
    ctx.hesapPage().veriTaleplerineDonme();
    ctx.hesapPage().talepDurumSekmesiAcma("Tümü");
    Assert.assertEquals(
            ctx.hesapPage().talepKartiDurumuOkuma(baslik),
            TALEP_KARSILANDI,
            "Listede talebin durumu farklı.");

    ReportManager.step("Karşılanan talep yeniden açılıyor: " + baslik);
    ctx.hesapPage().talepDetayiAcma(baslik);
    ctx.hesapPage().talebiYenidenAcma();
    Assert.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ACIK, "Yeniden açılan talebin durumu.");
    ctx.hesapPage().veriTaleplerineDonme();
    ctx.hesapPage().talepDurumSekmesiAcma(TALEP_ACIK);
    Assert.assertEquals(
            ctx.hesapPage().talepKartiDurumuOkuma(baslik),
            TALEP_ACIK,
            "Yeniden açılan talep '" + TALEP_ACIK + "' listesinde görünmüyor.");

    ReportManager.pass(
            "Talep onaylandı, karşılandı (" + veriSeti + ") ve yeniden açıldı: " + baslik);
  }

  /**
   * Onaylanan talebin oturum açmamış ziyaretçiye görünür olduğunu doğrular: "Talep kabul edildi"
   * listesinde çıkar, detayı açılır; detayda yorum yazma alanı ve yönetici işlemleri yoktur.
   * Yöneticinin oturumu bozulmasın diye ayrı, oturumsuz bir tarayıcı bağlamında yapılır.
   */
  private void onaylananTalepOturumsuzGorunur(String baslik) {
    Page anonim = oturumsuzSayfaAcma();
    try {
      PublicPortalRequestListPage liste = new PublicPortalRequestListPage(anonim);
      ReportManager.step("Onaylanan talep oturumsuz kontrol ediliyor: " + baslik);
      liste.listeyiAcma();
      liste.durumSekmesiAcma(TALEP_ACIK);
      liste.talepArama(baslik);

      SoftAssert soft = new SoftAssert();
      TalepKarti beklenen = new TalepKarti(baslik, TALEP_ACIK);
      soft.assertTrue(
              liste.kartlariOkuma().contains(beklenen),
              "Onaylanan talep '" + TALEP_ACIK + "' listesinde yok: " + liste.kartlariOkuma());

      liste.talepDetayiAcma(baslik);
      soft.assertTrue(liste.detayBasligiGorunurMu(baslik), "Talep detayı ziyaretçiye açılmadı.");
      soft.assertEquals(liste.detayDurumuOkuma(), TALEP_ACIK, "Ziyaretçinin gördüğü durum");
      soft.assertFalse(liste.yorumAlaniVarMi(), "Ziyaretçiye yorum yazma alanı gösteriliyor.");
      soft.assertFalse(
              liste.yonetimDugmesiVarMi(), "Ziyaretçiye yönetici işlem düğmeleri gösteriliyor.");
      soft.assertAll();
    } finally {
      anonim.context().close();
    }
  }
  /**
   * Yöneticinin talebi yalnızca yayında olan veri setleriyle karşılayabildiğini doğrular: Karşılandı
   * panelindeki her veri seti oturumsuz açılır, özel (yayında olmayan) veri seti aramada çıkmaz.
   * Talep kapatılmaz; test sonunda reddedilir.
   */
  @Test
  public void yayinlanmamisVeriSetiSecilemez() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    talepGonderme(ctx, baslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    String detayAdresi = ctx.hesapPage().talepDetayAdresiOkuma(baslik);

    try {
      onayKullanicisiylaTalebiAcma(ctx, baslik);
      ctx.hesapPage().talebiOnaylama();
      Assert.assertEquals(
              ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ACIK, "Ön koşul: talep onaylanmadı.");

      ReportManager.step("Karşılandı paneli açılıyor.");
      ctx.hesapPage().karsilamaPaneliniAcma();
      List<String> secenekler = ctx.hesapPage().panelSecenekleriniOkuma();
      ReportManager.info(
              "Panelde " + secenekler.size() + " veri seti | " + ctx.hesapPage().panelIpucuOkuma());
      Assert.assertFalse(secenekler.isEmpty(), "Ön koşul: panelde veri seti yok.");

      ReportManager.step("Paneldeki veri setleri oturumsuz açılıyor mu kontrol ediliyor.");
      List<String> acilmayanlar = oturumsuzAcilmayanlar(secenekler);
      Assert.assertTrue(
              acilmayanlar.isEmpty(), "Yayında olmayan veri seti seçilebiliyor: " + acilmayanlar);

      String[] ozel = ozelVeriSetiBulma();
      if (ozel == null) {
        ReportManager.warn("Katalogda özel veri seti yok; arama adımı kontrol edilmedi.");
      } else {
        ReportManager.step("Özel veri seti panelde aranıyor: " + ozel[1]);
        ctx.hesapPage().panelVeriSetiArama(ozel[1]);
        SoftAssert soft = new SoftAssert();
        soft.assertFalse(
                ctx.hesapPage().panelSecenekleriniOkuma().contains(ozel[0]),
                "Özel veri seti panelde seçilebiliyor: " + ozel[0]);
        soft.assertEquals(ctx.hesapPage().panelIpucuOkuma(), ESLESME_YOK, "Arama sonucu bilgisi");
        soft.assertFalse(
                ctx.hesapPage().karsilamaTamamlanabilirMi(),
                "Seçim yokken 'Karşılandı olarak kapat' tıklanabiliyor.");
        soft.assertAll();
      }

      ReportManager.pass("Talep yalnızca yayında olan veri setleriyle karşılanabiliyor.");
    } finally {
      talebiKapatma(ctx, detayAdresi, baslik);
    }
  }

  /** Verilen veri setlerinden oturum açmamış ziyaretçiye açılmayanları (yanıt koduyla) döner. */
  private List<String> oturumsuzAcilmayanlar(List<String> adlar) {
    String kok = new PublicPortalLoginPage(page()).kokAdresOkuma();
    Page anonim = oturumsuzSayfaAcma();
    try {
      return adlar.stream()
              .map(ad -> ad + " (" + anonim.request().get(kok + "/api/3/action/package_show?id=" + ad).status() + ")")
              .filter(sonuc -> !sonuc.endsWith("(200)"))
              .toList();
    } finally {
      anonim.context().close();
    }
  }

  /** Yöneticinin görebildiği özel bir veri setinin [ad, başlık] bilgisini döner; yoksa null. */
  private String[] ozelVeriSetiBulma() {
    String kok = new PublicPortalLoginPage(page()).kokAdresOkuma();
    APIResponse yanit =
            page()
                    .request()
                    .get(kok + "/api/3/action/package_search?fq=private:true&include_private=true&rows=1");
    if (!yanit.ok()) {
      return null;
    }
    try {
      JsonNode sonuclar = new ObjectMapper().readTree(yanit.text()).path("result").path("results");
      if (sonuclar.isEmpty()) {
        return null;
      }
      JsonNode veriSeti = sonuclar.get(0);
      return new String[] {veriSeti.path("name").asText(), veriSeti.path("title").asText()};
    } catch (Exception e) {
      ReportManager.warn("Özel veri seti aranamadı: " + e.getMessage());
      return null;
    }
  }
  /**
   * Taleplerim'de talep tarihinin ve son güncelleme tarihinin doğru gösterildiğini doğrular: yeni
   * talepte ikisi aynıdır ve bugünü gösterir; talep reddedilince talep tarihi değişmez, son
   * güncelleme tarihi ilerler. Ekranda görünen gün Türkiye saatine göre olmalıdır.
   */
  @Test
  public void talepTarihleriGosterilir() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    Instant baslangic = Instant.now();
    talepGonderme(ctx, baslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    String detayAdresi = ctx.hesapPage().talepDetayAdresiOkuma(baslik);

    List<TalepZamani> ilk = ctx.hesapPage().talepTarihleriOkuma(baslik);
    ReportManager.info("Yeni talebin tarihleri: " + ilk);
    Assert.assertEquals(ilk.size(), 2, "Talep satırında iki tarih (talep, son güncelleme) yok.");
    TalepZamani talepTarihi = ilk.get(0);

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            Duration.between(baslangic, talepTarihi.zaman()).abs().toMinutes() < 5,
            "Talep tarihi oluşturma anına yakın değil: " + talepTarihi.zaman());
    soft.assertEquals(
            ilk.get(1).zaman(), talepTarihi.zaman(), "Yeni talepte son güncelleme talep tarihi değil.");
    soft.assertNull(tarihHatasi("Talep tarihi", talepTarihi), tarihHatasi("Talep tarihi", talepTarihi));

    ReportManager.step("Talep yöneticiyle reddediliyor (güncelleme).");
    onayKullanicisiylaTalebiAcma(ctx, baslik);
    ctx.hesapPage().talebiReddetme(RET_GEREKCESI);

    ReportManager.step("Talep sahibinin Taleplerim'inde tarihler yeniden okunuyor.");
    ctx.loginPage().rolIleGirisYapma(PublicPortalRol.TALEP);
    ctx.hesapPage().hesabimAcma(ctx.kullanici());
    ctx.hesapPage().sekmeAcma("Taleplerim");
    List<PublicPortalAccountPage.TalepZamani> son = ctx.hesapPage().talepTarihleriOkuma(baslik);
    ReportManager.info("Retten sonra tarihler: " + son + " | " + detayAdresi);

    soft.assertEquals(son.get(0).zaman(), talepTarihi.zaman(), "Retten sonra talep tarihi değişti.");
    soft.assertTrue(
            son.get(1).zaman().isAfter(talepTarihi.zaman()),
            "Retten sonra son güncelleme tarihi ilerlemedi: " + son.get(1).zaman());
    soft.assertNull(
            tarihHatasi("Son güncelleme tarihi", son.get(1)),
            tarihHatasi("Son güncelleme tarihi", son.get(1)));
    soft.assertAll();

    ReportManager.pass("Talep tarihi ve son güncelleme tarihi doğru gösteriliyor: " + baslik);
  }

  /** Zamanı verilen saat dilimine göre "9 Aralık 2026" biçiminde döner. */
  private static String tarihMetni(Instant zaman, ZoneId bolge) {
    return zaman
            .atZone(bolge)
            .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.of("tr")));
  }

  /** Görünen tarih Türkiye saatine göre doğruysa null, değilse açıklayıcı hata mesajı döner. */
  private static String tarihHatasi(String alan, TalepZamani tarih) {
    String beklenen = tarihMetni(tarih.zaman(), TR_SAATI);
    if (beklenen.equals(tarih.gorunen())) {
      return null;
    }
    boolean utcGore = tarihMetni(tarih.zaman(), ZoneOffset.UTC).equals(tarih.gorunen());
    return alan + " '" + tarih.gorunen() + "' gösteriliyor, '" + beklenen + "' olmalı"
            + (utcGore ? " (tarih Türkiye saatine değil UTC'ye göre gösteriliyor)" : "");
  }
  /**
   * Yöneticinin bekleyen talebi gerekçeyle reddettiğini; talebin listede ve sahibinin Taleplerim
   * sekmesinde "Talep reddedildi" göründüğünü doğrular.
   */
  @Test
  public void talepReddetme() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    talepGonderme(ctx, baslik, true);

    onayKullanicisiylaTalebiAcma(ctx, baslik);

    ReportManager.step("Talep gerekçeyle reddediliyor: " + baslik);
    ctx.hesapPage().talebiReddetme(RET_GEREKCESI);
    Assert.assertTrue(
            ctx.hesapPage().reddedildiMesajiGorunurMu(), "\"Talep reddedildi\" mesajı görünmedi.");
    Assert.assertTrue(
            ctx.hesapPage().yorumGorunurMu(RET_GEREKCESI), "Ret gerekçesi yorum olarak eklenmedi.");
    Assert.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(),
            TALEP_REDDEDILDI,
            "Reddedilen talebin durumu farklı.");
    kapanmisTalepteIslemYok(ctx);

    ReportManager.step("Veri Talepleri > Tümü listesinde talebin durumu kontrol ediliyor.");
    ctx.hesapPage().veriTaleplerineDonme();
    ctx.hesapPage().talepDurumSekmesiAcma("Tümü");
    Assert.assertEquals(
            ctx.hesapPage().talepKartiDurumuOkuma(baslik),
            TALEP_REDDEDILDI,
            "Listede talebin durumu farklı.");

    ReportManager.step("Talep sahibine dönülüyor; Taleplerim'de sonuç kontrol ediliyor.");
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();
    ctx.loginPage().rolIleGirisYapma(PublicPortalRol.TALEP);
    ctx.hesapPage().hesabimAcma(kullanici);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertEquals(
            ctx.hesapPage().talepDurumuOkuma(baslik),
            TALEP_REDDEDILDI,
            "Reddedilen talep sahibinin Taleplerim listesinde reddedildi görünmüyor.");

    ReportManager.pass(
            "Talep reddedildi; listede ve sahibinin Taleplerim'inde görünüyor: " + baslik);
  }

  /**
   * Ret gerekçesi boşken ya da yalnız boşluktan oluşurken talebin reddedilemediğini doğrular:
   * pencerede "Talebi reddet" pasif kalır, Vazgeç'ten sonra talep bekliyor durumundadır. Test
   * sonunda talep gerekçeyle reddedilir; ortamda bekleyen talep birikmez.
   */
  @Test
  public void bosGerekceyleReddedilemez() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    talepGonderme(ctx, baslik, true);

    onayKullanicisiylaTalebiAcma(ctx, baslik);

    try {
      ReportManager.step("Ret penceresi gerekçe girilmeden açılıyor.");
      ctx.hesapPage().retPenceresiniAcma();
      Assert.assertFalse(
              ctx.hesapPage().onayDugmesiAktifMi(), "Gerekçe boşken 'Talebi reddet' tıklanabiliyor.");

      ReportManager.step("Gerekçeye yalnız boşluk yazılıyor.");
      ctx.hesapPage().retGerekcesiYazma("     ");
      Assert.assertFalse(
              ctx.hesapPage().onayDugmesiAktifMi(),
              "Gerekçe yalnız boşlukken 'Talebi reddet' tıklanabiliyor.");

      ReportManager.step("Gerekçe yazılıyor; düğmenin açıldığı kontrol ediliyor.");
      ctx.hesapPage().retGerekcesiYazma(RET_GEREKCESI);
      Assert.assertTrue(
              ctx.hesapPage().onayDugmesiAktifMi(), "Gerekçe yazıldığı halde 'Talebi reddet' pasif.");

      ctx.hesapPage().onayPenceresindenVazgecme();
      Assert.assertEquals(
              ctx.hesapPage().talepDetayDurumuOkuma(),
              TALEP_ONAY_BEKLIYOR,
              "Vazgeç'ten sonra talebin durumu değişti.");

      ReportManager.pass("Boş ve yalnız boşluk gerekçeyle talep reddedilemedi: " + baslik);
    } finally {
      bekleyenTalebiTemizleme(ctx, baslik);
    }
  }

  /** Test sonunda talep hâlâ bekliyorsa gerekçeyle reddeder; temizlik hatası testi bozmaz. */
  private void bekleyenTalebiTemizleme(TestContext ctx, String baslik) {
    try {
      ctx.hesapPage().sayfayiYenileme();
      if (TALEP_ONAY_BEKLIYOR.equals(ctx.hesapPage().talepDetayDurumuOkuma())) {
        ctx.hesapPage().talebiReddetme(RET_GEREKCESI);
        ReportManager.info("Temizlik: bekleyen talep reddedildi: " + baslik);
      }
    } catch (RuntimeException e) {
      ReportManager.warn("Temizlik: bekleyen talep reddedilemedi: " + baslik);
    }
  }

  /**
   * Talep sahibine geçip Taleplerim'de talebin durumunu kontrol eder, sonra onay kullanıcısıyla
   * talebin detayına geri döner.
   */
  private void taleplerimdeDurumKontrolu(TestContext ctx, String baslik, String beklenen) {
    String detayAdresi = page().url().replaceAll("[?#].*$", "");
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

    ReportManager.step("Talep sahibinin Taleplerim'inde durum kontrol ediliyor: " + beklenen);
    ctx.loginPage().rolIleGirisYapma(PublicPortalRol.TALEP);
    ctx.hesapPage().hesabimAcma(kullanici);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertEquals(
            ctx.hesapPage().talepDurumuOkuma(baslik),
            beklenen,
            "Talep sahibinin Taleplerim listesindeki durum farklı.");

    ctx.loginPage().rolIleGirisYapma(PublicPortalRol.ONAY);
    page().navigate(detayAdresi);
  }

  /** Kapanmış (karşılanmış ya da reddedilmiş) talepte Onayla, Reddet ve Karşılandı yoktur. */
  private void kapanmisTalepteIslemYok(TestContext ctx) {
    List<String> dugmeler = ctx.hesapPage().yoneticiDugmeleriniOkuma();
    ReportManager.info("Kapanmış talepteki yönetici düğmeleri: " + dugmeler);
    Assert.assertTrue(
            Collections.disjoint(dugmeler, List.of("Onayla", "Reddet", "Karşılandı")),
            "Kapanmış talepte onay, ret ya da karşılama düğmesi var: " + dugmeler);
  }

  /** Onay rolüne geçer ve "Onay bekliyor" listesinden talebin detayını açar. */
  private void onayKullanicisiylaTalebiAcma(TestContext ctx, String baslik) {
    ReportManager.step("Onay kullanıcısına geçiliyor: " + PublicPortalRol.ONAY.kullaniciAdi());
    ctx.loginPage().rolIleGirisYapma(PublicPortalRol.ONAY);
    Assert.assertTrue(
            ctx.loginPage().girisYapildiMi(PublicPortalRol.ONAY.kullaniciAdi()),
            "Ön koşul: onay kullanıcısıyla giriş yapılamadı.");

    ctx.hesapPage().onayBekleyenTalebiAcma(baslik);
    Assert.assertEquals(
            ctx.hesapPage().talepDetayDurumuOkuma(),
            TALEP_ONAY_BEKLIYOR,
            "Ön koşul: talep onay beklemiyor.");
  }

  // =====================================================================
  // Yetki ayrımı
  //
  // Talep rolü (portal.username.talep) yönetici olmayan bir kullanıcı, onay rolü
  // (portal.username.onay) yöneticidir. İkisi aynı kullanıcıysa bu testler yanlış sonuç verir.
  // =====================================================================

  /** Yönetici olmayan kullanıcının yönetim alanlarına erişemediğini doğrular. */
  @Test
  public void yetkisizYonetimeErisemez() {

    TestContext ctx = hesabimAcikHazirlik();
    SoftAssert soft = new SoftAssert();

    ReportManager.step("Hesap menüsünde Yönetim bağlantısı aranıyor.");
    soft.assertFalse(
            ctx.loginPage().yonetimLinkiVarMi(), "Yönetici olmayan kullanıcıda Yönetim görünüyor.");

    ReportManager.step("Yönetim sayfası (/ckan-admin/) doğrudan açılıyor.");
    Response yanit = page().navigate(ctx.loginPage().kokAdresOkuma() + "/ckan-admin/");
    ReportManager.info("Yönetim sayfası yanıtı: " + yanit.status() + " | " + page().url());
    soft.assertTrue(
            yanit.status() == 403 || page().url().contains("/user/login"),
            "Yönetici olmayan kullanıcıya yönetim sayfası açıldı: " + yanit.status());

    ReportManager.step("Veri Talepleri'nde 'Değerlendirme bekliyor' sekmesi aranıyor.");
    PublicPortalRequestListPage liste = new PublicPortalRequestListPage(page());
    liste.listeyiAcma();
    soft.assertFalse(
            liste.durumSekmeleriniOkuma().contains(TALEP_ONAY_BEKLIYOR),
            "Yönetici olmayan kullanıcıya 'Değerlendirme bekliyor' sekmesi gösteriliyor.");
    soft.assertAll();

    ReportManager.pass("Yönetici olmayan kullanıcı yönetim alanlarına erişemedi.");
  }
  /**
   * Yöneticinin hesap menüsünde Yönetim bağlantısını gördüğünü ve menüdeki "Hesabım" ile kendi
   * Hesabım sayfasına geçtiğini doğrular.
   */
  @Test
  public void yoneticiHesabimaGecer() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    PublicPortalAccountPage hesapPage = new PublicPortalAccountPage(page());
    String yonetici = PublicPortalRol.ONAY.kullaniciAdi();

    ReportManager.step("Yönetici olarak giriş yapılıyor: " + yonetici);
    loginPage.rolIleGirisYapma(PublicPortalRol.ONAY);
    Assert.assertTrue(loginPage.girisYapildiMi(yonetici), "Ön koşul: giriş yapılamadı.");
    Assert.assertTrue(
            loginPage.yonetimLinkiVarMi(), "Ön koşul: yöneticinin hesap menüsünde Yönetim yok.");

    ReportManager.step("Hesap menüsünden Hesabım açılıyor.");
    loginPage.hesapMenusundenHesabimAcma();

    Assert.assertTrue(
            hesapPage.hesabimAcikMi(yonetici),
            "Yönetici menüden kendi Hesabım sayfasına geçemedi: " + page().url());

    ReportManager.pass("Yönetici hesap menüsünden Hesabım sayfasına geçti.");
  }
  /**
   * Yönetici olmayan kullanıcının kendi talebini onaylayamadığını, reddedemediğini ve
   * karşılayamadığını doğrular: düğmeler görünmez, doğrudan gönderilen istek de durumu değiştirmez.
   * Talep sahibinin Taleplerim'i yalnız kendi talebini, yöneticinin bekleyen listesi ise bu talebi
   * içerir; talep, başka kullanıcının (yöneticinin) Genel Bakış'taki "Son taleplerim" listesinde ve
   * Taleplerim'inde görünmez.
   */
  @Test
  public void yetkisizTalepIslemiYapamaz() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    talepGonderme(ctx, baslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    Assert.assertTrue(
            ctx.hesapPage().talepListedeMi(baslik), "Talep sahibinin Taleplerim'inde yok: " + baslik);
    String detayAdresi = ctx.hesapPage().talepDetayAdresiOkuma(baslik);

    try {
      ReportManager.step("Talep sahibi kendi bekleyen talebinin detayını açıyor.");
      ctx.hesapPage().talepDetayiAcma(baslik);
      Assert.assertTrue(
              ctx.hesapPage().yoneticiDugmeleriniOkuma().isEmpty(),
              "Talep sahibine yönetici düğmeleri gösteriliyor: "
                      + ctx.hesapPage().yoneticiDugmeleriniOkuma());

      ReportManager.step("Onay ve ret istekleri doğrudan gönderiliyor.");
      durumIstegiGonderme(detayAdresi, "approve");
      durumIstegiGonderme(detayAdresi, "reject");

      ReportManager.step("Yöneticiyle talebin hâlâ beklediği kontrol ediliyor.");
      onayKullanicisiylaTalebiAcma(ctx, baslik);
      ctx.hesapPage().hesabimAcma(PublicPortalRol.ONAY.kullaniciAdi());
      List<SonTalep> yoneticininSonTalepleri = ctx.hesapPage().sonTalepleriOkuma();
      ReportManager.info("Yöneticinin son talepleri: " + yoneticininSonTalepleri);
      Assert.assertTrue(
              yoneticininSonTalepleri.stream().noneMatch(talep -> talep.baslik().equals(baslik)),
              "Başkasının talebi yöneticinin Son taleplerim listesinde görünüyor: " + baslik);
      ctx.hesapPage().sekmeAcma("Taleplerim");
      Assert.assertTrue(
              ctx.hesapPage().talepListedeYokMu(baslik),
              "Başkasının talebi yöneticinin Taleplerim listesinde görünüyor: " + baslik);

      ReportManager.step("Yönetici talebi onaylıyor.");
      ctx.hesapPage().onayBekleyenTalebiAcma(baslik);
      ctx.hesapPage().talebiOnaylama();
      Assert.assertEquals(
              ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ACIK, "Ön koşul: talep onaylanmadı.");

      ReportManager.step("Talep sahibi onaylanan talepte işlem düğmesi arıyor.");
      ctx.loginPage().rolIleGirisYapma(PublicPortalRol.TALEP);
      page().navigate(ctx.loginPage().kokAdresOkuma() + detayAdresi);
      Assert.assertTrue(
              ctx.hesapPage().yoneticiDugmeleriniOkuma().isEmpty(),
              "Onaylanan talepte sahibine Karşılandı / Reddet gösteriliyor: "
                      + ctx.hesapPage().yoneticiDugmeleriniOkuma());

      ReportManager.pass("Yönetici olmayan kullanıcı talep üzerinde işlem yapamadı: " + baslik);
    } finally {
      talebiKapatma(ctx, detayAdresi, baslik);
    }
  }

  /** Yöneticinin oluşturduğu bekleyen talebin diğer kayıtlı kullanıcıdan gizlendiğini doğrular. */
  @Test
  public void bekleyenTalepDigerindenGizli() {

    TestContext ctx = hesabimAcikHazirlik(PublicPortalRol.ONAY);
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    talepGonderme(ctx, baslik, true);
    ctx.hesapPage().sekmeAcma("Taleplerim");
    String detayAdresi = ctx.hesapPage().talepDetayAdresiOkuma(baslik);

    try {
      ReportManager.step("Diğer kullanıcıyla Veri Talepleri'nde bekleyen talep aranıyor.");
      ctx.loginPage().rolIleGirisYapma(PublicPortalRol.TALEP);
      PublicPortalRequestListPage liste = new PublicPortalRequestListPage(page());
      liste.listeyiAcma();
      liste.talepArama(baslik);

      SoftAssert soft = new SoftAssert();
      soft.assertTrue(
              liste.kartlariOkuma().isEmpty(),
              "Bekleyen talep diğer kullanıcının listesinde görünüyor: " + baslik);

      ReportManager.step("Diğer kullanıcıyla talebin detay adresi açılıyor: " + detayAdresi);
      liste.talepDetayAdresiniAcma(detayAdresi);
      soft.assertFalse(
              liste.detayBasligiGorunurMu(baslik), "Bekleyen talebin detayı diğer kullanıcıya açıldı.");
      soft.assertAll();

      ReportManager.pass("Bekleyen talep diğer kayıtlı kullanıcıdan gizlendi: " + baslik);
    } finally {
      talebiKapatma(ctx, detayAdresi, baslik);
    }
  }

  /**
   * Açık oturumla talep detayının durum adresine doğrudan istek gönderir (ekrandaki düğmeyi
   * kullanmadan). Yanıt kodu yalnız bilgi için loglanır; sonucu talebin durumu gösterir.
   */
  private void durumIstegiGonderme(String detayAdresi, String islem) {
    String token = page().locator("meta[name='_csrf_token']").getAttribute("content");
    String adres = new PublicPortalLoginPage(page()).kokAdresOkuma() + detayAdresi + "/status";
    APIResponse yanit =
            page()
                    .request()
                    .post(
                            adres,
                            RequestOptions.create()
                                    .setForm(
                                            FormData.create()
                                                    .set("_csrf_token", token)
                                                    .set("action", islem)
                                                    .set("note", RET_GEREKCESI))
                                    .setMaxRedirects(0));
    ReportManager.info("Yetkisiz '" + islem + "' isteğinin yanıtı: " + yanit.status());
  }

  /**
   * Test sonunda talebi yöneticiyle reddederek kapatır (bekleyen ve onaylanmış talep
   * reddedilebilir). Temizlik hatası testi bozmaz.
   */
  private void talebiKapatma(TestContext ctx, String detayAdresi, String baslik) {
    try {
      ctx.loginPage().rolIleGirisYapma(PublicPortalRol.ONAY);
      page().navigate(ctx.loginPage().kokAdresOkuma() + detayAdresi);
      String durum = ctx.hesapPage().talepDetayDurumuOkuma();
      if (TALEP_ONAY_BEKLIYOR.equals(durum) || TALEP_ACIK.equals(durum)) {
        ctx.hesapPage().talebiReddetme(RET_GEREKCESI);
        ReportManager.info("Temizlik: talep reddedilerek kapatıldı: " + baslik);
      }
    } catch (RuntimeException e) {
      ReportManager.warn("Temizlik: talep kapatılamadı: " + baslik);
    }
  }

  // =====================================================================
  // Genel Bakış
  // =====================================================================

  /** Genel Bakış'ta kullanıcının adı, kullanıcı adı, üyelik tarihi, e-postası ve sayıları. */
  @Test
  public void profilOzetiGoruntulenir() {

    TestContext ctx = hesabimAcikHazirlik();

    List<String> bilgiler = ctx.hesapPage().profilBilgileriniOkuma();
    Map<String, Integer> sayilar = ctx.hesapPage().profilSayilariniOkuma();
    ReportManager.info("Profil bilgileri: " + bilgiler + " | Sayılar: " + sayilar);

    SoftAssert soft = new SoftAssert();
    soft.assertFalse(ctx.hesapPage().profilAdiOkuma().isEmpty(), "Profil adı boş.");
    soft.assertTrue(
            bilgiler.contains("@" + ctx.kullanici()), "Kullanıcı adı gösterilmiyor: " + bilgiler);
    soft.assertTrue(
            bilgiler.stream().anyMatch(b -> b.endsWith("tarihinden beri üye")),
            "Üyelik tarihi gösterilmiyor: " + bilgiler);
    soft.assertTrue(
            ctx.hesapPage().profilEpostasiOkuma().contains("@"), "Profilde e-posta gösterilmiyor.");
    soft.assertTrue(
            sayilar.keySet().containsAll(BEKLENEN_PROFIL_SAYILARI),
            "Profil özetinde beklenen sayılar yok: " + sayilar.keySet());
    soft.assertAll();

    ReportManager.pass("Genel Bakış'ta profil özeti görüntülendi.");
  }

  /** Genel Bakış'taki "Veri setlerini keşfedin" kartının Veri Setleri'ni açtığını doğrular. */
  @Test
  public void veriSetleriKesfetAcilir() {

    TestContext ctx = hesabimAcikHazirlik();
    Assert.assertTrue(
            ctx.hesapPage().hizliErisimBasliklariniOkuma().contains(KESFET_KARTI),
            "Hızlı erişimde '" + KESFET_KARTI + "' kartı yok.");

    ReportManager.step("'" + KESFET_KARTI + "' kartına tıklanıyor.");
    ctx.hesapPage().hizliErisimAcma(KESFET_KARTI);

    Assert.assertTrue(
            ctx.hesapPage().getCurrentUrl().contains("/dataset"),
            "Veri Setleri sayfası açılmadı: " + ctx.hesapPage().getCurrentUrl());

    ReportManager.pass("Genel Bakış'tan Veri Setleri sayfasına geçildi.");
  }

  /**
   * Yeni talep oluşturulunca Genel Bakış'taki "veri talebi" sayısının arttığını ve talebin "Son
   * taleplerim" listesinde bugünün tarihi ve "Değerlendirme bekliyor" durumuyla göründüğünü
   * doğrular. Paralel testler aynı kullanıcıyla talep açabildiği için sayının tam bir artması ve
   * talebin listenin başında olması beklenmez.
   */
  @Test
  public void talepSayisiVeSonTalepler() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");

    int onceki = ctx.hesapPage().profilSayilariniOkuma().getOrDefault(VERI_TALEBI, -1);
    ReportManager.info("Talepten önce veri talebi sayısı: " + onceki);
    talepGonderme(ctx, baslik, true);

    ctx.hesapPage().hesabimAcma(ctx.kullanici());
    int sonraki = ctx.hesapPage().profilSayilariniOkuma().getOrDefault(VERI_TALEBI, -1);
    List<SonTalep> sonTalepler = ctx.hesapPage().sonTalepleriOkuma();
    ReportManager.info("Talepten sonra sayı: " + sonraki + " | Son talepler: " + sonTalepler);

    // Tarih gösterimi talepTarihleriGosterilir'de kontrol edilir; burada gece 00–03 arası
    // bilinen UTC hatasından düşmemek için iki tarih de kabul edilir.
    Instant simdi = Instant.now();
    List<SonTalep> beklenenler =
            List.of(
                    new SonTalep(baslik, tarihMetni(simdi, TR_SAATI), TALEP_ONAY_BEKLIYOR),
                    new SonTalep(baslik, tarihMetni(simdi, ZoneOffset.UTC), TALEP_ONAY_BEKLIYOR));
    SoftAssert soft = new SoftAssert();
    // Paralel testler aynı kullanıcıyla talep açabildiği için sayı birden fazla artabilir.
    soft.assertTrue(
            sonraki > onceki,
            "Genel Bakış'taki veri talebi sayısı artmadı: " + onceki + " → " + sonraki);
    soft.assertFalse(sonTalepler.isEmpty(), "Son taleplerim listesi boş.");
    soft.assertTrue(sonTalepler.size() <= 3, "Son taleplerim 3'ten fazla: " + sonTalepler);
    soft.assertTrue(
            beklenenler.stream().anyMatch(sonTalepler::contains),
            "Yeni talep Son taleplerim'de yok ya da bilgileri farklı: " + sonTalepler);
    soft.assertEquals(
            ctx.hesapPage().tumTaleplerAdresiOkuma(),
            "/user/" + ctx.kullanici() + "/datarequests",
            "'Tümünü gör' Taleplerim'e gitmiyor.");
    soft.assertAll();

    ReportManager.pass("Talep sayısı arttı ve yeni talep Son taleplerim'de: " + baslik);
  }

  // =====================================================================
  // Takip
  //
  // Takip "otomasyon_" ile başlayan bir veri setinde yapılır ve test sonunda bırakılır.
  // =====================================================================

  /** Oturum açmadan "Takip Et"e tıklanınca giriş ekranına yönlendirildiğini doğrular. */
  @Test
  public void oturumsuzTakipEdemez() {

    otomasyonVeriSetiniAcma();
    PublicPortalDataSetPage veriSetiPage = new PublicPortalDataSetPage(page());
    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());

    ReportManager.step("Oturumsuz Takip Et'e tıklanıyor.");
    veriSetiPage.takipDugmesineTiklama();

    Assert.assertTrue(
            loginPage.girisEkraniAcikMi(), "Oturumsuz takipte giriş ekranına yönlendirilmedi.");
    Assert.assertTrue(
            loginPage.adresAlma().contains("/user/login"),
            "Adres giriş sayfası değil: " + loginPage.adresAlma());

    ReportManager.pass("Oturumsuz kullanıcı takip yerine giriş ekranına yönlendirildi.");
  }

  /**
   * Takip edilen veri setinin Takip Ettiklerim sekmesinde listelendiğini, listeden detayının
   * açıldığını ve Genel Bakış'taki "takip edilen veri seti" sayısının bir arttığını; çıkış yapılıp
   * yeniden girişten sonra takibin listede korunduğunu ve başka kullanıcının Takip Ettiklerim'inde
   * görünmediğini; takip bırakılınca listeden çıktığını ve sayının eski değerine döndüğünü doğrular.
   */
  @Test
  public void takipEdilenListelenir() {

    TestContext ctx = hesabimAcikHazirlik();
    int onceki = ctx.hesapPage().profilSayilariniOkuma().getOrDefault(TAKIP_SAYISI, -1);
    ReportManager.info("Takipten önce takip edilen veri seti sayısı: " + onceki);

    String veriSeti = otomasyonVeriSetiniAcma();
    PublicPortalDataSetPage veriSetiPage = new PublicPortalDataSetPage(page());
    String veriSetiAdresi = veriSetiPage.getCurrentUrl();
    Assert.assertTrue(
            veriSetiPage.takipEdilmiyorMu(), "Ön koşul: veri seti zaten takip ediliyor: " + veriSeti);

    try {
      ReportManager.step("Veri seti takip ediliyor: " + veriSeti);
      veriSetiPage.takipDurumunuDegistirme();
      ReportManager.info("Takipten sonra düğme: " + veriSetiPage.takipDugmesiMetni());

      ReportManager.step("Genel Bakış'taki takip sayısı kontrol ediliyor.");
      ctx.hesapPage().hesabimAcma(ctx.kullanici());
      int sonraki = ctx.hesapPage().profilSayilariniOkuma().getOrDefault(TAKIP_SAYISI, -1);
      SoftAssert soft = new SoftAssert();
      soft.assertEquals(
              sonraki, onceki + 1, "Genel Bakış'taki takip edilen veri seti sayısı artmadı.");

      ReportManager.step("Takip Ettiklerim sekmesi açılıyor.");
      ctx.hesapPage().sekmeAcma("Takip Ettiklerim");
      soft.assertTrue(
              ctx.hesapPage().getCurrentUrl().endsWith("/user/" + ctx.kullanici() + "/followed"),
              "Takip Ettiklerim açılmadı: " + ctx.hesapPage().getCurrentUrl());
      soft.assertEquals(
              ctx.hesapPage().takipSayisiOkuma(), onceki + 1, "Takip Ettiklerim'deki sayı farklı.");
      soft.assertTrue(
              ctx.hesapPage().takipListesindeMi(veriSeti),
              "Takip edilen veri seti listede yok: " + veriSeti);
      soft.assertAll();

      ReportManager.step("Çıkış yapılıp aynı kullanıcıyla yeniden giriş yapılıyor.");
      ctx.loginPage().cikisYapma();
      ctx.loginPage().gercekGirisYapma(ctx.rol());
      ctx.hesapPage().hesabimAcma(ctx.kullanici());
      ctx.hesapPage().sekmeAcma("Takip Ettiklerim");
      Assert.assertTrue(
              ctx.hesapPage().takipListesindeMi(veriSeti),
              "Yeniden girişten sonra takip edilen veri seti listede yok: " + veriSeti);

      PublicPortalRol diger = PublicPortalRol.ONAY;
      if (diger.kullaniciAdi().equals(ctx.kullanici())) {
        ReportManager.warn("Diğer kullanıcı aynı hesap; başka kullanıcının listesi kontrol edilmedi.");
      } else {
        ReportManager.step("Diğer kullanıcının Takip Ettiklerim'i kontrol ediliyor: " + diger.kullaniciAdi());
        ctx.loginPage().rolIleGirisYapma(diger);
        ctx.hesapPage().hesabimAcma(diger.kullaniciAdi());
        ctx.hesapPage().sekmeAcma("Takip Ettiklerim");
        Assert.assertFalse(
                ctx.hesapPage().takipListesindeMi(veriSeti),
                "Başka kullanıcının takibi diğer kullanıcının listesinde görünüyor: " + veriSeti);

        ctx.loginPage().rolIleGirisYapma(ctx.rol());
        ctx.hesapPage().hesabimAcma(ctx.kullanici());
        ctx.hesapPage().sekmeAcma("Takip Ettiklerim");
      }

      ReportManager.step("Listeden veri setinin detayı açılıyor.");
      ctx.hesapPage().takipListesindenAcma(veriSeti);
      Assert.assertTrue(
              veriSetiPage.veriSetiSayfasiGoruntulendiMi(veriSeti),
              "Takip Ettiklerim'den veri setinin detayı açılmadı: " + veriSeti);

      ReportManager.step("Takip bırakılıyor: " + veriSeti);
      veriSetiPage.takipDurumunuDegistirme();
      Assert.assertTrue(
              veriSetiPage.takipEdilmiyorMu(), "Takip bırakılmadı; düğme hâlâ takipte görünüyor.");

      ReportManager.step("Takip bırakıldıktan sonra sayı ve liste kontrol ediliyor.");
      ctx.hesapPage().hesabimAcma(ctx.kullanici());
      int birakmaSonrasi = ctx.hesapPage().profilSayilariniOkuma().getOrDefault(TAKIP_SAYISI, -1);
      SoftAssert birakma = new SoftAssert();
      birakma.assertEquals(
              birakmaSonrasi, onceki, "Takip bırakılınca Genel Bakış'taki sayı azalmadı.");
      ctx.hesapPage().sekmeAcma("Takip Ettiklerim");
      birakma.assertFalse(
              ctx.hesapPage().takipListesindeMi(veriSeti),
              "Takibi bırakılan veri seti hâlâ Takip Ettiklerim'de: " + veriSeti);
      birakma.assertAll();

      ReportManager.pass(
              "Veri seti takip edildi, listelendi, detayı açıldı ve takip bırakıldı: " + veriSeti);
    } finally {
      // Diğer kullanıcıdayken düşerse takip, sahibinin oturumuyla bırakılsın.
      try {
        ctx.loginPage().rolIleGirisYapma(ctx.rol());
      } catch (RuntimeException e) {
        ReportManager.warn("Temizlik: takip sahibiyle yeniden giriş yapılamadı.");
      }
      takibiBirakma(veriSetiPage, veriSetiAdresi, veriSeti);
    }
  }

  /** Portalda "otomasyon_" ile arayıp ilk sonucun detayını açar; veri setinin adını döner. */
  private String otomasyonVeriSetiniAcma() {
    PublicPortalSearchPage aramaPage = new PublicPortalSearchPage(page());
    aramaPage.portaliAcma();
    aramaPage.veriSetiArama("otomasyon_");
    List<SonucKarti> kartlar = aramaPage.sonucKartlariniOkuma();
    Assert.assertFalse(kartlar.isEmpty(), "Ön koşul: 'otomasyon_' ile veri seti bulunamadı.");

    String veriSeti = kartlar.get(0).baslik();
    ReportManager.step("Veri seti açılıyor: " + veriSeti);
    aramaPage.veriSetiAcma(veriSeti);
    Assert.assertTrue(
            new PublicPortalDataSetPage(page()).veriSetiSayfasiGoruntulendiMi(veriSeti),
            "Ön koşul: veri setinin detayı açılmadı: " + veriSeti);
    return veriSeti;
  }

  /** Test sonunda veri seti hâlâ takip ediliyorsa takibi bırakır; temizlik hatası testi bozmaz. */
  private void takibiBirakma(PublicPortalDataSetPage veriSetiPage, String adres, String veriSeti) {
    try {
      veriSetiPage.tamAdresAcma(adres);
      if (!veriSetiPage.takipEdilmiyorMu()) {
        veriSetiPage.takipDurumunuDegistirme();
        ReportManager.info("Temizlik: takip bırakıldı: " + veriSeti);
      }
    } catch (RuntimeException e) {
      ReportManager.warn("Temizlik: takip bırakılamadı: " + veriSeti);
    }
  }

  // =====================================================================
  // Profil Ayarları
  // =====================================================================

  /** Profil Ayarları'nın açıldığını, bölümlerin ve kullanıcının bilgilerinin geldiğini doğrular. */
  @Test
  public void profilAyarlariAcilir() {

    TestContext ctx = hesabimAcikHazirlik();
    ReportManager.step("Profil Ayarları sekmesine geçiliyor.");
    ctx.hesapPage().sekmeAcma("Profil Ayarları");

    Assert.assertTrue(ctx.hesapPage().profilAyarlariAcikMi(), "Profil Ayarları açılmadı.");
    Assert.assertEquals(
            ctx.hesapPage().profilBolumleriniOkuma(),
            List.of("Profil bilgileri", "Şifre"),
            "Profil Ayarları bölümleri farklı.");
    Assert.assertEquals(
            ctx.hesapPage().profilKullaniciAdiOkuma(),
            ctx.kullanici(),
            "Kullanıcı adı alanında oturumdaki kullanıcı yok.");
    Assert.assertTrue(
            ctx.hesapPage().profilFormEpostasiOkuma().contains("@"), "E-posta alanı dolu gelmedi.");
    Assert.assertTrue(ctx.hesapPage().sifreAlanlariBosMu(), "Şifre alanları boş gelmedi.");

    ReportManager.pass("Profil Ayarları kullanıcının bilgileriyle açıldı.");
  }

  /**
   * Profil Ayarları'nda kullanıcı adının değiştirilemediğini doğrular: alanın altında "Kullanıcı
   * adı değiştirilemez." notu görünür, alan düzenlenemez ve klavyeyle yazılan metin alana girmez.
   * Form kaydedilmez.
   */
  @Test
  public void kullaniciAdiDegistirilemez() {

    TestContext ctx = hesabimAcikHazirlik();
    ctx.hesapPage().sekmeAcma("Profil Ayarları");
    Assert.assertTrue(
            ctx.hesapPage().profilAyarlariAcikMi(), "Ön koşul: Profil Ayarları açılmadı.");

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            ctx.hesapPage().profilNotuGorunurMu(KULLANICI_ADI_NOTU),
            "'" + KULLANICI_ADI_NOTU + "' notu görünmüyor.");
    soft.assertFalse(
            ctx.hesapPage().kullaniciAdiDuzenlenebilirMi(), "Kullanıcı adı alanı düzenlenebiliyor.");

    ReportManager.step("Kullanıcı adı alanına yazılmaya çalışılıyor.");
    ctx.hesapPage().kullaniciAdinaYazmaDenemesi("_degisti");
    soft.assertEquals(
            ctx.hesapPage().profilKullaniciAdiOkuma(),
            ctx.kullanici(),
            "Kullanıcı adı alanına yazılabildi.");
    soft.assertAll();

    ReportManager.pass("Kullanıcı adı alanı salt okunur; değiştirilemiyor.");
  }

  /**
   * Profil Ayarları'nda Hakkında alanına yazılan metnin kaydedildiğini ve Hesabım'dan çıkıp Profil
   * Ayarları yeniden açıldığında korunduğunu doğrular. Test sonunda alanın eski değeri geri yazılır.
   */
  @Test
  public void hakkimdaGuncellenir() {

    TestContext ctx = hesabimAcikHazirlik();
    ctx.hesapPage().sekmeAcma("Profil Ayarları");
    Assert.assertTrue(
            ctx.hesapPage().profilAyarlariAcikMi(), "Ön koşul: Profil Ayarları açılmadı.");

    String eskiMetin = ctx.hesapPage().hakkimdaOkuma();
    String yeniMetin = "otomasyon hakkımda " + System.currentTimeMillis();
    ReportManager.info("Hakkında alanının önceki değeri: '" + eskiMetin + "'");

    try {
      ReportManager.step("Hakkında alanına yeni metin yazılıp kaydediliyor: " + yeniMetin);
      ctx.hesapPage().hakkimdaKaydetme(yeniMetin);
      String mesaj = ctx.hesapPage().basariMesajiOkuma();
      Assert.assertFalse(mesaj.isEmpty(), "Kaydetmeden sonra başarı mesajı gösterilmedi.");
      ReportManager.info("Kaydetme mesajı: " + mesaj);

      ReportManager.step("Ana sayfaya çıkılıp Hesabım > Profil Ayarları yeniden açılıyor.");
      ctx.loginPage().anaSayfaAcma();
      ctx.hesapPage().hesabimAcma(ctx.kullanici());
      ctx.hesapPage().sekmeAcma("Profil Ayarları");
      Assert.assertEquals(
              ctx.hesapPage().hakkimdaOkuma(),
              yeniMetin,
              "Yeniden açılan Profil Ayarları'nda Hakkında alanı korunmadı.");

      ReportManager.pass("Hakkında alanı kaydedildi ve yeniden açılınca korundu: " + yeniMetin);
    } finally {
      try {
        ctx.hesapPage().hesabimAcma(ctx.kullanici());
        ctx.hesapPage().sekmeAcma("Profil Ayarları");
        ctx.hesapPage().hakkimdaKaydetme(eskiMetin);
        ReportManager.info("Temizlik: Hakkında alanının eski değeri geri yazıldı.");
      } catch (RuntimeException e) {
        ReportManager.warn("Temizlik: Hakkında alanının eski değeri geri yazılamadı.");
      }
    }
  }

  /**
   * Yanlış mevcut şifreyle şifre değiştirilemediğini doğrular. Yeni şifre alanlarına kullanıcının
   * kendi şifresi yazılır: sistem yanlış mevcut şifreyi kabul etse bile şifre değişmez.
   */
  @Test
  public void yanlisSifreIleDegismez() {

    TestContext ctx = hesabimAcikHazirlik();
    ctx.hesapPage().sekmeAcma("Profil Ayarları");
    Assert.assertTrue(
            ctx.hesapPage().profilAyarlariAcikMi(), "Ön koşul: Profil Ayarları açılmadı.");

    ReportManager.step("Yanlış mevcut şifreyle şifre değiştirme deneniyor.");
    ctx.hesapPage().sifreDegistirmeDenemesi(HATALI_MEVCUT_SIFRE, ctx.rol().parola());
    String hata = ctx.hesapPage().sifreHatasiOkuma();

    Assert.assertFalse(hata.isEmpty(), "Yanlış mevcut şifre için hata gösterilmedi.");
    Assert.assertTrue(ctx.hesapPage().profilAyarlariAcikMi(), "Profil Ayarları'ndan çıkıldı.");

    ReportManager.pass("Yanlış mevcut şifreyle şifre değiştirilemedi. Hata: " + hata);
  }

  // =====================================================================
  // API anahtarları
  //
  // Talep rolü (yönetici olmayan kullanıcı) API anahtarı oluşturamaz; bu testler onay
  // rolüyle (portal.username.onay) yapılır.
  // =====================================================================

  /** Oluşturulan anahtarın değerinin gösterildiğini ve listede göründüğünü doğrular. */
  @Test
  public void apiAnahtariOlusturma() {

    TestContext ctx = hesabimAcikHazirlik(PublicPortalRol.ONAY);
    String anahtarAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_anahtar");

    try {
      anahtarOlusturma(ctx, anahtarAdi);
      Assert.assertTrue(
              ctx.hesapPage().anahtarListedeMi(anahtarAdi), "Anahtar listede yok: " + anahtarAdi);

      ReportManager.pass("API anahtarı oluşturuldu: " + anahtarAdi);
    } finally {
      anahtarIptalEtme(ctx, anahtarAdi);
    }
  }

  /** Anahtar değerinin sayfa yenilendikten sonra bir daha gösterilmediğini doğrular. */
  @Test
  public void apiAnahtariTekKezGorunur() {

    TestContext ctx = hesabimAcikHazirlik(PublicPortalRol.ONAY);
    String anahtarAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_anahtar");

    try {
      anahtarOlusturma(ctx, anahtarAdi);
      ctx.hesapPage().sayfayiYenileme();

      Assert.assertFalse(
              ctx.hesapPage().anahtarDegeriGorunuyorMu(),
              "Anahtar değeri sayfa yenilendikten sonra hâlâ görünüyor.");
      Assert.assertTrue(
              ctx.hesapPage().anahtarListedeMi(anahtarAdi), "Anahtar listede yok: " + anahtarAdi);

      ReportManager.pass("Anahtar değeri yalnız oluşturulduğu anda gösterildi.");
    } finally {
      anahtarIptalEtme(ctx, anahtarAdi);
    }
  }

  /** Oluşturulan anahtarla yetki gerektiren API çağrısının başarılı olduğunu doğrular. */
  @Test
  public void apiAnahtariIleApiCalisir() {

    TestContext ctx = hesabimAcikHazirlik(PublicPortalRol.ONAY);
    String anahtarAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_anahtar");

    try {
      String anahtar = anahtarOlusturma(ctx, anahtarAdi);

      ApiYanit yanit =
              PublicPortalApi.portaldan().anahtarIleAnahtarListesiGetir(anahtar, ctx.kullanici());
      Assert.assertTrue(
              PublicPortalApi.apiBasariliMi(yanit),
              "Anahtarla API çağrısı başarısız | Durum: " + yanit.durumKodu());

      ReportManager.pass("API anahtarıyla yetkili çağrı başarılı.");
    } finally {
      anahtarIptalEtme(ctx, anahtarAdi);
    }
  }

  /** İptal edilen anahtarla API çağrısının reddedildiğini doğrular. */
  @Test
  public void iptalEdilenApiAnahtariCalismaz() {

    TestContext ctx = hesabimAcikHazirlik(PublicPortalRol.ONAY);
    String anahtarAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_anahtar");
    String kullanici = ctx.kullanici();
    PublicPortalApi api = PublicPortalApi.portaldan();

    String anahtar = anahtarOlusturma(ctx, anahtarAdi);
    Assert.assertTrue(
            PublicPortalApi.apiBasariliMi(api.anahtarIleAnahtarListesiGetir(anahtar, kullanici)),
            "Ön koşul: anahtar iptal edilmeden önce çalışmadı.");

    ReportManager.step("Anahtar iptal ediliyor: " + anahtarAdi);
    ctx.hesapPage().anahtarIptalEtme(anahtarAdi);
    Assert.assertTrue(
            ctx.hesapPage().anahtarListedeYokMu(anahtarAdi),
            "İptal edilen anahtar listede duruyor: " + anahtarAdi);

    ApiYanit yanit = api.anahtarIleAnahtarListesiGetir(anahtar, kullanici);
    Assert.assertFalse(
            PublicPortalApi.apiBasariliMi(yanit),
            "İptal edilen anahtarla API çağrısı başarılı oldu | Durum: " + yanit.durumKodu());

    ReportManager.pass("İptal edilen anahtarla API çağrısı reddedildi: " + yanit.durumKodu());
  }

  /** API Anahtarları sekmesinde anahtar oluşturur ve değerini döndürür (değer loglanmaz). */
  private String anahtarOlusturma(TestContext ctx, String anahtarAdi) {
    ReportManager.step("API anahtarı oluşturuluyor: " + anahtarAdi);
    ctx.hesapPage().sekmeAcma("API Anahtarları");
    ctx.hesapPage().anahtarOlusturma(anahtarAdi);

    String anahtar = ctx.hesapPage().anahtarDegeriOkuma();
    Assert.assertFalse(anahtar.isEmpty(), "Ön koşul: oluşturulan anahtarın değeri gösterilmedi.");
    return anahtar;
  }

  /** Test sonunda anahtar hâlâ listedeyse iptal eder; temizlik hatası testi bozmaz. */
  private void anahtarIptalEtme(TestContext ctx, String anahtarAdi) {
    try {
      ctx.hesapPage().sekmeAcma("API Anahtarları");
      if (ctx.hesapPage().anahtarListedeMi(anahtarAdi)) {
        ctx.hesapPage().anahtarIptalEtme(anahtarAdi);
        ReportManager.info("Temizlik: API anahtarı iptal edildi: " + anahtarAdi);
      }
    } catch (RuntimeException e) {
      ReportManager.warn("Temizlik: API anahtarı iptal edilemedi: " + anahtarAdi);
    }
  }
}