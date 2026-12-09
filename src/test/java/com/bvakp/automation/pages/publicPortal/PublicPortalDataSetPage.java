package com.bvakp.automation.pages.publicPortal;

import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Download;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Kamuya açık portalda veri seti detay sayfası (/dataset/{ad}).
 *
 * <p>Sayfa başlıklı bölümlerden oluşur ("Bu veri seti hakkında", "Veri ve Kaynaklar", "Ek
 * Bilgiler", "Değişiklik Geçmişi", "Lisans"); değerler önce bölüm başlığıyla, sonra bölümün içinde
 * aranır. Değerler okunur, doğrulama testte yapılır.
 */
public class PublicPortalDataSetPage extends PublicPortalBasePage {

  private static final String TAKIP_ET = "Takip Et";

  /** Takip düğmesinin metninin değişmesi (takip / takibi bırakma) için üst sınır. */
  private static final double TAKIP_SONUCU_TIMEOUT_MS = 15_000;

  private final Locator kategori;
  private final Locator aciklama;
  private final Locator ozetBilgiler;
  private final Locator kvkkNotu;
  private final Locator kaynaklar;
  private final Locator onizleLinki;
  private final Locator ekBilgiSatirlari;
  private final Locator lisans;
  private final Locator ilkYayinNotu;
  private final Locator gecmisSatirlari;
  private final Locator guncellik;
  private final Locator sayaclar;
  private final Locator atifKarti;
  private final Locator benzerVeriSetleri;
  private final Locator apiOrnegi;

  /** Değişiklik Geçmişi satırı: tarih, tür (İlk yayın / Güncelleme), not ve indirme adresi. */
  public record GecmisKaydi(String tarih, String tur, String not, String indirmeAdresi) {}

  public PublicPortalDataSetPage(Page page) {
    super(page);

    // Kategori, başlığın üstünde kategori filtresine giden linktir.
    this.kategori = page.locator("main a[href*='/dataset/?groups=']").first();

    Locator hakkinda = bolum("Bu veri seti hakkında");
    this.aciklama = hakkinda.locator(".bvakp-prose");
    this.ozetBilgiler = hakkinda.locator(".bvakp-about-facts span");

    Locator veriVeKaynaklar = bolum("Veri ve Kaynaklar");
    this.kaynaklar = veriVeKaynaklar.locator("ul.bvakp-resources").getByRole(AriaRole.LISTITEM);
    this.onizleLinki =
        veriVeKaynaklar.getByRole(
            AriaRole.LINK, new Locator.GetByRoleOptions().setName("Önizle").setExact(true));

    this.kvkkNotu = hakkinda.locator(".bvakp-about-privacy span");

    this.ekBilgiSatirlari = bolum("Ek Bilgiler").getByRole(AriaRole.ROW);
    this.lisans = bolum("Lisans").locator(".bvakp-side-license");
    this.ilkYayinNotu =
        bolum("Değişiklik Geçmişi")
            .getByRole(AriaRole.LISTITEM)
            .filter(new Locator.FilterOptions().setHasText("İlk yayın"))
            .locator(".bvakp-history-note");
    this.gecmisSatirlari = bolum("Değişiklik Geçmişi").locator(".bvakp-history-row");

    // Sağ sütun: Güncellik kartı ve Görüntülenme / İndirme / Takipçi sayaçları.
    this.guncellik = page.locator(".bvakp-side-fresh");
    this.sayaclar = page.locator(".bvakp-side-counts > div");
    this.atifKarti = page.locator(".bvakp-side-cite");
    this.benzerVeriSetleri =
        page.locator("section.bvakp-side-card")
            .filter(
                new Locator.FilterOptions()
                    .setHas(
                        page.locator(
                            "h3", new Page.LocatorOptions().setHasText("Benzer Veri Setleri"))))
            .locator(".bvakp-side-list li");
    this.apiOrnegi = page.locator(".bvakp-api-example");
  }

  // =====================================================================
  // Takip
  // =====================================================================

  /**
   * Başlıktaki takip düğmesi. Oturumsuzken ve takip edilmiyorken "Takip Et"; takip edilince metni
   * değişir (ör. "Takibi bırak").
   */
  private Locator takipDugmesi() {
    return page.getByRole(AriaRole.MAIN)
        .locator("button, a")
        .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Takip|Takibi")))
        .first();
  }

  /** Takip düğmesinin metni; düğme yoksa boş metin. */
  public String takipDugmesiMetni() {
    Locator dugme = takipDugmesi();
    return dugme.count() > 0 ? dugme.textContent().trim() : "";
  }

  /** Takip düğmesi "Takip Et" ise (veri seti takip edilmiyorsa) true döner. */
  public boolean takipEdilmiyorMu() {
    gorunurMu(takipDugmesi());
    return TAKIP_ET.equals(takipDugmesiMetni());
  }

  /** Takip düğmesine tıklar ve metninin değişmesini bekler (takip et / takibi bırak). */
  public void takipDurumunuDegistirme() {
    sayfaHazirOlanaKadarBekleme();
    String once = takipDugmesiMetni();
    takipDugmesi().click();
    page.waitForCondition(
        () -> {
          String simdi = takipDugmesiMetni();
          return !simdi.isEmpty() && !simdi.equals(once);
        },
        new Page.WaitForConditionOptions().setTimeout(TAKIP_SONUCU_TIMEOUT_MS));
  }

  /** Oturum yokken takip düğmesine tıklar (giriş ekranına yönlendirmesi beklenir). */
  public void takipDugmesineTiklama() {
    sayfaHazirOlanaKadarBekleme();
    takipDugmesi().click();
    sayfaHazirOlanaKadarBekleme();
  }

  /** Verilen tam adresi açar (ör. daha önce okunan detay adresi). */
  public void tamAdresAcma(String adres) {
    page.navigate(adres);
  }

  /** Veri setinin detay sayfasını adres adıyla (/dataset/<ad>) açar. */
  public void veriSetiSayfasiniAcma(String adresAdi) {
    adresAcma("/dataset/" + adresAdi);
  }

  /** Başlığı verilen adla birebir aynı olan detay sayfası açıldıysa true. */
  public boolean veriSetiSayfasiGoruntulendiMi(String veriSetiAdi) {
    return gorunurMu(
        page.getByRole(AriaRole.MAIN)
            .getByRole(
                AriaRole.HEADING,
                new Locator.GetByRoleOptions().setName(veriSetiAdi).setExact(true).setLevel(1)));
  }

  /** Kategori metnini döndürür. */
  public String kategoriOkuma() {
    return kategori.textContent().trim();
  }

  /** Açıklama metnini döndürür. */
  public String aciklamaOkuma() {
    return aciklama.textContent().trim();
  }

  /** Özet satırındaki kayıt (satır) sayısını döndürür. */
  public int satirSayisiOkuma() {
    return ozetSayisiOkuma("satır");
  }

  /** Özet satırındaki kolon sayısını döndürür. */
  public int kolonSayisiOkuma() {
    return ozetSayisiOkuma("kolon");
  }

  /** "Bu veri seti hakkında" bölümündeki KVKK notu; not yoksa boş metin. */
  public String kvkkNotuOkuma() {
    return gorunurMu(kvkkNotu) ? kvkkNotu.textContent().trim() : "";
  }

  /** "Veri ve Kaynaklar" listesi: format → indirme linki (sayfadaki sırayla). */
  public Map<String, String> indirmeLinkleriniOkuma() {

    Map<String, String> linkler = new LinkedHashMap<>();
    for (Locator kaynak : kaynaklar.all()) {
      linkler.put(
          kaynak.locator(".bvakp-fmt").textContent().trim(),
          kaynak
              .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("İndir"))
              .getAttribute("href"));
    }
    return linkler;
  }

  /** "Ek Bilgiler" tablosu: Yayımcı, Sorumlu Birim, İlk Yayın Tarihi... */
  public Map<String, String> ekBilgileriOkuma() {

    Map<String, String> bilgiler = new LinkedHashMap<>();
    for (Locator satir : ekBilgiSatirlari.all()) {
      bilgiler.put(
          satir.getByRole(AriaRole.ROWHEADER).textContent().trim(),
          satir.getByRole(AriaRole.CELL).textContent().trim());
    }
    return bilgiler;
  }

  /** Lisans adını döndürür. */
  public String lisansOkuma() {
    return lisans.textContent().trim();
  }

  /** Değişiklik Geçmişi'ndeki "İlk yayın" satırının notu (yayın açıklaması). */
  public String ilkYayinNotuOkuma() {
    return ilkYayinNotu.textContent().trim();
  }

  /** "Önizle" ile kaynak sayfasını (tablo, veri sözlüğü, API) açar. */
  public void onizlemeAcma() {
    onizleLinki.click();
    ReportManager.info("Kaynak önizleme sayfası açıldı");
  }

  /**
   * "Veri ve Kaynaklar"daki "API ile kullanın" bağlantısına tıklar (kaynak sayfasının API bölümü).
   */
  public void apiBaglantisinaTiklama() {
    bolum("Veri ve Kaynaklar")
        .getByRole(
            AriaRole.LINK,
            new Locator.GetByRoleOptions().setName("API ile kullanın").setExact(true))
        .click();
  }

  /** Değişiklik Geçmişi satırları, ekrandaki sırayla (en yeni üstte). */
  public List<GecmisKaydi> degisiklikGecmisiniOkuma() {
    gorunurMu(gecmisSatirlari.first());
    List<GecmisKaydi> kayitlar = new ArrayList<>();
    for (Locator satir : gecmisSatirlari.all()) {
      Locator indir = satir.locator("a.bvakp-history-download");
      kayitlar.add(
          new GecmisKaydi(
              satir.locator(".bvakp-history-date").textContent().trim(),
              satir.locator(".bvakp-history-kind").textContent().trim(),
              satir.locator(".bvakp-history-note").textContent().trim(),
              indir.count() > 0 ? indir.getAttribute("href") : null));
    }
    return kayitlar;
  }

  /** Güncellik kartının metni (ör. "Güncellik 1 saat önce güncellendi"). */
  public String guncellikBilgisiOkuma() {
    return guncellik.textContent().replaceAll("\\s+", " ").trim();
  }

  /** Sağdaki sayaçlar, ekrandaki sırayla: Görüntülenme, İndirme, Takipçi → sayı. */
  public Map<String, Integer> istatistikleriOkuma() {
    gorunurMu(sayaclar.first());
    Map<String, Integer> sonuc = new LinkedHashMap<>();
    for (Locator sayac : sayaclar.all()) {
      sonuc.put(
          sayac.locator(".lbl").textContent().trim(),
          Integer.parseInt(sayac.locator(".num").textContent().trim().replace(".", "")));
    }
    return sonuc;
  }

  /**
   * "Veri ve Kaynaklar"da verilen formatın (ör. "CSV") İndir butonuna basar ve inen dosyayı
   * döndürür.
   */
  public Download kaynakIndirme(String format) {
    Locator indir =
        kaynaklar
            .filter(
                new Locator.FilterOptions()
                    .setHas(
                        page.locator(
                            ".bvakp-fmt",
                            new Page.LocatorOptions()
                                .setHasText(Pattern.compile("^" + format + "$")))))
            .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("İndir"));
    return page.waitForDownload(indir::click);
  }

  // ------------------------------------------------------------------
  // Atıf
  // ------------------------------------------------------------------

  /** "Nasıl atıf yapılır" kartındaki kaynak gösterim metni. */
  public String atifMetniOkuma() {
    return atifKarti.locator(".bvakp-cite-text").textContent().trim();
  }

  /** Atıf kartındaki Kopyala'ya basar; butonun yeni etiketini ("Kopyalandı") döndürür. */
  public String atifKopyalama() {
    return kopyalaVeEtiketiOku(atifKarti.locator(".bvakp-copy-btn"));
  }

  // ------------------------------------------------------------------
  // Benzer veri setleri
  // ------------------------------------------------------------------

  /** Benzer Veri Setleri listesi: veri seti adı → alt satır ("TCDD Taşımacılık · 2 indirme"). */
  public Map<String, String> benzerVeriSetleriniOkuma() {
    Map<String, String> liste = new LinkedHashMap<>();
    for (Locator satir : benzerVeriSetleri.all()) {
      liste.put(
          satir.locator("a").textContent().trim(),
          satir.locator(".bvakp-side-list-sub").textContent().trim());
    }
    return liste;
  }

  /** Benzer Veri Setleri listesinden verilen veri setini açar. */
  public void benzerVeriSetiAcma(String ad) {
    benzerVeriSetleri
        .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(ad).setExact(true))
        .click();
  }

  // ------------------------------------------------------------------
  // API ile kullanın
  // ------------------------------------------------------------------

  /** API örneğinde dil sekmesini seçer: "Python", "JavaScript" ya da "cURL". */
  public void apiSekmesiSecme(String dil) {
    Locator sekme =
        apiOrnegi.getByRole(
            AriaRole.TAB, new Locator.GetByRoleOptions().setName(dil).setExact(true));
    sekme.click();
    page.waitForCondition(() -> "true".equals(sekme.getAttribute("aria-selected")));
  }

  /** Seçili sekmenin adı. */
  public String seciliApiSekmesiOkuma() {
    return apiOrnegi.locator("[role=tab][aria-selected=true]").textContent().trim();
  }

  /** Görünen (seçili sekmeye ait) örnek kod. */
  public String apiKoduOkuma() {
    return apiOrnegi.locator("pre.bvakp-api-code:not([hidden])").textContent().trim();
  }

  /** API örneğindeki Kopyala'ya basar; butonun yeni etiketini ("Kopyalandı") döndürür. */
  public String apiKoduKopyalama() {
    return kopyalaVeEtiketiOku(apiOrnegi.locator(".bvakp-copy-btn"));
  }

  /**
   * Kopyala butonuna basar ve etiket "Kopyala"dan değişene kadar bekler. Başarılıysa "Kopyalandı",
   * değilse "Kopyalanamadı" döner.
   */
  private String kopyalaVeEtiketiOku(Locator buton) {
    Locator etiket = buton.locator(".bvakp-copy-label");
    buton.click();
    page.waitForCondition(() -> !etiket.textContent().trim().equals("Kopyala"));
    return etiket.textContent().trim();
  }

  /** Özet satırındaki "<strong>3.529</strong> satır" gibi değerden sayıyı alır. */
  private int ozetSayisiOkuma(String birim) {
    String metin = ozetBilgiler.filter(new Locator.FilterOptions().setHasText(birim)).innerText();
    return Integer.parseInt(metin.replaceAll("\\D", ""));
  }
  // =====================================================================
  // Paylaş
  // =====================================================================

  private static final String BAGLANTIYI_KOPYALA = "Bağlantıyı kopyala";

  /** Paylaş menüsündeki bir seçenek: görünen ad ve paylaşılan adres (link ya da kopyalanacak). */
  public record PaylasimSecenegi(String ad, String adres) {}

  private Locator paylasMenusu() {
    return page.locator("ul.dropdown-menu[aria-labelledby='bvakpShare']");
  }

  /** Başlıktaki Paylaş düğmesine tıklar ve menünün açılmasını bekler. */
  public void paylasMenusunuAcma() {
    page.locator("#bvakpShare").click();
    paylasMenusu().locator(".dropdown-item").first().waitFor();
  }

  /** Paylaş menüsü açıksa true döner. */
  public boolean paylasMenusuAcikMi() {
    return gorunurMu(paylasMenusu());
  }

  /**
   * Açık Paylaş menüsündeki seçenekleri ekrandaki sırayla okur. Ekran okuyucu notu ("yeni sekmede
   * açılır") ada katılmaz; kopyalama düğmesinin adresi data-url'dir.
   */
  @SuppressWarnings("unchecked")
  public List<PaylasimSecenegi> paylasimSecenekleriniOkuma() {
    List<Map<String, String>> ham =
            (List<Map<String, String>>)
                    paylasMenusu()
                            .locator(".dropdown-item")
                            .evaluateAll(
                                    "els => els.map(e => ({"
                                            + " ad: Array.from(e.childNodes)"
                                            + "   .filter(n => !(n.classList && n.classList.contains('visually-hidden')))"
                                            + "   .map(n => n.textContent).join('').trim(),"
                                            + " adres: e.getAttribute('href') || e.getAttribute('data-url') || ''"
                                            + "}))");
    List<PaylasimSecenegi> secenekler = new ArrayList<>();
    for (Map<String, String> s : ham) {
      secenekler.add(new PaylasimSecenegi(s.get("ad"), s.get("adres")));
    }
    return secenekler;
  }

  /**
   * Panoyu okuma ve yazma iznini verir; "Bağlantıyı kopyala"ya tıklar ve panodaki metni döndürür.
   */
  public String baglantiyiKopyalama() {
    String origin = page.evaluate("() => location.origin").toString();
    page.context()
            .grantPermissions(
                    List.of("clipboard-read", "clipboard-write"),
                    new BrowserContext.GrantPermissionsOptions().setOrigin(origin));
    paylasMenusu()
            .getByRole(
                    AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(BAGLANTIYI_KOPYALA))
            .click();
    return page.evaluate("() => navigator.clipboard.readText()").toString().trim();
  }
}
