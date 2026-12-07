package com.bvakp.automation.pages.publicPortal;

import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Kamuya açık portalda arama: ana sayfadaki arama kutusu ve sonuç listesi (/dataset).
 *
 * <p>Arama bulanık eşleşir (benzer adlı onlarca sonuç gelir); bu yüzden kart her zaman başlığı
 * birebir aynı olana göre seçilir, ilk sonuca göre değil.
 */
public class PublicPortalSearchPage extends PublicPortalBasePage {

  private final Locator aramaKutusu;
  private final Locator araButonu;
  private final Locator sonucSayisi;

  public PublicPortalSearchPage(Page page) {
    super(page);
    // Ana sayfadaki arama: kutunun erişilebilir adı "Ara" (üst menüdeki kutunun adı farklıdır).
    this.aramaKutusu =
        page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Ara").setExact(true));
    this.araButonu =
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Ara").setExact(true));
    this.sonucSayisi = page.getByText(Pattern.compile("veri seti bulundu"));
  }

  /** Portalın ana sayfasını açar. */
  public void portaliAcma() {
    adresAcma("/");
    ReportManager.info("Kamuya açık portal açıldı");
  }

  /** Ana sayfadaki arama kutusuna yazıp "Ara"ya basar ve sonuç sayfasının gelmesini bekler. */
  public void veriSetiArama(String aramaMetni) {

    String beklenenParametre = "q=" + URLEncoder.encode(aramaMetni, StandardCharsets.UTF_8);

    aramaKutusu.fill(aramaMetni);
    araButonu.click();
    page.waitForURL(url -> url.contains(beklenenParametre));

    ReportManager.info("Portalda arandı: " + aramaMetni + " | Sonuç: " + sonucSayisiOkuma());
  }

  /** "5 veri seti bulundu" satırındaki sayı; satır görünmezse 0. */
  public int sonucSayisiOkuma() {
    if (!gorunurMu(sonucSayisi, 5_000)) {
      return 0;
    }
    // Metin "5 veri seti bulundu · “arama”"; arama metnindeki rakamlar karışmasın diye yalnız
    // baştaki sayı alınır (binlik nokta olabilir).
    String sayi = sonucSayisi.innerText().trim().split(" ")[0];
    return Integer.parseInt(sayi.replace(".", ""));
  }

  /** Arama sonuçlarında veri seti kartı varsa true döner. */
  public boolean veriSetiSonuclardaMi(String veriSetiAdi) {
    return gorunurMu(kart(veriSetiAdi));
  }

  /** Sonuç kartındaki değerleri okur. */
  public VeriSetiKarti veriSetiKartiOkuma(String veriSetiAdi) {

    Locator kart = kart(veriSetiAdi);

    return new VeriSetiKarti(
        kart.locator(".bvakp-card-cat").textContent().trim(),
        kart.locator(".bvakp-card-notes").textContent().trim(),
        kart.locator(".bvakp-formats .bvakp-fmt").allTextContents().stream()
            .map(String::trim)
            .toList(),
        kartSayisiOkuma(kart, "satır"),
        kartSayisiOkuma(kart, "kolon"));
  }

  /** Kartın başlığındaki linke tıklayıp veri seti detayını açar. */
  public void veriSetiAcma(String veriSetiAdi) {
    kart(veriSetiAdi)
        .getByRole(
            AriaRole.LINK, new Locator.GetByRoleOptions().setName(veriSetiAdi).setExact(true))
        .click();
    ReportManager.info("Veri seti detayı açıldı: " + veriSetiAdi);
  }

  // =====================================================================
  // Veri Setleri listesi, kategoriler ve filtreler
  // =====================================================================

  /** Veri Setleri sayfasını (/dataset/) filtresiz açar. */
  public void veriSetleriSayfasiniAcma() {
    adresAcma("/dataset/");
  }

  /** Ana sayfadaki "Kategoriler" kartları: kategori adı → veri seti sayısı (sayfadaki sırayla). */
  public Map<String, Integer> anaSayfaKategorileriniOkuma() {
    Locator kartlar = page.locator(".bvakp-cat-card");
    kartlar.first().waitFor();

    Map<String, Integer> kategoriler = new LinkedHashMap<>();
    for (Locator kart : kartlar.all()) {
      kategoriler.put(
          kart.locator(".bvakp-cat-name").innerText().trim(),
          sayiOkuma(kart.locator(".bvakp-cat-count").innerText()));
    }
    ReportManager.info("Ana sayfa kategorileri: " + kategoriler);
    return kategoriler;
  }

  /** Ana sayfadaki kategori kartına tıklar ve filtrelenmiş listenin açılmasını bekler. */
  public void anaSayfaKategorisiAcma(String kategori) {
    page.locator(".bvakp-cat-card")
        .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(kategori).setExact(true))
        .click();
    page.waitForURL(url -> url.contains("groups="));
  }

  /** Soldaki filtre bölümünün (ör. "Kategori") seçenekleri: ad → veri seti sayısı. */
  public Map<String, Integer> filtreSecenekleriniOkuma(String filtreBasligi) {
    Locator secenekler = filtreBolumu(filtreBasligi).locator(".bvakp-facet-item");
    secenekler.first().waitFor();

    Map<String, Integer> sonuc = new LinkedHashMap<>();
    for (Locator secenek : secenekler.all()) {
      sonuc.put(
          secenek.locator(".bvakp-facet-label").innerText().trim(),
          sayiOkuma(secenek.locator(".bvakp-facet-count").innerText()));
    }
    ReportManager.info(filtreBasligi + " filtresi: " + sonuc);
    return sonuc;
  }

  /** Filtre bölümünde seçeneğe tıklar ve listenin yenilenmesini bekler. */
  public void filtreSecme(String filtreBasligi, String secenek) {
    String oncekiAdres = page.url();
    filtreBolumu(filtreBasligi)
        .locator(".bvakp-facet-item a")
        .filter(
            new Locator.FilterOptions()
                .setHas(
                    page.locator(".bvakp-facet-label")
                        .getByText(secenek, new Locator.GetByTextOptions().setExact(true))))
        .click();
    page.waitForURL(url -> !url.equals(oncekiAdres));
    ReportManager.info("Filtre seçildi: " + filtreBasligi + " = " + secenek);
  }

  /** Sonuç listesinde görünen kartların kategorileri (bu sayfadaki kartlar). */
  public List<String> sonucKategorileriniOkuma() {
    return page.locator(".bvakp-result-list .bvakp-card-cat").allInnerTexts().stream()
        .map(String::trim)
        .toList();
  }

  /** Sonuç listesindeki kart sayısı (bu sayfadaki). */
  public int sonucKartiSayisi() {
    return page.locator(".bvakp-result-list li.bvakp-card").count();
  }

  /** "Aramanızla eşleşen veri seti bulunamadı." mesajı görünüyorsa true döner. */
  public boolean sonucBulunamadiMesajiVarMi() {
    return gorunurMu(
        page.locator(".bvakp-empty")
            .filter(
                new Locator.FilterOptions()
                    .setHasText("Aramanızla eşleşen veri seti bulunamadı.")));
  }

  /** Başlığı birebir eşleşen filtre bölümü (ör. "Kategori", "Format"). */
  private Locator filtreBolumu(String baslik) {
    return page.locator("section.bvakp-facet")
        .filter(
            new Locator.FilterOptions()
                .setHas(
                    page.locator(".bvakp-facet-title")
                        .getByText(baslik, new Locator.GetByTextOptions().setExact(true))));
  }

  /** "38 veri seti", "1.234" gibi metinden sayıyı alır. */
  private static int sayiOkuma(String metin) {
    return Integer.parseInt(metin.replaceAll("\\D", ""));
  }

  /** Sonuç listesindeki bir kartta görünen değerler. */
  public record SonucKarti(
      String baslik, String kategori, String organizasyon, List<String> formatlar) {}

  /** Sonuç listesindeki kartları (bu sayfadaki) okur. */
  public List<SonucKarti> sonucKartlariniOkuma() {
    List<SonucKarti> kartlar = new ArrayList<>();
    for (Locator kart : page.locator(".bvakp-result-list li.bvakp-card").all()) {
      kartlar.add(
          new SonucKarti(
              kart.locator(".bvakp-card-title").innerText().trim(),
              kart.locator(".bvakp-card-cat").innerText().trim(),
              kart.locator(".bvakp-card-org > span:nth-child(2)").innerText().trim(),
              kart.locator(".bvakp-formats .bvakp-fmt").allInnerTexts().stream()
                  .map(String::trim)
                  .toList()));
    }
    return kartlar;
  }

  /** Sırala menüsünden seçenek seçer (ör. "Ada Göre (A-Z)") ve listenin yenilenmesini bekler. */
  public void siralamaSecme(String secenek) {
    String oncekiAdres = page.url();
    page.locator(".bvakp-sort .bvakp-pill-button").click();
    page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(secenek).setExact(true))
        .click();
    page.waitForURL(url -> !url.equals(oncekiAdres) && url.contains("sort="));
    ReportManager.info("Sıralama seçildi: " + secenek);
  }

  /**
   * Başlığı birebir eşleşen sonuç kartı; "..._873" ararken "..._8731" seçilmez. Sayfadaki diğer
   * liste öğelerinde (filtreler, menü) başlık olmadığı için yalnız sonuç kartı eşleşir.
   */
  private Locator kart(String veriSetiAdi) {
    return page.getByRole(AriaRole.LISTITEM)
        .filter(
            new Locator.FilterOptions()
                .setHas(
                    page.getByRole(
                        AriaRole.HEADING,
                        new Page.GetByRoleOptions()
                            .setName(veriSetiAdi)
                            .setExact(true)
                            .setLevel(3))));
  }

  /** "3.546 satır", "57 kolon" gibi alt bilgilerden sayıyı alır. */
  private static int kartSayisiOkuma(Locator kart, String birim) {
    String metin =
        kart.locator(".bvakp-card-meta")
            .filter(new Locator.FilterOptions().setHasText(birim))
            .innerText();
    return Integer.parseInt(metin.replaceAll("\\D", ""));
  }

  /**
   * Sonuç kartında görünen değerler.
   *
   * @param formatlar kartta görünen format çipleri (Data API açıksa "API" da gelir)
   */
  public record VeriSetiKarti(
      String kategori, String aciklama, List<String> formatlar, int satirSayisi, int kolonSayisi) {}
  /** Filtre başlığı → panelde section'ın data-facet değeri. */
  private static final Map<String, String> FILTRE_ALANI =
          Map.of(
                  "Kategori", "groups",
                  "Etiket", "tags",
                  "Organizasyon", "organization",
                  "Format", "res_format",
                  "Lisans", "license_id");

  /**
   * Filtre panelindeki seçeneğe tıklar: seçili değilse seçer, seçiliyse kaldırır. Diğer seçimler
   * korunur (bağlantı mevcut filtreleri taşır). Sayfa yeni adresle yüklenene kadar bekler.
   */
  public void filtreTiklama(String filtre, String secenek) {
    String onceki = page.url();
    page.locator("section.bvakp-facet[data-facet='" + FILTRE_ALANI.get(filtre) + "']")
            .locator("a[title='" + secenek + "']")
            .click();
    page.waitForURL(url -> !url.equals(onceki));
    sayfaHazirOlanaKadarBekleme();
  }

  /** "Sırala" alanında seçili olan seçenek (ör. "En Güncel"). */
  public String siralamaSecimiOkuma() {
    return page.locator(".bvakp-sort .bvakp-pill-button b").textContent().trim();
  }

  /** Görünümü değiştirir: "list" (Liste görünümü) ya da "grid" (Izgara görünümü). */
  public void gorunumSecme(String gorunum) {
    String etiket = gorunum.equals("grid") ? "Izgara görünümü" : "Liste görünümü";
    page.locator(".bvakp-viewswitch a[aria-label='" + etiket + "']").click();
    page.locator(".bvakp-viewswitch[data-view='" + gorunum + "']").waitFor();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Seçili görünüm: "list" ya da "grid". */
  public String gorunumOkuma() {
    return page.locator(".bvakp-viewswitch").getAttribute("data-view");
  }

  /** Veri Setleri'ndeki "Sonuçlar içinde ara" kutusuna yazıp Enter'a basar. */
  public void sonuclarIcindeArama(String metin) {
    page.getByRole(
                    AriaRole.TEXTBOX,
                    new Page.GetByRoleOptions().setName("Sonuçlar içinde ara").setExact(true))
            .fill(metin);
    page.keyboard().press("Enter");
    page.waitForURL(url -> url.contains("q=" + metin));
    sayfaHazirOlanaKadarBekleme();
  }

  /** Adres çubuğundaki sorgu parametreleri, çözülmüş halde (ör. "groups=a&q=otomasyon"). */
  public String adresParametreleri() {
    String sorgu = URI.create(page.url()).getQuery();
    return sorgu == null ? "" : sorgu;
  }
}
