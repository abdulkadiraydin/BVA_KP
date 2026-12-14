package com.bvakp.automation.pages.publicPortal;

import com.bvakp.automation.core.auth.PublicPortalAuthStateManager;
import com.bvakp.automation.core.auth.PublicPortalRol;
import com.bvakp.automation.core.config.ConfigManager;
import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.net.URI;
import java.util.regex.Pattern;

/**
 * Kamuya açık portalın giriş ekranı (/user/login) ve sağ üstteki hesap menüsü (Hesabım, Çıkış Yap).
 *
 * <p>Testler {@link #rolIleGirisYapma} ile rolün kullanıcısıyla girer; rol değiştirmek için aynı
 * metot yeniden çağrılır.
 */
public class PublicPortalLoginPage extends PublicPortalBasePage {

  /** Giriş gönderildikten sonra sonucun (hesap menüsü ya da uyarı) gelmesi için üst sınır. */
  private static final double GIRIS_SONUCU_TIMEOUT_MS = 5_000;

  /** "Çıkış Yaptınız" sayfası 5 sn geri sayıp ana sayfaya yönlendirir; payıyla üst sınır. */
  private static final double YONLENDIRME_TIMEOUT_MS = 15_000;

  private final Locator girisLinki;
  private final Locator kullaniciAdiAlani;
  private final Locator sifreAlani;
  private final Locator girisButonu;
  private final Locator hataMesaji;
  private final Locator hesapMenusu;
  private final Locator hesabimLinki;
  private final Locator cikisButonu;
  private final Locator talepOlusturLinki;
  private final Locator kayitLinki;
  private final Locator cikisSayfasiBasligi;

  public PublicPortalLoginPage(Page page) {
    super(page);
    this.girisLinki = link("Giriş Yap");
    this.kullaniciAdiAlani =
            page.getByLabel("E-posta veya kullanıcı adı", new Page.GetByLabelOptions().setExact(true));
    this.sifreAlani = page.getByLabel("Şifre", new Page.GetByLabelOptions().setExact(true));
    this.girisButonu = buton("Giriş Yap");
    this.hataMesaji = page.getByRole(AriaRole.ALERT);
    // Düğmenin adı "<görünen ad>, Hesap menüsü"; görünen ad kullanıcı adından farklı olabilir.
    this.hesapMenusu =
            page.getByRole(
                    AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Hesap menüsü")));
    // Menü kapalıyken gizlidir; yalnız adresi (/user/<kullanıcı adı>) okunur.
    this.hesabimLinki =
            page.getByRole(
                            AriaRole.LINK,
                            new Page.GetByRoleOptions()
                                    .setName("Hesabım")
                                    .setExact(true)
                                    .setIncludeHidden(true))
                    .first();
    this.cikisButonu = buton("Çıkış Yap");
    // Ana sayfanın altındaki "Aradığınız veriyi bulamadınız mı?" alanı.
    this.talepOlusturLinki = link("Veri Talebi Oluştur");
    // Giriş ekranındaki "Hesabınız yok mu? Kayıt olun" bağlantısı.
    this.kayitLinki = link("Kayıt olun");
    this.cikisSayfasiBasligi =
            page.getByRole(
                    AriaRole.HEADING, new Page.GetByRoleOptions().setName("Çıkış Yaptınız").setExact(true));
  }

  // =====================================================================
  // İşlemler
  // =====================================================================

  /** Portalın ana sayfasını açar. */
  public void anaSayfaAcma() {
    adresAcma("/");
  }

  /** Portalda verilen adresi açar (ör. /user/ckan_admin). */
  public void sayfaAcma(String yol) {
    adresAcma(yol);
  }

  /** Sağ üstteki "Giriş Yap" linkine tıklar. */
  public void girisEkraniniAcma() {
    girisLinki.click();
  }

  /**
   * Kullanıcı adı ve şifreyi girer, robot doğrulamasını bekler ve Giriş Yap'a tıklar.
   *
   * <p>Sunucu, aynı IP'den çok başarısız giriş gelince ALTCHA'yı giriş sayfasında göstermeden
   * zorunlu tutabiliyor; form "Robot olmadığınızı doğrulayın" ile döner ve kutu ancak o zaman
   * görünür. Bu durumda gerçek kullanıcı gibi form tekrar doldurulup doğrulanarak gönderilir.
   */
  public void girisYapma(String kullaniciAdi, String sifre) {
    formuDoldurupGonderme(kullaniciAdi, sifre);

    if (robotUyarisiGeldiMi()) {
      ReportManager.warn(
              "Sunucu robot doğrulaması istedi; ALTCHA tamamlanıp form tekrar gönderiliyor.");
      formuDoldurupGonderme(kullaniciAdi, sifre);
    }
  }

  /**
   * Rolün kullanıcısıyla giriş yapmış duruma getirir. Önce kayıtlı oturum denenir; yoksa ya da
   * geçersizse gerçek giriş yapılır ve oturum kaydedilir. Böylece koşu başına rol için bir kez
   * giriş yapılır (portal kısa sürede çok girişte istek sınırına takılır).
   */
  public void rolIleGirisYapma(PublicPortalRol rol) {
    String kullanici = rol.kullaniciAdi();

    synchronized (PublicPortalAuthStateManager.kilit(rol)) {
      if (kayitliOturumKullanilsinMi()
              && PublicPortalAuthStateManager.oturumuYukleme(page.context(), rol)) {
        anaSayfaAcma();
        if (girisYapildiMi(kullanici)) {
          ReportManager.info("Kayıtlı oturumla açıldı | Rol: " + rol + " | " + kullanici);
          return;
        }
        ReportManager.info("Kayıtlı oturum geçersiz, yeniden giriş yapılıyor | Rol: " + rol);
      }

      // Başka bir rolle açık oturum varsa sağ üstte "Giriş Yap" linki olmaz ve giriş ekranına
      // geçilemez; gerçek girişten önce portal çerezleri temizlenip oturum kapatılır.
      PublicPortalAuthStateManager.portalCerezleriniSilme(page.context());
      gercekGirisYapma(rol);
      if (girisYapildiMi(kullanici)) {
        PublicPortalAuthStateManager.oturumuKaydetme(page.context(), rol);
        ReportManager.info("Giriş yapıldı, oturum kaydedildi | Rol: " + rol + " | " + kullanici);
      }
    }
  }

  /** Kayıtlı oturum kullanmadan giriş ekranından giriş yapar. */
  public void gercekGirisYapma(PublicPortalRol rol) {
    anaSayfaAcma();
    girisEkraniniAcma();
    girisEkraniAcikMi();
    girisYapma(rol.kullaniciAdi(), rol.parola());
  }

  /** Hesap menüsünü açıp Çıkış Yap'a tıklar. */
  public void cikisYapma() {
    sayfaHazirOlanaKadarBekleme();
    hesapMenusu.click();
    cikisButonu.click();
  }
  /** Hesap menüsünü açıp "Hesabım"a tıklar. */
  public void hesapMenusundenHesabimAcma() {
    sayfaHazirOlanaKadarBekleme();
    hesapMenusu.click();
    page.locator(".bvakp-account-menu a.dropdown-item")
            .filter(new Locator.FilterOptions().setHasText("Hesabım"))
            .click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Ana sayfadaki "Veri Talebi Oluştur" linkine tıklar (giriş yapılmamışken). */
  public void anaSayfadanTalepOlusturma() {
    talepOlusturLinki.click();
  }

  /** Giriş ekranındaki "Kayıt olun" bağlantısına tıklar. */
  public void kayitBaglantisiTiklama() {
    kayitLinki.click();
  }

  // =====================================================================
  // Durum kontrolleri
  // =====================================================================

  /** Giriş ekranı (kullanıcı adı ve şifre alanları) açıksa true döner. */
  public boolean girisEkraniAcikMi() {
    return gorunurMu(kullaniciAdiAlani) && sifreAlani.isVisible();
  }

  /**
   * Hesap menüsü görünüyor ve "Hesabım" linki verilen kullanıcının sayfasına gidiyorsa giriş
   * yapılmıştır. Ekranda görünen ad kullanıcı adından farklı olabileceği için adrese bakılır.
   */
  public boolean girisYapildiMi(String kullaniciAdi) {
    return gorunurMu(hesapMenusu)
            && ("/user/" + kullaniciAdi).equals(hesabimLinki.getAttribute("href"));
  }

  /** Sağ üstte hesap menüsü görünüyorsa (oturum açıksa) true döner. */
  public boolean hesapMenusuGorunurMu() {
    return gorunurMu(hesapMenusu);
  }

  /** Hesap menüsü kalkıp "Giriş Yap" linki göründüyse true döner. */
  public boolean cikisYapildiMi() {
    return gorunurMu(girisLinki) && !hesapMenusu.isVisible();
  }

  /** Giriş hatası mesajının metni; mesaj yoksa boş metin. */
  public String girisHataMesajiAlma() {
    return gorunurMu(hataMesaji) ? hataMesaji.innerText().trim() : "";
  }

  /** Hesap menüsünde "Yönetim" (/ckan-admin/) bağlantısı varsa true döner (menü kapalıyken de). */
  public boolean yonetimLinkiVarMi() {
    sayfaHazirOlanaKadarBekleme();
    return page.locator(".bvakp-account-menu a[href='/ckan-admin/']").count() > 0;
  }

  /** Hesap menüsünde görünen e-posta adresi (giriş yapılmışken; menü kapalıyken de okunur). */
  public String hesapEpostasiOkuma() {
    return page.locator(".bvakp-account-mail").first().textContent().trim();
  }

  /**
   * Rolün kullanıcısıyla girip hesap menüsündeki e-postayı okur, sonra portal çerezlerini silerek
   * oturumu kapatır. E-posta koda yazılmadan testlerde kullanılabilir.
   */
  public String rolunEpostasiniOkuma(PublicPortalRol rol) {
    rolIleGirisYapma(rol);
    if (!girisYapildiMi(rol.kullaniciAdi())) {
      throw new IllegalStateException("E-posta okunamadı; giriş yapılamadı: " + rol);
    }
    String eposta = hesapEpostasiOkuma();
    PublicPortalAuthStateManager.portalCerezleriniSilme(page.context());
    return eposta;
  }

  /** Hesap menüsündeki "Hesabım" linkinin adresi (giriş yapılmışken). */
  public String hesabimAdresiOkuma() {
    return hesabimLinki.getAttribute("href");
  }

  /** Portal ana sayfasındaysa (yol "/" ya da dil önekli "/tr/", "/en/") true döner. */
  public boolean anaSayfadaMi() {
    sayfaHazirOlanaKadarBekleme();
    return anaSayfaAdresiMi(page.url());
  }

  /** Çıkıştan sonra açılan "Çıkış Yaptınız" sayfası görünüyorsa true döner. */
  public boolean cikisSayfasiGorunuyorMu() {
    return gorunurMu(cikisSayfasiBasligi);
  }

  /**
   * "Çıkış Yaptınız" sayfasının geri sayımla ana sayfaya kendiliğinden yönlendirmesini bekler; süre
   * içinde ana sayfaya gelinirse true döner.
   */
  public boolean anaSayfayaYonlendirildiMi() {
    try {
      page.waitForURL(
              PublicPortalLoginPage::anaSayfaAdresiMi,
              new Page.WaitForURLOptions().setTimeout(YONLENDIRME_TIMEOUT_MS));
      return true;
    } catch (TimeoutError e) {
      return false;
    }
  }

  /** Portalın kök adresi (ör. https://10.161.71.30:30183). */
  public String kokAdresOkuma() {
    URI adres = URI.create(page.url());
    return adres.getScheme() + "://" + adres.getAuthority();
  }

  /** Şu anki adres. */
  public String adresAlma() {
    return page.url();
  }

  // =====================================================================
  // Yardımcılar
  // =====================================================================

  /** Formu doldurur, robot doğrulaması varsa tamamlar ve Giriş Yap'a tıklar. */
  private void formuDoldurupGonderme(String kullaniciAdi, String sifre) {
    kullaniciAdiAlani.fill(kullaniciAdi);
    sifreAlani.fill(sifre);
    robotDogrulamasiniTamamlama(page.getByRole(AriaRole.MAIN));
    girisButonu.click();
  }

  /**
   * Gönderimden sonra hesap menüsü ya da uyarı gelene kadar bekler; uyarı robot doğrulamasıysa
   * true. Giriş başarılıysa hesap menüsü geldiği anda döner, boşuna beklenmez.
   */
  private boolean robotUyarisiGeldiMi() {
    try {
      hesapMenusu
              .or(hataMesaji)
              .first()
              .waitFor(new Locator.WaitForOptions().setTimeout(GIRIS_SONUCU_TIMEOUT_MS));
    } catch (TimeoutError e) {
      return false;
    }
    return hataMesaji.isVisible() && hataMesaji.innerText().contains("Robot");
  }

  /** public.portal.auth.state.reuse=false ise kayıtlı oturum kullanılmaz; her test giriş yapar. */
  private static boolean kayitliOturumKullanilsinMi() {
    return Boolean.parseBoolean(
            ConfigManager.getOrDefault("public.portal.auth.state.reuse", "true"));
  }

  /** Adresin yolu "/" ya da dil önekli "/tr/", "/en/" ise true döner. */
  private static boolean anaSayfaAdresiMi(String adres) {
    String yol = URI.create(adres).getPath();
    return yol == null || yol.isEmpty() || yol.equals("/") || yol.matches("/(tr|en)/?");
  }

  /** Görünen adı birebir eşleşen link. */
  private Locator link(String ad) {
    return page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(ad).setExact(true));
  }

  /** Görünen adı birebir eşleşen düğme. */
  private Locator buton(String ad) {
    return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(ad).setExact(true));
  }
}