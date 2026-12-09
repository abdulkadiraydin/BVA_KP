package com.bvakp.automation.tests;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.pages.LoginPage;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.reporting.ReportManager;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Keycloak giriş ekranı testleri.
 *
 * <p>BaseTest'ten türer: kayıtlı oturum kullanılmaz, her test temiz bir giriş ekranıyla başlar.
 */
public class LoginTest extends BaseTest {

  private static final String HATALI_KULLANICI_ADI = "hatali.kullaniciadi";
  private static final String HATALI_SIFRE = "HataliSifre123!";
  private static final String GIRIS_HATA_MESAJI = "Invalid username or password.";

  /** Giriş ekranını açar ve temel alanların görüntülendiğini doğrular. */
  private LoginPage girisEkraniniAc() {

    LoginPage loginPage = new LoginPage(page());

    ReportManager.step("Login sayfası açılıyor.");
    loginPage.girisSayfasiAcma();

    Assert.assertTrue(
            loginPage.girisEkraniGoruntuleniyorMu(),
            "Login ekranı gerekli alanlarla birlikte görüntülenemedi.");

    return loginPage;
  }

  /** Login sayfasının kullanıcı adı, şifre ve giriş butonuyla açıldığını doğrular. */
  @Test
  public void girisSayfasiAcma() {

    girisEkraniniAc();

    ReportManager.info("LOGIN SAYFASI AÇILIŞ KONTROLÜ BAŞARILI");
  }

  /** Geçerli kullanıcı bilgileriyle başarılı giriş yapılabildiğini doğrular. */
  @Test
  public void basariliGirisYapma() {

    LoginPage loginPage = girisEkraniniAc();

    String kullanici = PortalRol.HAZIRLAYAN.kullaniciAdi();
    ReportManager.step("Geçerli kullanıcı bilgileri ile giriş yapılıyor | Rol: HAZIRLAYAN | " + kullanici);
    loginPage.girisYapma(kullanici, PortalRol.HAZIRLAYAN.parola());

    Assert.assertTrue(
            loginPage.basariliGirisYapildiMi(), "Geçerli kullanıcı bilgileri ile giriş yapılamadı.");

    ReportManager.info("BAŞARILI GİRİŞ KONTROLÜ TAMAMLANDI");
  }

  /**
   * Hatalı giriş senaryoları: senaryo adı, kullanıcı adı, şifre. İlk değer raporlarda hangi
   * senaryonun çalıştığını göstermek içindir.
   */
  @DataProvider(name = "hataliGirisBilgileri")
  public Object[][] hataliGirisBilgileri() {

    String gecerliKullaniciAdi = PortalRol.HAZIRLAYAN.kullaniciAdi();
    String gecerliSifre = PortalRol.HAZIRLAYAN.parola();

    return new Object[][] {
            {"Hatalı kullanıcı adı", HATALI_KULLANICI_ADI, gecerliSifre},
            {"Hatalı şifre", gecerliKullaniciAdi, HATALI_SIFRE},
            {"Hatalı kullanıcı adı ve şifre", HATALI_KULLANICI_ADI, HATALI_SIFRE}
    };
  }

  /** Hatalı bilgilerle giriş yapılamadığını ve doğru hata mesajının gösterildiğini doğrular. */
  @Test(dataProvider = "hataliGirisBilgileri")
  public void hataliGirisEngellenir(String senaryo, String kullaniciAdi, String sifre) {

    LoginPage loginPage = girisEkraniniAc();

    ReportManager.step("Senaryo: " + senaryo + " ile giriş deneniyor | Kullanıcı: " + kullaniciAdi);
    loginPage.girisYapma(kullaniciAdi, sifre);

    Assert.assertTrue(
            loginPage.girisHataMesajiGoruntulendiMi(), senaryo + ": hata mesajı görüntülenmedi.");

    Assert.assertEquals(
            loginPage.girisHataMesajiAlma(),
            GIRIS_HATA_MESAJI,
            senaryo + ": beklenen hata mesajı görüntülenmedi.");
    Assert.assertTrue(
            loginPage.girisEkraniGoruntuleniyorMu(),
            senaryo + ": başarısız girişten sonra login ekranında kalınmadı.");

    ReportManager.info("HATALI GİRİŞ KONTROLÜ BAŞARILI | " + senaryo);
  }

  /**
   * Açık Veri Yönetimi yetkisi olmayan kullanıcının giriş yapabildiğini ama Veri Seti Oluşturma'da
   * kaynaklara, Veri Seti Yönetimi'nde veri setlerine erişemediğini (SECURITY.ACCESS_DENIED)
   * doğrular.
   */
  @Test
  public void yetkisizModulErisimi() {

    LoginPage loginPage = girisEkraniniAc();

    String kullanici = PortalRol.YETKISIZ.kullaniciAdi();
    ReportManager.step(
            "Açık Veri Yönetimi yetkisi olmayan kullanıcıyla giriş yapılıyor | Rol: YETKISIZ | "
                    + kullanici);
    loginPage.girisYapma(kullanici, PortalRol.YETKISIZ.parola());
    Assert.assertTrue(
            loginPage.basariliGirisYapildiMi(), "Ön koşul: yetkisiz kullanıcıyla giriş yapılamadı.");

    ReportManager.step("Açık Veri Yönetimi açılıyor.");
    OpenDataPage openDataPage = new OpenDataPage(page());
    openDataPage.acikVeriPortalinaGitme();

    String uyari = openDataPage.yetkiHatasiOkuma();
    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            uyari.contains("Bu işlem için yetkiniz bulunmuyor"), "Yetki uyarısı görünmedi: " + uyari);
    soft.assertTrue(uyari.contains("SECURITY.ACCESS_DENIED"), "Hata kodu yok: " + uyari);

    ReportManager.step("Veri Seti Yönetimi sekmesi açılıyor.");
    OpenDataPublishPage publishPage = new OpenDataPublishPage(page());
    publishPage.veriSetiYonetimiSekmesineGecme();
    Assert.assertTrue(
            publishPage.veriSetiYonetimiAcikMi(), "Ön koşul: Veri Seti Yönetimi sekmesi açılmadı.");

    String yonetimUyarisi = openDataPage.yetkiHatasiOkuma();
    soft.assertTrue(
            yonetimUyarisi.contains("Bu işlem için yetkiniz bulunmuyor"),
            "Veri Seti Yönetimi'nde yetki uyarısı görünmedi: " + yonetimUyarisi);
    soft.assertTrue(
            yonetimUyarisi.contains("SECURITY.ACCESS_DENIED"),
            "Veri Seti Yönetimi'nde hata kodu yok: " + yonetimUyarisi);
    soft.assertAll();

    ReportManager.info("YETKİSİZ ERİŞİM KONTROLÜ BAŞARILI | İki sekmede SECURITY.ACCESS_DENIED");
  }
}