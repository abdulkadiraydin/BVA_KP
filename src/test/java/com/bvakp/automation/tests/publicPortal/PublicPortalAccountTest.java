package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.api.core.ApiYanit;
import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.core.auth.PublicPortalRol;
import com.bvakp.automation.pages.publicPortal.PublicPortalAccountPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalDataSetPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalLoginPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage.TalepKarti;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import java.util.Map;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Kamuya açık portalda Hesabım testleri: veri talebi, talep yönetimi ve API anahtarları.
 *
 * <p>Talepler talep rolüyle ({@link PublicPortalRol#TALEP}) oluşturulur; onaylama, karşılama ve
 * reddetme için yönetici rolüne ({@link PublicPortalRol#ONAY}) geçilir. Her test kendi verisini
 * oluşturur (talep başlıkları ve anahtar adları "otomasyon_" ile başlar). Oluşturulan API
 * anahtarları test sonunda iptal edilir; anahtar değeri hiçbir zaman log'a ve rapora yazılmaz.
 */
public class PublicPortalAccountTest extends BaseTest {

  private static final String TALEP_AMACI = "Otomasyon testi kapsamında oluşturulan talep.";
  private static final String TALEP_ONAY_BEKLIYOR = "Değerlendirme bekliyor";
  private static final String TALEP_ACIK = "Talep kabul edildi";
  private static final String TALEP_KARSILANDI = "Veri erişime hazır";
  private static final String TALEP_REDDEDILDI = "Talep reddedildi";
  private static final String RET_GEREKCESI = "Otomasyon testi ret gerekçesi.";

  /** Tek bir testin kullandığı sayfa nesneleri. */
  private record TestContext(PublicPortalLoginPage loginPage, PublicPortalAccountPage hesapPage) {}

  /** Talep kullanıcısıyla giriş yapar ve Hesabım sayfasını açar. */
  private TestContext hesabimAcikHazirlik() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    PublicPortalAccountPage hesapPage = new PublicPortalAccountPage(page());
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

    ReportManager.step("Açık portala giriş yapılıyor: " + kullanici);
    loginPage.rolIleGirisYapma(PublicPortalRol.TALEP);
    Assert.assertTrue(loginPage.girisYapildiMi(kullanici), "Ön koşul: giriş yapılamadı.");

    hesapPage.hesabimAcma(kullanici);
    Assert.assertTrue(hesapPage.hesabimAcikMi(kullanici), "Ön koşul: Hesabım açılmadı.");

    return new TestContext(loginPage, hesapPage);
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
    soft.assertEquals(bilgiler.get("Oluşturan"), PublicPortalRol.TALEP.kullaniciAdi(), "Oluşturan");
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

    Page anonim = anonimSayfaAcma();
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
      String kullanici = PublicPortalRol.TALEP.kullaniciAdi();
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

  /** Talep formunu açar, doldurur ve gönderir; talebin alındığını doğrular. */
  private void talepGonderme(TestContext ctx, String baslik, boolean herkeseAcik) {
    ReportManager.step("Veri talebi oluşturuluyor: " + baslik);
    ctx.hesapPage().talepFormunuAcma();
    Assert.assertTrue(ctx.hesapPage().talepFormuAcikMi(), "Ön koşul: talep formu açılmadı.");
    ctx.hesapPage().talepBilgileriniGirme(baslik, TALEP_AMACI, herkeseAcik);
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
   * (kabul edilen veri seti bağlantısı detayı açar) ve talebi yeniden açabildiğini doğrular.
   */
  @Test
  public void talepOnaylanipKarsilanir() {

    TestContext ctx = hesabimAcikHazirlik();
    String baslik = TestDataUtil.dinamikAdOlusturma("otomasyon_talep");
    String yorum = "Otomasyon yorumu: " + baslik;
    talepGonderme(ctx, baslik, true);

    onayKullanicisiylaTalebiAcma(ctx, baslik);

    ReportManager.step("Talep onaylanıyor: " + baslik);
    ctx.hesapPage().talebiOnaylama();
    Assert.assertTrue(
        ctx.hesapPage().onaylandiMesajiGorunurMu(),
        "\"Talep onaylandı ve yayınlandı\" mesajı görünmedi.");
    Assert.assertEquals(
        ctx.hesapPage().talepDetayDurumuOkuma(), TALEP_ACIK, "Onaylanan talebin durumu farklı.");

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
    Page anonim = anonimSayfaAcma();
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

  /** Mevcut oturumdan bağımsız, oturum açmamış yeni bir tarayıcı sayfası açar. */
  private Page anonimSayfaAcma() {
    return page()
        .context()
        .browser()
        .newContext(new Browser.NewContextOptions().setIgnoreHTTPSErrors(true))
        .newPage();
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
  // API anahtarları
  // =====================================================================

  /** Oluşturulan anahtarın değerinin gösterildiğini ve listede göründüğünü doğrular. */
  @Test
  public void apiAnahtariOlusturma() {

    TestContext ctx = hesabimAcikHazirlik();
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
  public void apiAnahtariYalnizBirKezGosterilir() {

    TestContext ctx = hesabimAcikHazirlik();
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

    TestContext ctx = hesabimAcikHazirlik();
    String anahtarAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_anahtar");

    try {
      String anahtar = anahtarOlusturma(ctx, anahtarAdi);

      ApiYanit yanit =
          PublicPortalApi.portaldan()
              .anahtarIleAnahtarListesiGetir(anahtar, PublicPortalRol.TALEP.kullaniciAdi());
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

    TestContext ctx = hesabimAcikHazirlik();
    String anahtarAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_anahtar");
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();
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
