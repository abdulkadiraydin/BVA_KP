package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Kamuya açık portalda Hesabım > Profil Ayarları (/user/edit/&lt;kullanıcı adı&gt;).
 *
 * <p>Formda profil bilgileri (kullanıcı adı, ad soyad, e-posta, hakkında, fotoğraf adresi) ve
 * şifre değiştirme alanları (mevcut, yeni, yeni tekrar) aynı "Değişiklikleri kaydet" düğmesiyle
 * gönderilir.
 */
public class PublicPortalProfilePage extends PublicPortalBasePage {

    /** Kaydetmeden sonra sunucunun hata ile dönmesi için üst sınır. */
    private static final double KAYIT_SONUCU_TIMEOUT_MS = 15_000;

    private final Locator profilAyarlariSekmesi;
    private final Locator form;
    private final Locator panelBasliklari;
    private final Locator kullaniciAdiAlani;
    private final Locator epostaAlani;
    private final Locator mevcutSifreAlani;
    private final Locator yeniSifreAlani;
    private final Locator yeniSifreTekrarAlani;
    private final Locator kaydetButonu;
    private final Locator sifreHatalari;
    private final Locator uyarilar;

    public PublicPortalProfilePage(Page page) {
        super(page);
        this.profilAyarlariSekmesi =
                page.getByRole(
                                AriaRole.NAVIGATION,
                                new Page.GetByRoleOptions().setName("Hesap bölümleri").setExact(true))
                        .getByRole(
                                AriaRole.LINK,
                                new Locator.GetByRoleOptions().setName("Profil Ayarları").setExact(true));
        this.form = page.locator("#user-edit-form");
        this.panelBasliklari = form.locator("section h2");
        this.kullaniciAdiAlani = page.locator("#field-username");
        this.epostaAlani = page.locator("#field-email");
        this.mevcutSifreAlani = page.locator("#field-password-old");
        this.yeniSifreAlani = page.locator("#field-password");
        this.yeniSifreTekrarAlani = page.locator("#field-password-confirm");
        this.kaydetButonu =
                form.getByRole(
                        AriaRole.BUTTON,
                        new Locator.GetByRoleOptions().setName("Değişiklikleri kaydet").setExact(true));
        this.sifreHatalari =
                form.locator("section[aria-labelledby='bvakp-profile-password'] .bvakp-field-error");
        this.uyarilar = page.getByRole(AriaRole.MAIN).getByRole(AriaRole.ALERT);
    }

    // =====================================================================
    // İşlemler
    // =====================================================================

    /** Kullanıcının Hesabım sayfasını açar. */
    public void hesabimAcma(String kullaniciAdi) {
        adresAcma("/user/" + kullaniciAdi);
    }

    /** Hesap sekmelerinden "Profil Ayarları"na tıklar. */
    public void profilAyarlariSekmesiAcma() {
        profilAyarlariSekmesi.click();
    }

    /**
     * Şifre alanlarını doldurup "Değişiklikleri kaydet"e tıklar. Değerler loga yazılmaz; profil
     * bilgileri olduğu gibi gönderilir.
     */
    public void sifreDegistirmeDenemesi(String mevcutSifre, String yeniSifre) {
        mevcutSifreAlani.fill(mevcutSifre);
        yeniSifreAlani.fill(yeniSifre);
        yeniSifreTekrarAlani.fill(yeniSifre);
        kaydetButonu.click();
    }

    // =====================================================================
    // Durum kontrolleri
    // =====================================================================

    /** Profil Ayarları formu açıksa true döner. */
    public boolean profilAyarlariAcikMi() {
        return gorunurMu(form) && page.url().contains("/user/edit/");
    }

    /** Formdaki bölüm başlıkları (ör. "Profil bilgileri", "Şifre"). */
    public List<String> panelBasliklariniOkuma() {
        return panelBasliklari.allTextContents().stream().map(String::trim).toList();
    }

    /** Kullanıcı adı alanındaki değer. */
    public String kullaniciAdiOkuma() {
        return kullaniciAdiAlani.inputValue();
    }

    /** E-posta alanındaki değer. */
    public String epostaOkuma() {
        return epostaAlani.inputValue();
    }

    /** Mevcut, yeni ve yeni tekrar şifre alanlarının üçü de boşsa true döner. */
    public boolean sifreAlanlariBosMu() {
        return mevcutSifreAlani.inputValue().isEmpty()
                && yeniSifreAlani.inputValue().isEmpty()
                && yeniSifreTekrarAlani.inputValue().isEmpty();
    }

    /**
     * Kaydetmeden sonra şifre bölümündeki alan hataları ve sayfadaki uyarılar ("|" ile
     * birleştirilmiş). Süre içinde hata gelmezse boş metin.
     */
    public String sifreHatasiOkuma() {
        try {
            sifreHatalari
                    .or(uyarilar)
                    .first()
                    .waitFor(new Locator.WaitForOptions().setTimeout(KAYIT_SONUCU_TIMEOUT_MS));
        } catch (TimeoutError e) {
            return "";
        }
        return Stream.concat(
                        sifreHatalari.allTextContents().stream(), uyarilar.allTextContents().stream())
                .map(metin -> metin.replaceAll("\\s+", " ").trim())
                .filter(metin -> !metin.isEmpty())
                .distinct()
                .collect(Collectors.joining(" | "));
    }
}