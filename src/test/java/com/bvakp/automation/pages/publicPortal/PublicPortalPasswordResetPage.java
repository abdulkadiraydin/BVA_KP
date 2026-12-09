package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;

/**
 * Kamuya açık portalın Şifremi Unuttum ekranı (/user/reset) ve e-postadaki bağlantıyla açılan yeni
 * şifre ekranı (/user/reset/&lt;id&gt;?key=...).
 *
 * <p>Sıfırlama isteği gönderilince, hesap olsun olmasın, ana sayfada aynı bilgilendirme çıkar.
 * Yeni şifre kaydedilince ana sayfada "Şifreniz yenilendi." çıkar ve oturum açılmaz.
 */
public class PublicPortalPasswordResetPage extends PublicPortalBasePage {

    private static final double SONUC_TIMEOUT_MS = 15_000;

    private final Locator baslik;
    private final Locator hesapAlani;
    private final Locator gonderButonu;
    private final Locator girisEkraninaDonLinki;
    private final Locator yeniSifreAlani;
    private final Locator yeniSifreTekrarAlani;
    private final Locator guncelleButonu;
    private final Locator basariMesaji;

    public PublicPortalPasswordResetPage(Page page) {
        super(page);
        this.baslik =
                page.getByRole(
                        AriaRole.HEADING,
                        new Page.GetByRoleOptions().setName("Şifremi Unuttum").setExact(true));
        this.hesapAlani = page.locator("#field-username");
        this.gonderButonu =
                page.getByRole(
                        AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName("Sıfırlama Bağlantısı Gönder").setExact(true));
        this.girisEkraninaDonLinki =
                page.getByRole(
                        AriaRole.LINK, new Page.GetByRoleOptions().setName("Giriş ekranına dönün"));
        this.yeniSifreAlani = page.locator("#field-password");
        this.yeniSifreTekrarAlani = page.locator("#field-confirm-password");
        this.guncelleButonu =
                page.getByRole(
                        AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Şifreyi güncelle").setExact(true));
        this.basariMesaji = page.locator(".flash-messages .alert-success").first();
    }

    // =====================================================================
    // İşlemler
    // =====================================================================

    /** Giriş ekranındaki "Şifremi unuttum" bağlantısına tıklar. */
    public void girisEkranindanAcma() {
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Şifremi unuttum"))
                .first()
                .click();
        sayfaHazirOlanaKadarBekleme();
    }

    /** Şifremi Unuttum ekranını doğrudan açar. */
    public void ekraniAcma() {
        adresAcma("/user/reset");
    }

    /**
     * E-posta ya da kullanıcı adını yazar, robot doğrulamasını yapar ve "Sıfırlama Bağlantısı
     * Gönder"e tıklar. Boş metin alanı boş bırakır.
     */
    public void sifirlamaIstegiGonderme(String hesap) {
        hesapAlani.fill(hesap);
        robotDogrulamasiniTamamlama(page.getByRole(AriaRole.MAIN));
        gonderButonu.click();
    }

    /** "Giriş ekranına dönün" bağlantısına tıklar. */
    public void girisEkraninaDonme() {
        girisEkraninaDonLinki.click();
        sayfaHazirOlanaKadarBekleme();
    }

    /** E-postadaki bağlantıyı açar (bağlantı loga yazılmaz). */
    public void baglantiAcma(String baglanti) {
        page.navigate(baglanti);
        sayfaHazirOlanaKadarBekleme();
    }

    /** Yeni şifre ekranında şifreyi iki alana yazıp "Şifreyi güncelle"ye tıklar. */
    public void yeniSifreBelirleme(String sifre) {
        yeniSifreAlani.fill(sifre);
        yeniSifreTekrarAlani.fill(sifre);
        guncelleButonu.click();
    }

    // =====================================================================
    // Durum kontrolleri
    // =====================================================================

    /** Şifremi Unuttum ekranı (başlık, alan, buton ve geri dönüş bağlantısı) açıksa true döner. */
    public boolean ekranAcikMi() {
        return gorunurMu(baslik)
                && hesapAlani.isVisible()
                && gonderButonu.isVisible()
                && girisEkraninaDonLinki.isVisible()
                && page.url().contains("/user/reset");
    }

    /** E-posta / kullanıcı adı alanının etiketi. */
    public String hesapAlaniEtiketiOkuma() {
        return page.locator("label[for='field-username']").textContent().trim();
    }

    /** Yeni şifre ekranı (iki şifre alanı ve "Şifreyi güncelle") açıksa true döner. */
    public boolean yeniSifreEkraniAcikMi() {
        return gorunurMu(yeniSifreAlani) && yeniSifreTekrarAlani.isVisible() && guncelleButonu.isVisible();
    }

    /** İstekten sonra çıkan yeşil bilgilendirme mesajı; süre içinde gelmezse boş metin. */
    public String basariMesajiOkuma() {
        try {
            basariMesaji.waitFor(new Locator.WaitForOptions().setTimeout(SONUC_TIMEOUT_MS));
        } catch (TimeoutError e) {
            return "";
        }
        return basariMesaji.innerText().replaceAll("\\s+", " ").trim();
    }

    /** Yeşil bilgilendirme mesajı kısa süre içinde görünüyorsa true döner (beklemeden kontrol). */
    public boolean basariMesajiVarMi() {
        return gorunurMu(basariMesaji, 3_000);
    }

    /** Sayfadaki uyarı ve hata metinleri ("|" ile birleştirilmiş); yoksa boş metin. */
    public String hataMesajlariOkuma() {
        return String.join(
                        " | ",
                        page.locator(".flash-messages .alert-danger, .flash-messages .alert-error, "
                                        + ".bvakp-auth-alert, .error-explanation, .bvakp-field-error")
                                .allInnerTexts())
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** Gönderimden sonra formun üstünde çıkan hata mesajı; süre içinde gelmezse boş metin. */
    public String ustHataMesajiOkuma() {
        Locator hata = page.locator(".bvakp-auth-alert.is-error").first();
        try {
            hata.waitFor(new Locator.WaitForOptions().setTimeout(SONUC_TIMEOUT_MS));
        } catch (TimeoutError e) {
            return "";
        }
        return hata.innerText().replaceAll("\\s+", " ").trim();
    }
}