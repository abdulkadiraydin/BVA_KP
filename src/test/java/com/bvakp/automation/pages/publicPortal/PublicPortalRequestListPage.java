package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kamuya açık portalda Veri Talepleri genel listesi (/datarequest) ve talep detayı, oturum açmamış
 * ziyaretçinin gözünden: durum sekmeleri, arama, talep kartları ve detayda görünenler.
 */
public class PublicPortalRequestListPage extends PublicPortalBasePage {

  private final Locator durumSekmeleri;
  private final Locator talepSayisi;
  private final Locator aramaKutusu;
  private final Locator kartlar;
  private final Locator detayDurumu;
  private final Locator yonetimDugmeleri;
  private final Locator siralamaFormu;

  /** Listedeki bir talep kartı: başlık ve durum etiketi. */
  public record TalepKarti(String baslik, String durum) {}
  /** Listedeki bir talep kartının özeti: başlık, durum, amaç ve yorum sayısı. */
  public record TalepOzeti(String baslik, String durum, String amac, int yorumSayisi) {}

  /** Talep detayındaki bir yorum: yazan ve metin. */
  public record Yorum(String yazar, String metin) {}

  /** Kart alt satırındaki "… · 1 yorum" bilgisi. */
  private static final Pattern YORUM_SAYISI = Pattern.compile("(\\d+) yorum");

  public PublicPortalRequestListPage(Page page) {
    super(page);
    this.durumSekmeleri =
        page.getByRole(
                AriaRole.NAVIGATION,
                new Page.GetByRoleOptions().setName("Talep durumu").setExact(true))
            .getByRole(AriaRole.LINK);
    this.talepSayisi = page.locator(".bvakp-orgs-count strong");
    this.aramaKutusu =
        page.getByRole(
            AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Taleplerde ara").setExact(true));
    this.kartlar = page.locator(".bvakp-dr-card");
    this.detayDurumu = page.getByRole(AriaRole.MAIN).locator("header .bvakp-history-kind");
    this.yonetimDugmeleri = page.locator(".bvakp-dr-actionbar .bvakp-dr-actions button");
    this.siralamaFormu = page.locator("form.bvakp-dr-filter");
  }

  // =====================================================================
  // Liste
  // =====================================================================

  /** Veri Talepleri genel listesini açar. */
  public void listeyiAcma() {
    adresAcma("/datarequest");
    sayfaHazirOlanaKadarBekleme();
  }

  /** Durum sekmelerinin adları, ekrandaki sırayla. */
  public List<String> durumSekmeleriniOkuma() {
    gorunurMu(durumSekmeleri.first());
    return durumSekmeleri.allTextContents().stream().map(String::trim).toList();
  }

  /** Durum sekmesine geçer: "Tümü", "Talep kabul edildi", "Veri erişime hazır"... */
  public void durumSekmesiAcma(String sekme) {
    durumSekmeleri
        .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^" + sekme + "$")))
        .click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** "288 talep" satırındaki sayı. */
  public int talepSayisiOkuma() {
    return Integer.parseInt(talepSayisi.textContent().trim().replace(".", ""));
  }

  /** Sayfadaki talep kartları, ekrandaki sırayla. */
  public List<TalepKarti> kartlariOkuma() {
    return kartlar.all().stream()
        .map(
            kart ->
                new TalepKarti(
                    kart.locator("h2 a").textContent().trim(),
                    kart.locator(".bvakp-history-kind").textContent().trim()))
        .toList();
  }

  /** "Taleplerde ara" kutusuna yazıp Enter'a basar; seçili durum sekmesi korunur. */
  public void talepArama(String metin) {
    aramaKutusu.fill(metin);
    aramaKutusu.press("Enter");
    page.waitForURL(url -> url.contains("q="));
    sayfaHazirOlanaKadarBekleme();
  }

  /** Başlıktaki "Veri Talebi Oluştur" bağlantısının adresi. */
  public String talepOlusturAdresiOkuma() {
    return page.locator(".bvakp-dr-head a.bvakp-request-open").getAttribute("href");
  }
  /** Sayfadaki talep kartlarının özetleri, ekrandaki sırayla. */
  public List<TalepOzeti> kartOzetleriniOkuma() {
    return kartlar.all().stream().map(PublicPortalRequestListPage::kartOzeti).toList();
  }

  private static TalepOzeti kartOzeti(Locator kart) {
    Locator amac = kart.locator(".bvakp-my-request-purpose");
    Locator altSatir = kart.locator(".bvakp-my-request-meta");
    Matcher yorum =
            YORUM_SAYISI.matcher(altSatir.count() > 0 ? altSatir.textContent() : "");
    return new TalepOzeti(
            kart.locator("h2 a").textContent().trim(),
            kart.locator(".bvakp-history-kind").textContent().trim(),
            amac.count() > 0 ? amac.textContent().trim() : "",
            yorum.find() ? Integer.parseInt(yorum.group(1)) : 0);
  }

  /** "Sırala" alanında seçili seçenek (ör. "En yeni"). */
  public String seciliSiralamaOkuma() {
    return siralamaFormu.locator(".bvakp-pill-button b").textContent().trim();
  }

  /** "Sırala" alanından seçenek seçer ("En yeni", "En eski"); liste yeniden yüklenir. */
  public void siralamaSecme(String secenek) {
    String onceki = page.url();
    siralamaFormu.locator(".bvakp-pill-button").click();
    siralamaFormu
            .getByRole(AriaRole.OPTION, new Locator.GetByRoleOptions().setName(secenek).setExact(true))
            .click();
    page.waitForURL(url -> !url.equals(onceki) && url.contains("sort="));
    sayfaHazirOlanaKadarBekleme();
  }

  // =====================================================================
  // Talep detayı
  // =====================================================================

  /** Listede başlığı verilen talebin detayını açar. */
  public void talepDetayiAcma(String baslik) {
    page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(baslik).setExact(true))
        .click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Talep detayını adresinden açar (ör. "/datarequest/{id}"). */
  public void talepDetayAdresiniAcma(String adres) {
    adresAcma(adres);
    sayfaHazirOlanaKadarBekleme();
  }

  /** Detay sayfasının başlığı verilen talebe aitse true döner. */
  public boolean detayBasligiGorunurMu(String baslik) {
    return gorunurMu(
        page.getByRole(
            AriaRole.HEADING,
            new Page.GetByRoleOptions().setName(baslik).setExact(true).setLevel(1)),
        5_000);
  }

  /** Detaydaki durum etiketi (ör. "Talep kabul edildi"). */
  public String detayDurumuOkuma() {
    return detayDurumu.textContent().trim();
  }

  /** Detayda yorum yazma alanı görünüyorsa true döner. */
  public boolean yorumAlaniVarMi() {
    return gorunurMu(page.locator("#field-request-comment"), 3_000);
  }

  /** Detayda Onayla / Reddet / Karşılandı / Yeniden aç düğmelerinden biri varsa true döner. */
  public boolean yonetimDugmesiVarMi() {
    return yonetimDugmeleri.count() > 0;
  }
  /** Detay başlığının altındaki durum notu (ör. "Talep uygun bulunmamıştır. …"). */
  public String detayDurumNotuOkuma() {
    return page.getByRole(AriaRole.MAIN)
            .locator("header .bvakp-dr-status-note")
            .textContent()
            .trim();
  }

  /** Detaydaki yorumlar, ekrandaki sırayla. */
  public List<Yorum> yorumlariOkuma() {
    return page.locator(".bvakp-dr-comment").all().stream()
            .map(
                    yorum ->
                            new Yorum(
                                    yorum.locator(".bvakp-dr-comment-head strong").textContent().trim(),
                                    yorum.locator(".bvakp-dr-text").textContent().trim()))
            .toList();
  }

  /** Yorum alanı yerine "Yorumları portal yöneticileri yazar." notu görünüyorsa true döner. */
  public boolean yoneticiYorumNotuVarMi() {
    return gorunurMu(page.getByText("Yorumları portal yöneticileri yazar."), 3_000);
  }
}
