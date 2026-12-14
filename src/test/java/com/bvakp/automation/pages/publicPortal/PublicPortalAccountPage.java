package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Kamuya açık portalda hesap şablonundaki sayfalar: Hesabım sekmeleri (Genel Bakış, Taleplerim,
 * Takip Ettiklerim, API Anahtarları, Profil Ayarları), veri talebi formu ve talep detayı (yönetici
 * işlemleri).
 *
 * <p>Hepsi aynı şablonu kullandığı için tek sayfa nesnesindedir. Talep detayındaki Onayla / Reddet
 * / Karşılandı işlemlerini yalnız sistem yöneticisi (onay rolü) görür.
 */
public class PublicPortalAccountPage extends PublicPortalBasePage {

  /** Profil Ayarları kaydedildikten sonra sunucunun hata ile dönmesi için üst sınır. */
  private static final double KAYIT_SONUCU_TIMEOUT_MS = 15_000;

  private final Locator sekmeler;

  // Veri talebi formu (modal)
  private final Locator talepOlusturButonu;
  private final Locator talepFormu;
  private final Locator talepBaslikAlani;
  private final Locator talepAmacAlani;
  private final Locator talepHerkeseAcikKutusu;
  private final Locator talepGonderButonu;
  private final Locator talepVazgecButonu;

  // API anahtarları
  private final Locator anahtarAdiAlani;
  private final Locator anahtarOlusturButonu;
  private final Locator olusanAnahtarDegeri;
  private final Locator anahtarSatirlari;
  private final Locator onayPenceresiOnayButonu;

  // Talep detayı (yönetici işlemleri)
  private final Locator talepDetayDurumu;
  private final Locator yoneticiIslemleri;
  private final Locator retGerekcesiAlani;

  public PublicPortalAccountPage(Page page) {
    super(page);
    this.sekmeler =
            page.getByRole(
                    AriaRole.NAVIGATION,
                    new Page.GetByRoleOptions().setName("Hesap bölümleri").setExact(true));

    // Ana sayfa ve Veri Talepleri'nde "Veri Talebi Oluştur", Hesabım'da "Veri talebi oluşturun"
    // kartı; ikisi de aynı formu açar. Playwright regex'te yalnız CASE_INSENSITIVE, DOTALL ve
    // MULTILINE bayraklarını kabul eder.
    this.talepOlusturButonu =
            page.getByRole(
                            AriaRole.LINK,
                            new Page.GetByRoleOptions()
                                    .setName(Pattern.compile("^Veri talebi oluştur", Pattern.CASE_INSENSITIVE)))
                    .first();
    this.talepFormu =
            page.getByRole(
                    AriaRole.DIALOG,
                    new Page.GetByRoleOptions().setName("Veri Talebi Oluştur").setExact(true));
    this.talepBaslikAlani = talepFormu.getByLabel("Hangi veriye ihtiyacınız var?");
    this.talepAmacAlani = talepFormu.getByLabel("Ne için kullanacaksınız?");
    this.talepHerkeseAcikKutusu = talepFormu.getByLabel("Talebim herkese açık listelensin");
    this.talepGonderButonu = buton(talepFormu, "Talebi Gönder");
    this.talepVazgecButonu = buton(talepFormu, "Vazgeç");

    this.anahtarAdiAlani =
            page.getByLabel("Anahtar adı", new Page.GetByLabelOptions().setExact(true));
    this.anahtarOlusturButonu =
            page.getByRole(
                    AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Anahtar oluştur").setExact(true));
    // "API anahtarı oluşturuldu: <code>…</code>" bildirimi; değer yalnız bir kez gösterilir.
    this.olusanAnahtarDegeri = page.getByText("API anahtarı oluşturuldu").locator("code");
    this.anahtarSatirlari = bolum("Anahtarlarınız").getByRole(AriaRole.LISTITEM);
    // Onay penceresindeki onay düğmesi (adı işleme göre değişir: Onayla, Reddet, Karşılandı...).
    // Sayfada birden fazla onay penceresi olabileceği için yalnız görünen alınır.
    this.onayPenceresiOnayButonu = page.locator("[data-bvakp-confirm-ok]:visible");

    // Talep detayının başlığındaki durum etiketi (ör. "Onay bekliyor", "Kapanmış · Reddedildi").
    this.talepDetayDurumu = page.getByRole(AriaRole.MAIN).locator("header .bvakp-history-kind");
    // Onayla / Reddet / Karşılandı düğmeleri bu bölgededir. Onay penceresinde de "Onayla" düğmesi
    // olduğu için düğmeler bölgeyle daraltılır.
    this.yoneticiIslemleri =
            page.getByRole(
                    AriaRole.REGION,
                    new Page.GetByRoleOptions().setName("Yönetici işlemleri").setExact(true));
    this.retGerekcesiAlani = page.locator("#bvakp-confirm-note-field:visible");
  }

  // =====================================================================
  // Hesabım ve sekmeler
  // =====================================================================

  /** Kullanıcının Hesabım sayfasını açar. */
  public void hesabimAcma(String kullaniciAdi) {
    adresAcma("/user/" + kullaniciAdi);
  }

  /**
   * Hesabım sayfası verilen kullanıcıyla açıksa true döner. Başlıkta görünen ad kullanıcı adından
   * farklı olabileceği için adrese ve hesap sekmelerine bakılır.
   */
  public boolean hesabimAcikMi(String kullaniciAdi) {
    return gorunurMu(sekmeler) && page.url().endsWith("/user/" + kullaniciAdi);
  }

  /**
   * Hesabım'da sekmeye geçer: "Genel Bakış", "Taleplerim", "Takip Ettiklerim", "API Anahtarları",
   * "Profil Ayarları".
   */
  public void sekmeAcma(String sekmeAdi) {
    sekmeler
            .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(sekmeAdi).setExact(true))
            .click();
  }

  // =====================================================================
  // Veri talebi formu
  // =====================================================================

  /** "Veri Talebi Oluştur" ile talep formunu açar. */
  public void talepFormunuAcma() {
    sayfaHazirOlanaKadarBekleme();
    talepOlusturButonu.click();
  }

  /** Talep formu açıksa true döner. */
  public boolean talepFormuAcikMi() {
    return gorunurMu(talepFormu);
  }

  /** Talep formu kapandıysa true döner. */
  public boolean talepFormuKapandiMi() {
    return gorunmuyorMu(talepFormu);
  }

  /**
   * Talep formunu doldurur.
   *
   * @param amac boşsa (null) girilmez
   * @param herkeseAcik "Talebim herkese açık listelensin" işaretli olsun mu
   */
  public void talepBilgileriniGirme(String baslik, String amac, boolean herkeseAcik) {
    talepBaslikAlani.fill(baslik);
    if (amac != null) {
      talepAmacAlani.fill(amac);
    }
    talepHerkeseAcikKutusu.setChecked(herkeseAcik);
  }

  /** Robot doğrulamasını tamamlayıp "Talebi Gönder"e tıklar. */
  public void talebiGonderme() {
    robotDogrulamasiniTamamlama(talepFormu);
    talepGonderButonu.click();
  }

  /** "Vazgeç"e tıklar. */
  public void talepVazgecme() {
    talepVazgecButonu.click();
  }

  /** "Talebiniz alındı…" bildirimi görünüyorsa true döner. */
  public boolean talepAlindiMesajiGorunurMu() {
    return gorunurMu(page.getByText("Talebiniz alındı."));
  }

  /** Başlık alanı boş olduğu için tarayıcı formu göndermiyorsa (zorunlu alan) true döner. */
  public boolean talepBasligiEksikMi() {
    return (Boolean) talepBaslikAlani.evaluate("alan => alan.validity.valueMissing");
  }

  /**
   * Başlığında {@code isaret} geçen talebin listedeki başlığının HTML'i. Başlık link olarak
   * gösterildiği için {@code <a>} içerir; HTML'in işlenip işlenmediği bu metinden anlaşılır.
   */
  public String talepBasligiHtmlOkuma(String isaret) {
    Locator satir =
            page.getByRole(AriaRole.LISTITEM)
                    .filter(new Locator.FilterOptions().setHasText(isaret))
                    .first();
    return satir
            .getByRole(AriaRole.HEADING, new Locator.GetByRoleOptions().setLevel(2))
            .innerHTML();
  }

  /** Açık talep formundaki alan etiketleri, ekrandaki sırayla (robot doğrulaması hariç). */
  @SuppressWarnings("unchecked")
  public List<String> talepFormuAlanlariOkuma() {
    return (List<String>)
            talepFormu
                    .locator("label.bvakp-label, label.bvakp-check")
                    .evaluateAll("els => els.map(e => e.textContent.replace(/\\s+/g, ' ').trim())");
  }

  /** Talep formundaki e-posta alanının değeri. */
  public String talepEpostasiOkuma() {
    return talepFormu.locator("#field-request-email").inputValue().trim();
  }

  /** Talep formundaki e-posta alanı değiştirilebiliyorsa true döner. */
  public boolean talepEpostasiDuzenlenebilirMi() {
    return talepFormu.locator("#field-request-email").isEditable();
  }

  /** Üstteki hesap menüsünde görünen, oturum sahibinin e-posta adresi. */
  public String oturumEpostasiOkuma() {
    return page.locator(".bvakp-account-mail").first().textContent().trim();
  }
  /** Taleplerim'deki bir tarih: gerçek zamanı ve ekranda görünen metni. */
  public record TalepZamani(Instant zaman, String gorunen) {}

  /** Taleplerim'de talebin tarihlerini okur: [Talep Tarihi, Son Güncelleme Tarihi]. */
  public List<TalepZamani> talepTarihleriOkuma(String baslik) {
    Locator satir =
            page.locator(".bvakp-my-requests-list > li")
                    .filter(
                            new Locator.FilterOptions()
                                    .setHas(
                                            page.getByRole(
                                                    AriaRole.LINK,
                                                    new Page.GetByRoleOptions().setName(baslik).setExact(true))));
    return satir.locator(".bvakp-my-request-meta time").all().stream()
            .map(
                    t ->
                            new TalepZamani(
                                    OffsetDateTime.parse(t.getAttribute("datetime")).toInstant(),
                                    t.innerText().trim()))
            .toList();
  }

  // =====================================================================
  // API anahtarları
  // =====================================================================

  /** Verilen adla yeni API anahtarı oluşturur. */
  public void anahtarOlusturma(String anahtarAdi) {
    anahtarAdiAlani.fill(anahtarAdi);
    anahtarOlusturButonu.click();
  }

  /**
   * Oluşturulan anahtarın değeri; bildirim yoksa boş metin. Değer gizlidir, loga yazılmamalıdır.
   */
  public String anahtarDegeriOkuma() {
    return gorunurMu(olusanAnahtarDegeri) ? olusanAnahtarDegeri.innerText().trim() : "";
  }

  /** Anahtar değeri sayfada görünüyorsa true döner (yalnız oluşturulduğu anda görünmeli). */
  public boolean anahtarDegeriGorunuyorMu() {
    return gorunurMu(olusanAnahtarDegeri, 3_000);
  }

  /** Verilen adlı anahtar listede varsa true döner. */
  public boolean anahtarListedeMi(String anahtarAdi) {
    return gorunurMu(anahtarSatiri(anahtarAdi));
  }

  /** Verilen adlı anahtar listede yoksa true döner. */
  public boolean anahtarListedeYokMu(String anahtarAdi) {
    return gorunmuyorMu(anahtarSatiri(anahtarAdi));
  }

  /** Anahtarı "İptal et" ile iptal eder ve onay penceresini onaylar. */
  public void anahtarIptalEtme(String anahtarAdi) {
    sayfaHazirOlanaKadarBekleme();
    buton(anahtarSatiri(anahtarAdi), "İptal et").click();
    onayPenceresiOnayButonu.click();
  }

  /** Sayfayı yeniler. */
  public void sayfayiYenileme() {
    page.reload();
  }

  // =====================================================================
  // Talep detayı (Onayla / Reddet / Karşılandı yalnız onay rolünde görünür)
  // =====================================================================

  /** "Onay bekliyor" sekmesinde başlıkla arar ve talebin detayını açar. */
  public void onayBekleyenTalebiAcma(String baslik) {
    adresAcma("/datarequest?status=pending&q=" + URLEncoder.encode(baslik, StandardCharsets.UTF_8));
    link(baslik).click();
  }

  /** Açık olan talep detayındaki durum etiketi (ör. "Açık", "Kapanmış · Karşılandı"). */
  public String talepDetayDurumuOkuma() {
    return talepDetayDurumu.innerText().trim();
  }

  /** Açık olan talep detayında Onayla'ya tıklar; onay penceresi açılmadan talep onaylanır. */
  public void talebiOnaylama() {
    sayfaHazirOlanaKadarBekleme();
    buton(yoneticiIslemleri, "Onayla").click();
  }

  /** Açık olan talep detayında Reddet'e tıklar ve onay penceresini onaylar. */
  public void talebiReddetme(String gerekce) {
    sayfaHazirOlanaKadarBekleme();
    buton(yoneticiIslemleri, "Reddet").click();
    retGerekcesiAlani.fill(gerekce);
    onayPenceresiOnayButonu.click();
  }

  /** Açık olan talep detayında Reddet'e tıklar; ret gerekçesi penceresi açılır. */
  public void retPenceresiniAcma() {
    sayfaHazirOlanaKadarBekleme();
    buton(yoneticiIslemleri, "Reddet").click();
  }

  /** Açık olan ret penceresinde gerekçe alanına yazar (öncekini silerek). */
  public void retGerekcesiYazma(String gerekce) {
    retGerekcesiAlani.fill(gerekce);
  }

  /** Açık olan onay penceresindeki onay düğmesi (ör. "Talebi reddet") tıklanabilirse true döner. */
  public boolean onayDugmesiAktifMi() {
    return onayPenceresiOnayButonu.isEnabled();
  }

  /** Açık olan onay penceresini "Vazgeç" ile kapatır. */
  public void onayPenceresindenVazgecme() {
    page.locator("[data-bvakp-confirm-cancel]:visible").click();
  }

  /**
   * Talep detayında görünen yönetici işlem düğmeleri (ör. "Reddet", "Onayla", "Karşılandı",
   * "Yeniden aç"). "Veri Taleplerine dön" ve gizli karşılama paneli düğmeleri dahil değildir.
   */
  public List<String> yoneticiDugmeleriniOkuma() {
    sayfaHazirOlanaKadarBekleme();
    return yoneticiIslemleri
            .locator(
                    ".bvakp-dr-actions button:visible, "
                            + ".bvakp-dr-actions a[data-bvakp-fulfil-open]:visible")
            .allTextContents()
            .stream()
            .map(String::trim)
            .toList();
  }

  /** "Karşılandı" ile veri seti seçim panelini açar. */
  public void karsilamaPaneliniAcma() {
    // Yorum eklendikten sonra sayfa yenilenir; "Karşılandı" da sayfayı yeniden yükler.
    sayfaHazirOlanaKadarBekleme();
    page.locator("[data-bvakp-fulfil-open]").click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Paneldeki "Karşılandı olarak kapat" düğmesi tıklanabilir durumdaysa true döner. */
  public boolean karsilamaTamamlanabilirMi() {
    Locator kapat = page.locator("[data-bvakp-fulfil-submit]");
    return kapat.isEnabled() && !"true".equals(kapat.getAttribute("aria-disabled"));
  }

  /** Paneldeki listeden ilk veri setini seçer ve adını döndürür. */
  public String ilkVeriSetiniSecme() {
    // Radyo butonu özel tasarımlı olabilir; görünür olan etikete tıklanır.
    Locator ilkVeriSeti = page.locator("[data-bvakp-dataset-list] label").first();
    String veriSetiAdi = ilkVeriSeti.locator("input[type=radio]").getAttribute("data-title");
    ilkVeriSeti.click();
    return veriSetiAdi;
  }
  /** Karşılandı panelinde listelenen veri setlerinin adlarını döner. */
  @SuppressWarnings("unchecked")
  public List<String> panelSecenekleriniOkuma() {
    return (List<String>)
            page.locator("[data-bvakp-dataset-list] input[type='radio']")
                    .evaluateAll("els => els.map(e => e.value)");
  }

  /** Karşılandı panelindeki arama kutusuna yazar ve sonuç gelene kadar bekler. */
  public void panelVeriSetiArama(String ifade) {
    page.waitForResponse(
            r -> r.url().contains("/datarequest/datasets"),
            () -> page.locator("#field-request-dataset").fill(ifade));
    page.waitForCondition(() -> !panelIpucuOkuma().equals("Yükleniyor…"));
  }

  /** Paneldeki liste altı bilgisini okur ("… listeleniyor", "Eşleşen veri seti yok…"). */
  public String panelIpucuOkuma() {
    return page.locator("[data-bvakp-dataset-hint]").innerText().trim();
  }

  /** "Karşılandı olarak kapat"a tıklar ve onay penceresini onaylar. */
  public void karsilamayiTamamlama() {
    page.locator("[data-bvakp-fulfil-submit]").click();
    onayPenceresiOnayButonu.click();
  }

  /** Kapanmış talepte "Yeniden aç"a tıklar; onay penceresi çıkarsa onaylar. */
  public void talebiYenidenAcma() {
    sayfaHazirOlanaKadarBekleme();
    buton(yoneticiIslemleri, "Yeniden aç").click();
    if (gorunurMu(onayPenceresiOnayButonu, 3_000)) {
      onayPenceresiOnayButonu.click();
    }
    sayfaHazirOlanaKadarBekleme();
  }

  /** Ek Bilgiler'deki "Kabul edilen veri seti" değeri (yoksa "Hiçbiri"). */
  public String kabulEdilenVeriSetiOkuma() {
    return ekBilgiSatiri("Kabul edilen veri seti").getByRole(AriaRole.CELL).innerText().trim();
  }

  /** Ek Bilgiler'deki kabul edilen veri seti bağlantısına tıklar (veri setinin detayı açılır). */
  public void kabulEdilenVeriSetineGitme() {
    ekBilgiSatiri("Kabul edilen veri seti").getByRole(AriaRole.LINK).click();
  }

  /** Talep detayındaki Ek Bilgiler tablosu: Oluşturan, Organizasyon, Görünürlük... */
  public Map<String, String> talepEkBilgileriOkuma() {
    Map<String, String> bilgiler = new LinkedHashMap<>();
    for (Locator satir : bolum("Ek Bilgiler").getByRole(AriaRole.ROW).all()) {
      bilgiler.put(
              satir.getByRole(AriaRole.ROWHEADER).textContent().trim(),
              satir.getByRole(AriaRole.CELL).textContent().replaceAll("\\s+", " ").trim());
    }
    return bilgiler;
  }

  /** Talep detayındaki "Amaç" metni. */
  public String talepAmaciOkuma() {
    return page.locator("section[aria-labelledby='bvakp-request-purpose-title'] .bvakp-dr-text")
            .textContent()
            .trim();
  }

  /** Listede (Taleplerim ya da Veri Talepleri) başlığı verilen talebin detayını açar. */
  public void talepDetayiAcma(String baslik) {
    link(baslik).click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Listede başlığı verilen talebin detay adresi (ör. "/datarequest/{id}"). */
  public String talepDetayAdresiOkuma(String baslik) {
    return link(baslik).getAttribute("href");
  }

  /** Talep detayına yorum yazar ve "Yorum ekle"ye tıklar. */
  public void yorumEkleme(String yorum) {
    page.locator("#field-request-comment").fill(yorum);
    page.locator("form:has(#field-request-comment) [data-bvakp-counter-submit]").click();
  }

  /** Verilen yorum talep detayında görünüyorsa true döner. */
  public boolean yorumGorunurMu(String yorum) {
    return gorunurMu(page.getByText(yorum).first());
  }

  /** "Talep karşılandı olarak kapatıldı." bildirimi görünüyorsa true döner. */
  public boolean karsilandiMesajiGorunurMu() {
    return gorunurMu(page.getByText("Talep karşılandı olarak kapatıldı."));
  }

  /** "Talep onaylandı ve yayınlandı." bildirimi görünüyorsa true döner. */
  public boolean onaylandiMesajiGorunurMu() {
    return gorunurMu(page.getByText("Talep onaylandı ve yayınlandı."));
  }

  /** "Talep reddedildi." bildirimi görünüyorsa true döner. */
  public boolean reddedildiMesajiGorunurMu() {
    return gorunurMu(page.getByText("Talep reddedildi."));
  }

  /** Talep detayından "Veri Taleplerine dön" ile listeye döner. */
  public void veriTaleplerineDonme() {
    page.locator(".bvakp-dr-back-label").click();
  }

  /**
   * Veri Talepleri'nde durum sekmesine geçer: "Tümü", "Talep kabul edildi", "Veri erişime hazır",
   * "Talep reddedildi", "Değerlendirme bekliyor" (sonuncusu yalnız yöneticide).
   */
  public void talepDurumSekmesiAcma(String sekmeAdi) {
    page.getByRole(
                    AriaRole.NAVIGATION, new Page.GetByRoleOptions().setName("Talep durumu").setExact(true))
            .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(sekmeAdi).setExact(true))
            .click();
  }

  /** Veri Talepleri listesinde başlığı verilen talebin kartındaki durum etiketi. */
  public String talepKartiDurumuOkuma(String baslik) {
    return page.locator(".bvakp-dr-card")
            .filter(new Locator.FilterOptions().setHas(link(baslik)))
            .locator(".bvakp-history-kind")
            .innerText()
            .trim();
  }

  // =====================================================================
  // Genel Bakış (profil özeti, sayılar, hızlı erişim, son talepler)
  // =====================================================================

  /** Genel Bakış'taki "Son taleplerim" listesinin bir satırı. */
  public record SonTalep(String baslik, String tarih, String durum) {}

  /** Profil başlığındaki ad. */
  public String profilAdiOkuma() {
    Locator ad = page.locator("#bvakp-profile-name");
    return gorunurMu(ad) ? ad.textContent().trim() : "";
  }

  /** Adın altındaki bilgiler (ör. "@ckan_admin", "20 Ekim 2026 tarihinden beri üye"). */
  public List<String> profilBilgileriniOkuma() {
    return page.locator(".bvakp-profile-meta span").allTextContents().stream()
            .map(String::trim)
            .toList();
  }

  /** Profilde görünen e-posta adresi (yalnız sahibine gösterilir). */
  public String profilEpostasiOkuma() {
    Locator eposta = page.locator(".bvakp-profile-mail span").first();
    return gorunurMu(eposta) ? eposta.textContent().trim() : "";
  }

  /** Profil özetindeki sayılar: etiket (ör. "veri talebi") → değer. */
  public Map<String, Integer> profilSayilariniOkuma() {
    Locator kutular = page.locator(".bvakp-profile-stats > div");
    gorunurMu(kutular.first());
    Map<String, Integer> sayilar = new LinkedHashMap<>();
    for (Locator kutu : kutular.all()) {
      String deger = kutu.locator("dd").textContent().replaceAll("\\D", "");
      sayilar.put(
              kutu.locator("dt").textContent().trim(), deger.isEmpty() ? 0 : Integer.parseInt(deger));
    }
    return sayilar;
  }

  /** Genel Bakış'taki hızlı erişim kartlarının başlıkları. */
  public List<String> hizliErisimBasliklariniOkuma() {
    Locator basliklar = page.locator(".bvakp-quick-card .bvakp-quick-title");
    gorunurMu(basliklar.first());
    return basliklar.allTextContents().stream().map(String::trim).toList();
  }

  /** Başlığı verilen hızlı erişim kartına tıklar. */
  public void hizliErisimAcma(String baslik) {
    page.locator(".bvakp-quick-card")
            .filter(
                    new Locator.FilterOptions()
                            .setHas(
                                    page.locator(".bvakp-quick-title")
                                            .getByText(baslik, new Locator.GetByTextOptions().setExact(true))))
            .click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Genel Bakış'taki "Son taleplerim" listesi (en yeni üstte). */
  public List<SonTalep> sonTalepleriOkuma() {
    Locator satirlar = page.locator(".bvakp-recent-requests > li");
    gorunurMu(satirlar.first());
    return satirlar.all().stream()
            .map(
                    satir ->
                            new SonTalep(
                                    satir.locator(".bvakp-recent-title").textContent().trim(),
                                    satir.locator(".bvakp-recent-date").textContent().trim(),
                                    satir.locator(".bvakp-history-kind").textContent().trim()))
            .toList();
  }

  /** "Son taleplerim"deki "Tümünü gör →" bağlantısının adresi. */
  public String tumTaleplerAdresiOkuma() {
    return page.locator("section[aria-labelledby='bvakp-recent-title']")
            .getByRole(
                    AriaRole.LINK, new Locator.GetByRoleOptions().setName("Tümünü gör →").setExact(true))
            .getAttribute("href");
  }

  // =====================================================================
  // Takip Ettiklerim
  // =====================================================================

  /** Takip Ettiklerim'in üstündeki "N veri seti" sayısı. */
  public int takipSayisiOkuma() {
    Locator sayi = page.locator(".bvakp-orgs-count strong");
    gorunurMu(sayi);
    return Integer.parseInt(sayi.textContent().replaceAll("\\D", ""));
  }

  /** Takip Ettiklerim listesinde verilen başlıklı veri seti varsa true döner. */
  public boolean takipListesindeMi(String baslik) {
    return gorunurMu(takipListesiBaglantisi(baslik));
  }

  /** Takip Ettiklerim listesinde verilen başlıklı veri setinin detayını açar. */
  public void takipListesindenAcma(String baslik) {
    takipListesiBaglantisi(baslik).click();
    sayfaHazirOlanaKadarBekleme();
  }

  // =====================================================================
  // Profil Ayarları
  // =====================================================================

  /** Profil Ayarları formu açıksa true döner. */
  public boolean profilAyarlariAcikMi() {
    return gorunurMu(profilFormu()) && page.url().contains("/user/edit/");
  }

  /** Profil Ayarları formundaki bölüm başlıkları (ör. "Profil bilgileri", "Şifre"). */
  public List<String> profilBolumleriniOkuma() {
    return profilFormu().locator("section h2").allTextContents().stream()
            .map(String::trim)
            .toList();
  }

  /** Profil Ayarları'ndaki kullanıcı adı alanının değeri. */
  public String profilKullaniciAdiOkuma() {
    return page.locator("#field-username").inputValue();
  }

  /** Kullanıcı adı alanı düzenlenebiliyorsa (salt okunur ya da pasif değilse) true döner. */
  public boolean kullaniciAdiDuzenlenebilirMi() {
    return page.locator("#field-username").isEditable();
  }

  /** Profil Ayarları formunda verilen açıklama metni görünüyorsa true döner. */
  public boolean profilNotuGorunurMu(String metin) {
    return gorunurMu(
            profilFormu().getByText(metin, new Locator.GetByTextOptions().setExact(true)).first());
  }

  /**
   * Kullanıcı adı alanına tıklayıp klavyeyle yazmayı dener. Alan salt okunursa değer değişmez; form
   * kaydedilmez.
   */
  public void kullaniciAdinaYazmaDenemesi(String metin) {
    Locator alan = page.locator("#field-username");
    alan.click();
    page.keyboard().press("End");
    page.keyboard().type(metin);
  }

  /** Profil Ayarları'ndaki e-posta alanının değeri. */
  public String profilFormEpostasiOkuma() {
    return page.locator("#field-email").inputValue();
  }

  /** Profil Ayarları'ndaki Hakkında alanının değeri. */
  public String hakkimdaOkuma() {
    return page.locator("#field-about").inputValue();
  }

  /** Hakkında alanına verilen metni yazar ve "Değişiklikleri kaydet"e tıklar. */
  public void hakkimdaKaydetme(String metin) {
    page.locator("#field-about").fill(metin);
    buton(profilFormu(), "Değişiklikleri kaydet").click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Mevcut, yeni ve yeni tekrar şifre alanlarının üçü de boşsa true döner. */
  public boolean sifreAlanlariBosMu() {
    return page.locator("#field-password-old").inputValue().isEmpty()
            && page.locator("#field-password").inputValue().isEmpty()
            && page.locator("#field-password-confirm").inputValue().isEmpty();
  }

  /**
   * Şifre alanlarını doldurup "Değişiklikleri kaydet"e tıklar. Değerler loga yazılmaz; profil
   * bilgileri olduğu gibi gönderilir.
   */
  public void sifreDegistirmeDenemesi(String mevcutSifre, String yeniSifre) {
    page.locator("#field-password-old").fill(mevcutSifre);
    page.locator("#field-password").fill(yeniSifre);
    page.locator("#field-password-confirm").fill(yeniSifre);
    buton(profilFormu(), "Değişiklikleri kaydet").click();
  }

  /**
   * Kaydetmeden sonra şifre bölümündeki alan hataları ve sayfadaki uyarılar ("|" ile
   * birleştirilmiş). Süre içinde hata gelmezse boş metin.
   */
  public String sifreHatasiOkuma() {
    Locator alanHatalari =
            profilFormu()
                    .locator("section[aria-labelledby='bvakp-profile-password'] .bvakp-field-error");
    Locator uyarilar = page.getByRole(AriaRole.MAIN).getByRole(AriaRole.ALERT);
    try {
      alanHatalari
              .or(uyarilar)
              .first()
              .waitFor(new Locator.WaitForOptions().setTimeout(KAYIT_SONUCU_TIMEOUT_MS));
    } catch (TimeoutError e) {
      return "";
    }
    return Stream.concat(
                    alanHatalari.allTextContents().stream(), uyarilar.allTextContents().stream())
            .map(metin -> metin.replaceAll("\\s+", " ").trim())
            .filter(metin -> !metin.isEmpty())
            .distinct()
            .collect(Collectors.joining(" | "));
  }
  /** Profil Ayarları kaydedildikten sonra çıkan başarı mesajı; süre içinde gelmezse boş metin. */
  public String basariMesajiOkuma() {
    Locator mesaj = page.locator(".bvakp-auth-alert.is-success").first();
    try {
      mesaj.waitFor(new Locator.WaitForOptions().setTimeout(KAYIT_SONUCU_TIMEOUT_MS));
    } catch (TimeoutError e) {
      return "";
    }
    return mesaj.innerText().replaceAll("\\s+", " ").trim();
  }

  /** Yeni şifre alanını tarayıcı engelliyorsa uyarı metni; engellemiyorsa boş metin. */
  public String yeniSifreTarayiciUyarisi() {
    return (String)
            page.locator("#field-password")
                    .evaluate("e => e.validity.valid ? '' : e.validationMessage");
  }
  // =====================================================================
  // Yardımcılar
  // =====================================================================

  /** "Anahtarlarınız" listesinde adı birebir eşleşen anahtar satırı. */
  private Locator anahtarSatiri(String anahtarAdi) {
    return anahtarSatirlari.filter(
            new Locator.FilterOptions()
                    .setHas(page.getByText(anahtarAdi, new Page.GetByTextOptions().setExact(true))));
  }

  /** Ek Bilgiler'de başlığı verilen satır. */
  private Locator ekBilgiSatiri(String baslik) {
    return bolum("Ek Bilgiler")
            .getByRole(AriaRole.ROW)
            .filter(
                    new Locator.FilterOptions()
                            .setHas(
                                    page.getByRole(
                                            AriaRole.ROWHEADER,
                                            new Page.GetByRoleOptions().setName(baslik).setExact(true))));
  }

  /** Profil Ayarları formu. */
  private Locator profilFormu() {
    return page.locator("#user-edit-form");
  }

  /** Takip Ettiklerim listesinde başlığı birebir eşleşen veri seti bağlantısı. */
  private Locator takipListesiBaglantisi(String baslik) {
    return page.locator(".bvakp-account-body")
            .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(baslik).setExact(true))
            .first();
  }

  /** Görünen adı birebir eşleşen link. */
  private Locator link(String ad) {
    return page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(ad).setExact(true));
  }

  /** Verilen bölgede görünen adı birebir eşleşen düğme. */
  private static Locator buton(Locator bolge, String ad) {
    return bolge.getByRole(
            AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(ad).setExact(true));
  }
}