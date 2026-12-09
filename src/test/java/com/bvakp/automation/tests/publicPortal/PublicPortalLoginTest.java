package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.core.auth.PublicPortalRol;
import com.bvakp.automation.core.playwright.PlaywrightManager;
import com.bvakp.automation.pages.publicPortal.PublicPortalLoginPage;
import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Kamuya açık portalın (CKAN) giriş, çıkış ve girişsiz erişim testleri.
 *
 * <p>Testler talep rolünün ({@link PublicPortalRol#TALEP}) kullanıcısıyla çalışır. BaseTest'ten
 * türer: her test temiz bir tarayıcıyla, giriş yapılmamış olarak başlar. Gerçek kullanıcıyla hatalı
 * şifre tek senaryodur; art arda hatalı girişler kullanıcıyı kilitleyebilir. Hatalı kullanıcı adı
 * senaryosu var olmayan bir kullanıcıyla denenir, gerçek kullanıcıyı etkilemez.
 */
public class PublicPortalLoginTest extends BaseTest {

  private static final String HATALI_SIFRE = "HataliSifre123!";
  private static final String HATALI_KULLANICI = "otomasyon_olmayan_kullanici";
  private static final String GIRIS_HATA_MESAJI = "Giriş hatası. Kullanıcı adı ya da şifre hatalı.";

  /** Ana sayfayı açar ve giriş ekranına geçer. */
  private PublicPortalLoginPage girisEkraniniAcma() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());

    ReportManager.step("Açık portal açılıyor, giriş ekranına geçiliyor.");
    loginPage.anaSayfaAcma();
    loginPage.girisEkraniniAcma();
    Assert.assertTrue(loginPage.girisEkraniAcikMi(), "Ön koşul: giriş ekranı açılmadı.");

    return loginPage;
  }

  /**
   * Geçerli bilgilerle giriş yapılınca hesap menüsünde kullanıcının göründüğünü ve ana sayfaya
   * dönüldüğünü doğrular.
   */
  @Test
  public void basariliGirisYapma() {

    PublicPortalLoginPage loginPage = girisEkraniniAcma();
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

    ReportManager.step("Giriş yapılıyor: " + kullanici);
    loginPage.girisYapma(kullanici, PublicPortalRol.TALEP.parola());

    Assert.assertTrue(
        loginPage.girisYapildiMi(kullanici), "Giriş yapılamadı; hesap menüsü görünmedi.");
    Assert.assertTrue(
        loginPage.anaSayfadaMi(), "Girişten sonra ana sayfaya dönülmedi: " + loginPage.adresAlma());

    ReportManager.pass("Açık portala giriş yapıldı, ana sayfaya dönüldü: " + kullanici);
  }

  /** Kullanıcı adı yerine e-posta adresiyle de giriş yapılabildiğini doğrular. */
  @Test
  public void epostaIleGirisYapilir() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

    ReportManager.step("Kullanıcının e-posta adresi hesap menüsünden okunuyor.");
    String eposta = loginPage.rolunEpostasiniOkuma(PublicPortalRol.TALEP);
    Assert.assertTrue(eposta.contains("@"), "Ön koşul: e-posta okunamadı.");

    loginPage.anaSayfaAcma();
    loginPage.girisEkraniniAcma();
    Assert.assertTrue(loginPage.girisEkraniAcikMi(), "Ön koşul: giriş ekranı açılmadı.");

    ReportManager.step("E-posta adresiyle giriş yapılıyor: " + eposta);
    loginPage.girisYapma(eposta, PublicPortalRol.TALEP.parola());

    Assert.assertTrue(loginPage.girisYapildiMi(kullanici), "E-posta adresiyle giriş yapılamadı.");

    ReportManager.pass("E-posta adresiyle giriş yapıldı: " + eposta);
  }

  /** Hatalı şifreyle giriş yapılamadığını ve hata mesajının gösterildiğini doğrular. */
  @Test
  public void hataliSifreIleGirisEngellenir() {

    PublicPortalLoginPage loginPage = girisEkraniniAcma();

    ReportManager.step("Hatalı şifreyle giriş deneniyor.");
    loginPage.girisYapma(PublicPortalRol.TALEP.kullaniciAdi(), HATALI_SIFRE);

    Assert.assertEquals(
        loginPage.girisHataMesajiAlma(), GIRIS_HATA_MESAJI, "Giriş hata mesajı farklı.");
    Assert.assertTrue(loginPage.girisEkraniAcikMi(), "Hatalı şifreyle giriş ekranından çıkıldı.");

    ReportManager.pass("Hatalı şifreyle giriş engellendi.");
  }

  /** Kayıtlı olmayan kullanıcı adıyla giriş yapılamadığını ve hata mesajını doğrular. */
  @Test
  public void hataliKullaniciAdiEngellenir() {

    PublicPortalLoginPage loginPage = girisEkraniniAcma();

    ReportManager.step("Kayıtlı olmayan kullanıcı adıyla giriş deneniyor: " + HATALI_KULLANICI);
    loginPage.girisYapma(HATALI_KULLANICI, HATALI_SIFRE);

    Assert.assertEquals(
        loginPage.girisHataMesajiAlma(), GIRIS_HATA_MESAJI, "Giriş hata mesajı farklı.");
    Assert.assertTrue(
        loginPage.girisEkraniAcikMi(), "Hatalı kullanıcı adıyla giriş ekranından çıkıldı.");

    ReportManager.pass("Hatalı kullanıcı adıyla giriş engellendi.");
  }

  /**
   * Çıkış yapılınca hesap menüsünün kalktığını, "Çıkış Yaptınız" sayfasının açılıp ana sayfaya
   * kendiliğinden yönlendirdiğini; ardından Hesabım adresinin oturumsuz açıldığını ve giriş isteyen
   * işlemin giriş ekranına yönlendirdiğini doğrular.
   */
  @Test
  public void cikisYapma() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

    // Kayıtlı oturum kullanılmaz: çıkış sunucudaki oturumu kapatıp diğer testleri etkileyebilir.
    loginPage.gercekGirisYapma(PublicPortalRol.TALEP);
    Assert.assertTrue(loginPage.girisYapildiMi(kullanici), "Ön koşul: giriş yapılamadı.");
    String hesabimAdresi = loginPage.hesabimAdresiOkuma();

    ReportManager.step("Çıkış yapılıyor.");
    loginPage.cikisYapma();

    Assert.assertTrue(loginPage.cikisYapildiMi(), "Çıkış yapılamadı; hesap menüsü hâlâ görünüyor.");
    Assert.assertTrue(
        loginPage.cikisSayfasiGorunuyorMu(),
        "Çıkış Yaptınız sayfası görünmedi: " + loginPage.adresAlma());

    ReportManager.step("Ana sayfaya otomatik yönlendirme bekleniyor.");
    Assert.assertTrue(
        loginPage.anaSayfayaYonlendirildiMi(),
        "Çıkıştan sonra ana sayfaya yönlendirilmedi: " + loginPage.adresAlma());

    ReportManager.step("Çıkıştan sonra Hesabım adresi açılıyor: " + hesabimAdresi);
    loginPage.sayfaAcma(hesabimAdresi);

    Assert.assertTrue(
        loginPage.cikisYapildiMi(), "Çıkıştan sonra Hesabım sayfası oturum açık olarak geldi.");

    ReportManager.step("Çıkıştan sonra Veri Talebi Oluştur'a tıklanıyor.");
    loginPage.anaSayfaAcma();
    loginPage.anaSayfadanTalepOlusturma();

    Assert.assertTrue(
        loginPage.girisEkraniAcikMi(), "Çıkıştan sonra talep oluşturma giriş istemedi.");

    ReportManager.pass("Açık portaldan çıkış yapıldı.");
  }

  /**
   * Çıkıştan önce alınan oturum çerezlerinin çıkıştan sonra geçersiz olduğunu doğrular: çerezler
   * başka bir tarayıcıya konunca kullanıcı girişli görünmemelidir.
   */
  @Test
  public void cikistaOturumGecersizlesir() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

    // Kayıtlı oturum kullanılmaz: çıkış sunucudaki oturumu kapatıp diğer testleri etkileyebilir.
    loginPage.gercekGirisYapma(PublicPortalRol.TALEP);
    Assert.assertTrue(loginPage.girisYapildiMi(kullanici), "Ön koşul: giriş yapılamadı.");
    String hesabimAdresi = loginPage.kokAdresOkuma() + loginPage.hesabimAdresiOkuma();
    // Çıkıştan önceki çerezler saklanır; içerikleri loga yazılmaz.
    String eskiOturum = page().context().storageState();

    ReportManager.step("Çıkış yapılıyor.");
    loginPage.cikisYapma();
    Assert.assertTrue(loginPage.cikisYapildiMi(), "Ön koşul: çıkış yapılamadı.");

    ReportManager.step("Çıkıştan önceki oturum çerezleriyle yeni tarayıcıda Hesabım açılıyor.");
    Assert.assertFalse(
        eskiOturumGecerliMi(eskiOturum, hesabimAdresi, kullanici),
        "Çıkıştan önceki oturum çerezleri hâlâ geçerli; oturum sunucuda kapanmamış.");

    ReportManager.pass("Çıkıştan önceki oturum çerezleri geçersiz.");
  }
  /**
   * Yöneticinin oturumu açıkken Yönetim ekranına eriştiğini; çıkış yaptıktan sonra aynı adresin
   * oturumsuz açılamadığını (403 ya da giriş ekranı) doğrular.
   */
  @Test
  public void cikistanSonraYonetimKapanir() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    String yonetici = PublicPortalRol.ONAY.kullaniciAdi();

    // Kayıtlı oturum kullanılmaz: çıkış sunucudaki oturumu kapatıp diğer testleri etkileyebilir.
    loginPage.gercekGirisYapma(PublicPortalRol.ONAY);
    Assert.assertTrue(loginPage.girisYapildiMi(yonetici), "Ön koşul: yönetici girişi yapılamadı.");
    String yonetimAdresi = loginPage.kokAdresOkuma() + "/ckan-admin/";

    ReportManager.step("Oturum açıkken Yönetim ekranı açılıyor: " + yonetimAdresi);
    Response once = page().navigate(yonetimAdresi);
    ReportManager.info("Çıkıştan önce yanıt: " + once.status() + " | " + page().url());
    Assert.assertEquals(once.status(), 200, "Ön koşul: yönetici Yönetim ekranını açamadı.");

    ReportManager.step("Çıkış yapılıyor.");
    loginPage.anaSayfaAcma();
    loginPage.cikisYapma();
    Assert.assertTrue(loginPage.cikisYapildiMi(), "Ön koşul: çıkış yapılamadı.");

    ReportManager.step("Çıkıştan sonra Yönetim ekranı aynı adresle açılıyor.");
    Response sonra = page().navigate(yonetimAdresi);
    ReportManager.info("Çıkıştan sonra yanıt: " + sonra.status() + " | " + page().url());

    Assert.assertTrue(
            sonra.status() == 403 || page().url().contains("/user/login"),
            "Çıkıştan sonra Yönetim ekranı açıldı: " + sonra.status() + " | " + page().url());

    ReportManager.pass("Çıkıştan sonra Yönetim ekranına erişilemiyor: " + sonra.status());
  }
  /**
   * Verilen oturum çerezleriyle ayrı bir tarayıcı açar ve adreste kullanıcının girişli görünüp
   * görünmediğini döner. Tarayıcı her durumda kapatılır.
   */
  private boolean eskiOturumGecerliMi(String oturum, String adres, String kullanici) {

    BrowserContext context = PlaywrightManager.ayriBaglamAcma(oturum);
    try {
      Page eskiSayfa = context.newPage();
      eskiSayfa.navigate(adres);
      return new PublicPortalLoginPage(eskiSayfa).girisYapildiMi(kullanici);
    } finally {
      context.close();
    }
  }

  /** Giriş yapmadan "Veri Talebi Oluştur"a tıklanınca giriş ekranına yönlendirildiğini doğrular. */
  @Test
  public void girisYapmadanTalepGirisEkraninaYonlendirir() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());

    ReportManager.step("Giriş yapmadan Veri Talebi Oluştur'a tıklanıyor.");
    loginPage.anaSayfaAcma();
    loginPage.anaSayfadanTalepOlusturma();

    Assert.assertTrue(loginPage.girisEkraniAcikMi(), "Giriş ekranına yönlendirilmedi.");
    Assert.assertTrue(
        loginPage.adresAlma().contains("/user/login"),
        "Adres giriş sayfası değil: " + loginPage.adresAlma());

    ReportManager.pass("Girişsiz talep isteği giriş ekranına yönlendirildi.");
  }
}
