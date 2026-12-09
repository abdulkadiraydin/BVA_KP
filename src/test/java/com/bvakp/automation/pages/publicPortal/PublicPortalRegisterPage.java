package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.stream.Collectors;

/**
 * Kamuya açık portalın kayıt ekranı (/user/register).
 *
 * <p>Boş ya da biçimi hatalı alanları tarayıcı engeller: form gönderilmez, imleç ilk hatalı alana
 * gider ve tarayıcının kendi uyarı balonu çıkar; sayfada ayrıca mesaj yoktur. Şifrenin büyük harf,
 * küçük harf, rakam ve özel karakter kurallarını sunucu denetler: form, üstte genel bir uyarı ve
 * alanın altında hata metniyle geri döner.
 */
public class PublicPortalRegisterPage extends PublicPortalBasePage {

  /** Gönderimden sonra sunucunun hata ile dönmesi için üst sınır. */
  private static final double SUNUCU_SONUCU_TIMEOUT_MS = 15_000;

  /** Kayıt kabul edilince açılan e-posta doğrulama ekranının adresi ve başlığı. */
  private static final String DOGRULAMA_ADRESI = "/user/register/sent";

  private static final String DOGRULAMA_BASLIGI = "E-postanızı Kontrol Edin";

  /** Kayıt formundaki alanlar ve sayfadaki id'leri. */
  public enum KayitAlani {
    AD_SOYAD("field-fullname"),
    EPOSTA("field-email"),
    KULLANICI_ADI("field-name"),
    SIFRE("field-password1"),
    SIFRE_TEKRAR("field-password2"),
    KVKK_ONAYI("field-kvkk"),
    KOSUL_ONAYI("field-terms");

    private final String id;

    KayitAlani(String id) {
      this.id = id;
    }

    public String id() {
      return id;
    }

    /** KVKK ve kullanım koşulları onay kutularıdır; diğerleri metin alanıdır. */
    public boolean onayKutusuMu() {
      return this == KVKK_ONAYI || this == KOSUL_ONAYI;
    }
  }

  private final Locator baslik;
  private final Locator form;
  private final Locator sifreIpucu;
  private final Locator robotDogrulamasi;
  private final Locator hesapOlusturButonu;
  private final Locator ustHataMesaji;
  private final Locator sifreHatalari;

  public PublicPortalRegisterPage(Page page) {
    super(page);
    this.baslik =
            page.getByRole(
                    AriaRole.HEADING, new Page.GetByRoleOptions().setName("Kayıt Ol").setExact(true));
    this.form = page.locator("#user-register-form");
    this.sifreIpucu = page.locator("#field-password1-hint");
    this.robotDogrulamasi = form.getByText("Ben robot değilim");
    this.hesapOlusturButonu =
            form.getByRole(
                    AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName("Hesap Oluştur").setExact(true));
    this.ustHataMesaji = page.locator(".bvakp-auth-alert.is-error");
    // Sunucu hatası şifre ya da şifre tekrar alanının altına yazılır.
    this.sifreHatalari =
            form.locator(
                    ".bvakp-field:has(#field-password1) .bvakp-field-error, "
                            + ".bvakp-field:has(#field-password2) .bvakp-field-error");
  }

  // =====================================================================
  // İşlemler
  // =====================================================================

  /** Kayıt ekranını doğrudan açar. */
  public void kayitEkraniniAcma() {
    adresAcma("/user/register");
  }

  /** Metin alanına değeri yazar (boş metin alanı temizler). */
  public void alanDoldurma(KayitAlani alan, String deger) {
    alan(alan).fill(deger);
  }

  /**
   * Onay kutusunu işaretler ya da işaretini kaldırır. Kutu özel çizimin altında kaldığı için fare
   * tıklaması ara ara kutuya ulaşmıyor; tıklama sayfa içinden kutunun kendisine yapılır.
   */
  public void onayVerme(KayitAlani alan, boolean isaretli) {
    Locator kutu = alan(alan);
    kutu.evaluate("(e, istenen) => { if (e.checked !== istenen) e.click(); }", isaretli);
    if (kutu.isChecked() != isaretli) {
      throw new IllegalStateException("Onay kutusu istenen duruma getirilemedi: " + alan);
    }
  }

  /** "Ben robot değilim" doğrulamasını tamamlar. */
  public void robotDogrulamasiniYapma() {
    robotDogrulamasiniTamamlama(page.getByRole(AriaRole.MAIN));
  }

  /** "Hesap Oluştur" düğmesine tıklar. */
  public void hesapOlusturTiklama() {
    hesapOlusturButonu.click();
  }

  // =====================================================================
  // Durum kontrolleri
  // =====================================================================

  /** Kayıt ekranı (başlık ve form) açıksa true döner. */
  public boolean kayitEkraniAcikMi() {
    return gorunurMu(baslik) && form.isVisible() && page.url().contains("/user/register");
  }

  /** Alanın etiket metni; boşluklar teke indirilir. */
  public String alanEtiketiOkuma(KayitAlani alan) {
    Locator etiket = etiket(alan);
    return gorunurMu(etiket) ? etiket.textContent().replaceAll("\\s+", " ").trim() : "";
  }

  /** Alan zorunlu (required) işaretliyse true döner. */
  public boolean alanZorunluMu(KayitAlani alan) {
    return alan(alan).getAttribute("required") != null;
  }

  /** Şifre alanının altındaki kural açıklaması. */
  public String sifreIpucuOkuma() {
    return gorunurMu(sifreIpucu) ? sifreIpucu.textContent().trim() : "";
  }

  /** "Ben robot değilim" doğrulaması görünüyorsa true döner. */
  public boolean robotDogrulamasiVarMi() {
    return gorunurMu(robotDogrulamasi);
  }

  /** "Hesap Oluştur" düğmesi görünüyorsa true döner. */
  public boolean hesapOlusturGorunurMu() {
    return gorunurMu(hesapOlusturButonu);
  }

  /** İmlecin bulunduğu alanın id'si; yoksa boş metin. */
  public String odaktakiAlanId() {
    return (String) page.evaluate("() => document.activeElement ? document.activeElement.id : ''");
  }

  /** Alanın değeri tarayıcı kurallarına (zorunlu, biçim, uzunluk) uyuyorsa true döner. */
  public boolean alanGecerliMi(KayitAlani alan) {
    return (Boolean) alan(alan).evaluate("e => e.validity.valid");
  }

  /** Tarayıcının alan için gösterdiği uyarı metni; uyarı yoksa boş metin. */
  public String tarayiciUyarisiOkuma(KayitAlani alan) {
    return (String) alan(alan).evaluate("e => e.validationMessage");
  }

  /**
   * Gönderimden sonra sunucu hata ile dönerse şifre alanlarının altındaki hata metinleri ("|" ile
   * birleştirilmiş); sunucu hata ile dönmezse boş metin.
   */
  public String sunucuSifreHatasiOkuma() {
    if (!sunucuHatasiGeldiMi()) {
      return "";
    }
    return sifreHatalari.allTextContents().stream()
            .map(String::trim)
            .filter(metin -> !metin.isEmpty())
            .collect(Collectors.joining(" | "));
  }

  /**
   * Gönderimden sonra sunucu hata ile dönerse verilen alanın altındaki hata metni; alanda hata
   * yoksa ya da sunucu hata ile dönmezse boş metin.
   */
  public String sunucuAlanHatasiOkuma(KayitAlani alan) {
    if (!sunucuHatasiGeldiMi()) {
      return "";
    }
    Locator hata = form.locator(".bvakp-field:has(#" + alan.id() + ") .bvakp-field-error");
    return hata.count() > 0 ? hata.first().textContent().trim() : "";
  }

  /**
   * Kayıt kabul edilince açılan "E-postanızı Kontrol Edin" ekranı (/user/register/sent) geldiyse
   * true; form hatayla geri dönerse ya da süre dolarsa false.
   */
  public boolean dogrulamaEkraniAcikMi() {
    try {
      page.waitForURL(
              adres -> adres.contains(DOGRULAMA_ADRESI),
              new Page.WaitForURLOptions().setTimeout(SUNUCU_SONUCU_TIMEOUT_MS));
    } catch (TimeoutError e) {
      return false;
    }
    return gorunurMu(dogrulamaBasligi());
  }

  /** Doğrulama ekranındaki bilgilendirme metni (e-postanın gönderildiği adres dahil). */
  public String dogrulamaMetniOkuma() {
    return page.getByRole(AriaRole.MAIN).innerText().replaceAll("\\s+", " ").trim();
  }

  private Locator dogrulamaBasligi() {
    return page.getByRole(
            AriaRole.HEADING, new Page.GetByRoleOptions().setName(DOGRULAMA_BASLIGI).setExact(true));
  }

  /** Sayfanın üstündeki genel hata mesajı; yoksa boş metin. */
  public String ustHataMesajiOkuma() {
    return ustHataMesaji.isVisible() ? ustHataMesaji.textContent().trim() : "";
  }

  // =====================================================================
  // Yardımcılar
  // =====================================================================

  /** Sunucu formu üstteki genel uyarıyla geri döndürdüyse true; süre dolarsa false. */
  private boolean sunucuHatasiGeldiMi() {
    try {
      ustHataMesaji.waitFor(new Locator.WaitForOptions().setTimeout(SUNUCU_SONUCU_TIMEOUT_MS));
      return true;
    } catch (TimeoutError e) {
      return false;
    }
  }

  private Locator alan(KayitAlani alan) {
    return page.locator("#" + alan.id());
  }

  private Locator etiket(KayitAlani alan) {
    return page.locator("label[for='" + alan.id() + "']");
  }
}