package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Kamuya açık portalın ana sayfası: üst bölüm (logo, menü), istatistik kartları, kategoriler, öne
 * çıkan veri setleri ve alt bölüm (footer) bağlantıları.
 */
public class PublicPortalHomePage extends PublicPortalBasePage {

  private final Locator marka;
  private final Locator anaMenu;
  private final Locator istatistikler;
  private final Locator kategoriKartlari;
  private final Locator oneCikanKartlar;
  private final Locator altBolum;

  public PublicPortalHomePage(Page page) {
    super(page);
    marka = page.locator("a.bvakp-brand");
    anaMenu =
            page.getByRole(
                    AriaRole.NAVIGATION, new Page.GetByRoleOptions().setName("Ana menü").setExact(true));
    istatistikler = page.locator(".bvakp-stats .bvakp-stat");
    kategoriKartlari = page.locator(".bvakp-cat-grid .bvakp-cat-card");
    oneCikanKartlar = page.locator(".bvakp-featured-grid > li.bvakp-card");
    altBolum = page.getByRole(AriaRole.CONTENTINFO);
  }

  /** "Nasıl Çalışır?" bölümündeki bir adım: numara (ör. "01"), başlık ve açıklama. */
  public record NasilCalisirAdimi(String numara, String baslik, String aciklama) {}

  /** Öne çıkan veri seti kartında görünen bilgiler. */
  public record OneCikanKart(
          String baslik, String kurum, List<String> formatlar, String tarih, String indirme) {}

  /** "Nasıl Çalışır?" bölümündeki adımlar, ekrandaki sırayla. */
  public List<NasilCalisirAdimi> nasilCalisirAdimlariniOkuma() {
    Locator kartlar = page.locator(".bvakp-how-grid .bvakp-how-card");
    gorunurMu(kartlar.first());
    return kartlar.all().stream()
            .map(
                    kart ->
                            new NasilCalisirAdimi(
                                    kart.locator(".bvakp-how-num").textContent().trim(),
                                    kart.locator("h3").textContent().trim(),
                                    kart.locator("p").textContent().trim()))
            .toList();
  }

  /** "Nasıl Çalışır?" bölümünün başlığı görünüyorsa true. */
  public boolean nasilCalisirBasligiGorunurMu() {
    return gorunurMu(
            page.getByRole(
                    AriaRole.HEADING,
                    new Page.GetByRoleOptions().setName("Nasıl Çalışır?").setExact(true)));
  }

  /** Ana sayfayı açar ve script'lerin yüklenmesini bekler. */
  public void anaSayfaAcma() {
    adresAcma("/");
    sayfaHazirOlanaKadarBekleme();
  }

  // =====================================================================
  // Üst bölüm
  // =====================================================================

  /** Üst bölümdeki TCDD logosu görünüyorsa true. */
  public boolean logoGorunurMu() {
    return gorunurMu(marka.locator("img.bvakp-brand-mark"));
  }

  /**
   * Logonun yanındaki başlık satırları: ["TCDD Taşımacılık A.Ş.", "Açık Veri Portalı"]. Ekranda CSS
   * ile büyük harf gösterildiği için innerText değil, HTML'deki metin (textContent) okunur.
   */
  public List<String> markaBasliklariniOkuma() {
    return marka.locator(".bvakp-brand-text > span").allTextContents().stream()
            .map(String::trim)
            .toList();
  }

  /** Ana menüdeki bağlantılar, ekrandaki sırayla: ad → adres. */
  public Map<String, String> menuBaglantilariniOkuma() {
    gorunurMu(anaMenu);
    return baglantilariOkuma(anaMenu.locator(".navbar-nav a"));
  }

  // =====================================================================
  // İstatistikler ve kategoriler
  // =====================================================================

  /**
   * İstatistik kartları, ekrandaki sırayla: etiket → değer (ör. "İndirme" → "2,3B"). Etiketler
   * ekranda CSS ile büyük harf gösterildiği için HTML'deki metin (textContent) okunur.
   */
  public Map<String, String> istatistikleriOkuma() {
    gorunurMu(istatistikler.first());
    Map<String, String> sonuc = new LinkedHashMap<>();
    for (Locator kart : istatistikler.all()) {
      sonuc.put(
              kart.locator(".lbl").textContent().trim(), kart.locator(".num").textContent().trim());
    }
    return sonuc;
  }

  /** Kategoriler bölümündeki kart sayısı. */
  public int kategoriKartiSayisi() {
    gorunurMu(kategoriKartlari.first());
    return kategoriKartlari.count();
  }

  /** Kategoriler bölümündeki "Tümünü gör" bağlantısına tıklar. */
  public void kategorilerTumunuGorTiklama() {
    bolumBaglantisi("Kategoriler", "^Tümünü gör").click();
    page.waitForURL(Pattern.compile("/dataset/?(\\?.*)?$"));
  }

  // =====================================================================
  // Öne çıkan veri setleri
  // =====================================================================

  /** Öne Çıkan Veri Setleri kartları, ekrandaki sırayla. */
  public List<OneCikanKart> oneCikanKartlariOkuma() {
    gorunurMu(oneCikanKartlar.first());
    return oneCikanKartlar.all().stream().map(PublicPortalHomePage::kartOkuma).toList();
  }

  /** Öne çıkan veri seti kartının başlığına tıklar. */
  public void oneCikanVeriSetiAcma(String baslik) {
    oneCikanKartlar
            .locator(".bvakp-card-title")
            .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(baslik).setExact(true))
            .click();
    page.waitForURL(Pattern.compile("/dataset/[^/?#]+$"));
  }

  /** Öne Çıkan Veri Setleri bölümündeki "Tüm veri setleri" bağlantısına tıklar. */
  public void tumVeriSetleriTiklama() {
    bolumBaglantisi("Öne Çıkan Veri Setleri", "^Tüm veri setleri").click();
    page.waitForURL(Pattern.compile("/dataset/?(\\?.*)?$"));
  }

  private static OneCikanKart kartOkuma(Locator kart) {
    Locator meta = kart.locator(".bvakp-card-meta");
    return new OneCikanKart(
            kart.locator(".bvakp-card-title").innerText().trim(),
            kart.locator(".bvakp-card-org span:not(.bvakp-avatar)").first().innerText().trim(),
            kart.locator(".bvakp-fmt").allInnerTexts().stream().map(String::trim).toList(),
            meta.first().innerText().trim(),
            meta.filter(new Locator.FilterOptions().setHasText("indirme")).innerText().trim());
  }

  // =====================================================================
  // Alt bölüm (footer)
  // =====================================================================

  /** Alt bölümdeki bağlantının adresi (ör. "KVKK Aydınlatma Metni" → "/privacy"). */
  public String altBaglantiAdresi(String ad) {
    return altBaglanti(ad).getAttribute("href");
  }

  /**
   * Alt bölümdeki bağlantıya tıklar ve açılan sayfanın HTTP durum kodunu döndürür. Yönlendirmeler
   * (3xx) atlanır; son sayfanın kodu döner.
   */
  public int altBaglantiAcma(String ad) {
    Response yanit =
            page.waitForResponse(
                    r ->
                            r.request().isNavigationRequest()
                                    && r.frame() == page.mainFrame()
                                    && (r.status() < 300 || r.status() >= 400),
                    altBaglanti(ad)::click);
    sayfaHazirOlanaKadarBekleme();
    return yanit.status();
  }

  // =====================================================================
  // Yardımcılar
  // =====================================================================

  private Locator altBaglanti(String ad) {
    return altBolum.getByRole(
            AriaRole.LINK, new Locator.GetByRoleOptions().setName(ad).setExact(true));
  }

  /** Başlığı verilen bölümün başlık satırındaki bağlantı (ör. "Tümünü gör →"). */
  private Locator bolumBaglantisi(String bolumBasligi, String baglantiRegex) {
    return bolum(bolumBasligi)
            .locator(".bvakp-section-head")
            .getByRole(
                    AriaRole.LINK, new Locator.GetByRoleOptions().setName(Pattern.compile(baglantiRegex)));
  }

  private static Map<String, String> baglantilariOkuma(Locator baglantilar) {
    Map<String, String> sonuc = new LinkedHashMap<>();
    for (Locator baglanti : baglantilar.all()) {
      sonuc.put(baglanti.innerText().trim(), baglanti.getAttribute("href"));
    }
    return sonuc;
  }
}