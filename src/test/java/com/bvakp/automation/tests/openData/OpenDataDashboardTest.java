package com.bvakp.automation.tests.openData;

import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.pages.openData.OpenDataDashboardPage;
import com.bvakp.automation.pages.openData.OpenDataDashboardPage.RaporFormati;
import com.bvakp.automation.pages.openData.OpenDataDashboardPage.TrendDonemi;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalDataSetPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalLoginPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage.SonucKarti;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.XlsxReader;
import com.microsoft.playwright.Download;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Açık Veri Portalı "Portal Dashboard" sekmesi testleri.
 *
 * <p>Doğrulanan alanlar, test sonunda alınan ekran görüntüsünde görünmeleri için kırmızı çerçeveyle
 * işaretlenir.
 */
public class OpenDataDashboardTest extends AvpBaseTest {

  private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy");

  /** Portaldaki indirmenin Dashboard'a yansıması için beklenen en uzun süre (sn). */
  private static final int INDIRME_BEKLEME_SN = 60;

  /** Oturumu hazırlar ve Portal Dashboard sekmesini açar. */
  private OpenDataDashboardPage dashboardAc() {

    avpOturumuHazirlama(PortalRol.HAZIRLAYAN);

    ReportManager.step("Açık Veri Portalı → Portal Dashboard açılıyor.");
    new OpenDataPage(page()).acikVeriPortalinaGitme();

    OpenDataDashboardPage dashboardPage = new OpenDataDashboardPage(page());
    dashboardPage.portalDashboardAcma();

    return dashboardPage;
  }

  /**
   * Dört istatistik kartının görüntülendiğini, değerlerinin sayı olduğunu ve Yayındaki Veri Seti
   * değerinin en az 1 olduğunu doğrular.
   */
  @Test
  public void istatistikKartlariGoruntuleme() {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    ReportManager.step("İstatistik kartları doğrulanıyor.");
    Assert.assertTrue(
            dashboardPage.toplamVeriSetiKartiGorunurMu(), "Toplam Veri Seti kartı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.toplamIndirmeKartiGorunurMu(), "Toplam İndirme kartı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.apiCagrisiKartiGorunurMu(), "API Çağrısı kartı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.portalZiyaretciKartiGorunurMu(),
            "Portal Ziyaretçi Sayısı kartı görüntülenemedi.");
    int yayindakiVeriSeti = dashboardPage.yayindakiVeriSetiAlma();
    int toplamIndirme = dashboardPage.toplamIndirmeAlma();
    int apiCagrisi = dashboardPage.apiCagrisiAlma();
    int portalZiyaretci = dashboardPage.portalZiyaretciAlma();
    ReportManager.info(
            "Kartlar | Yayındaki: "
                    + yayindakiVeriSeti
                    + " | İndirme: "
                    + toplamIndirme
                    + " | API: "
                    + apiCagrisi
                    + " | Ziyaretçi: "
                    + portalZiyaretci);

    // Ortamda otomasyonun yayınladığı veri setleri olduğu için en az 1 olmalı.
    Assert.assertTrue(
            yayindakiVeriSeti >= 1, "Yayındaki Veri Seti 0 görünüyor: " + yayindakiVeriSeti);
    alanlariCercevele(
            dashboardPage.toplamVeriSetiKarti(),
            dashboardPage.toplamIndirmeKarti(),
            dashboardPage.apiCagrisiKarti(),
            dashboardPage.portalZiyaretciKarti());

    ReportManager.info("PORTAL İSTATİSTİK KARTLARI DOĞRULANDI");
  }

  /**
   * Açık Veri Yönetimi ekranının sağ üstündeki "Açık Veri Portalı" butonuyla portalın yeni sekmede
   * açıldığını ve kullanıcı adı, şifre yeniden girilmeden oturumun açık geldiğini doğrular.
   */
  @Test
  public void portalaSifresizGecilir() {

    dashboardAc();

    ReportManager.step("Sağ üstteki Açık Veri Portalı butonuna tıklanıyor.");
    Page portal = new OpenDataPage(page()).portalaGecisYapma();
    try {
      PublicPortalLoginPage portalGiris = new PublicPortalLoginPage(portal);
      ReportManager.info("Açılan adres: " + portalGiris.adresAlma());

      Assert.assertTrue(
              portalGiris.hesapMenusuGorunurMu(),
              "Portal oturum açık gelmedi; kullanıcı adı ve şifre isteniyor: "
                      + portalGiris.adresAlma());
      String hesabim = portalGiris.hesabimAdresiOkuma();
      Assert.assertTrue(
              hesabim != null && hesabim.startsWith("/user/"),
              "Hesap menüsünde Hesabım bağlantısı yok: " + hesabim);

      ReportManager.pass(
              "Portala şifre girmeden geçildi; oturumdaki kullanıcı: "
                      + hesabim.substring("/user/".length()));
    } finally {
      portal.close();
    }
  }

  /**
   * Portal kullanım istatistiklerinin güncellendiğini doğrular: portalda bir veri setinin CSV'si
   * indirilir ve Portal Dashboard'daki Toplam İndirme sayısının arttığı görülür. Paralel koşuda
   * başka indirmeler de olabileceği için sayının en az bir artması beklenir.
   */
  @Test
  public void indirmeSayisiGuncellenir() {

    OpenDataDashboardPage dashboardPage = dashboardAc();
    int onceki = dashboardPage.toplamIndirmeAlma();
    ReportManager.info("İndirmeden önce Toplam İndirme: " + onceki);

    Page portal = page().context().newPage();
    try {
      PublicPortalSearchPage aramaPage = new PublicPortalSearchPage(portal);
      aramaPage.portaliAcma();
      aramaPage.veriSetiArama("otomasyon_");
      List<SonucKarti> kartlar = aramaPage.sonucKartlariniOkuma();
      Assert.assertFalse(kartlar.isEmpty(), "Ön koşul: portalda 'otomasyon_' veri seti yok.");
      String veriSeti = kartlar.get(0).baslik();

      ReportManager.step("Portalda veri setinin CSV'si indiriliyor: " + veriSeti);
      aramaPage.veriSetiAcma(veriSeti);
      Download indirme = new PublicPortalDataSetPage(portal).kaynakIndirme("CSV");
      Assert.assertNull(indirme.failure(), "CSV indirilemedi: " + indirme.failure());
    } finally {
      portal.close();
    }

    ReportManager.step("Portal Dashboard'daki Toplam İndirme yeniden okunuyor.");
    int sonraki;
    try {
      sonraki =
              Awaitility.await("Toplam İndirme")
                      .atMost(Duration.ofSeconds(INDIRME_BEKLEME_SN))
                      .pollDelay(Duration.ZERO)
                      .pollInterval(Duration.ofSeconds(5))
                      .pollInSameThread()
                      .until(
                              () -> {
                                // Menü butonu ikinci tıklamada menüyü kapatıyor; sayfa yenilenip sekme açılır.
                                page().reload();
                                dashboardPage.portalDashboardAcma();
                                return dashboardPage.toplamIndirmeAlma();
                              },
                              sayi -> sayi > onceki);
    } catch (ConditionTimeoutException e) {
      throw new AssertionError(
              "Toplam İndirme " + INDIRME_BEKLEME_SN + " sn içinde artmadı: " + onceki, e);
    }
    alanlariCercevele(dashboardPage.toplamIndirmeKarti());

    ReportManager.pass("Toplam İndirme güncellendi: " + onceki + " → " + sonraki);
  }

  /**
   * Format Dağılımı başlığını, grafiğini ve CSV/TSV/XLSX bilgilerini doğrular; formatların indirme
   * sayılarının toplamının Toplam İndirme kartıyla aynı olduğunu kontrol eder.
   */
  @Test
  public void formatDagiliminiGoruntuleme() {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    ReportManager.step("Format Dağılımı alanı doğrulanıyor.");
    Assert.assertTrue(
            dashboardPage.formatDagilimiBasligiGorunurMu(), "Format Dağılımı başlığı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.formatDagilimiGrafikGorunurMu(),
            "Format Dağılımı grafik alanı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.formatLegendleriGorunurMu(),
            "Format Dağılımındaki CSV, TSV ve XLSX bilgileri görüntülenemedi.");
    int toplamIndirme = dashboardPage.toplamIndirmeAlma();
    int formatToplami = dashboardPage.formatToplamiAlma();
    ReportManager.info("Toplam İndirme: " + toplamIndirme + " | Format toplamı: " + formatToplami);
    Assert.assertEquals(
            formatToplami,
            toplamIndirme,
            "Format Dağılımındaki indirmelerin toplamı Toplam İndirme kartıyla aynı değil.");
    alanlariCercevele(dashboardPage.formatDagilimiBasligi());

    ReportManager.info("FORMAT DAĞILIMI ALANI DOĞRULANDI");
  }

  /** Dönem seçimi testinin çalışacağı dönemler. */
  @DataProvider(name = "donemler")
  public Object[][] donemler() {
    return new Object[][] {{TrendDonemi.GUNLUK}, {TrendDonemi.HAFTALIK}, {TrendDonemi.AYLIK}};
  }

  /**
   * Seçilen dönemin sayfaya uygulandığını doğrular: "Dönem" listesinde görünür ve başlığın
   * altındaki dönem satırı seçilen döneme göre değişir (ör. Haftalık: 29.10.2026 – 04.11.2026).
   */
  @Test(dataProvider = "donemler")
  public void donemSecimi(TrendDonemi donem) {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    ReportManager.step(donem + " dönemi seçiliyor.");
    dashboardPage.trendDonemiSecme(donem);
    Assert.assertTrue(
            dashboardPage.trendDonemiSeciliMi(donem), donem + " seçildikten sonra listede görünmüyor.");

    String bitis = TARIH.format(LocalDate.now());
    String baslangic = TARIH.format(LocalDate.now().minusDays(geriGunSayisi(donem)));

    ReportManager.step("Dönem satırı doğrulanıyor: " + baslangic + " – " + bitis);
    Assert.assertTrue(
            dashboardPage.donemSatiriGorunurMu(baslangic, bitis),
            donem + ": dönem satırı " + baslangic + " – " + bitis + " olmalıydı.");
    for (String seri : List.of("İndirme", "API Çağrısı")) {
      Assert.assertTrue(
              dashboardPage.trendSerisiCiziliMi(seri),
              donem + ": trend grafiğinde " + seri + " serisi çizilmedi.");
    }
    ReportManager.info(donem + " trend grafiği: İndirme ve API Çağrısı serileri çizili.");

    alanlariCercevele(dashboardPage.indirmeApiTrendiBasligi());

    ReportManager.info("DÖNEM SEÇİMİ DOĞRULANDI | " + donem);
  }

  /** Dönemin başlangıcının bugünden kaç gün önce olduğu (ekranda gözlenen davranış). */
  private static int geriGunSayisi(TrendDonemi donem) {
    return switch (donem) {
      case GUNLUK -> 1; // son 24 saat
      case HAFTALIK -> 6; // bugün dahil 7 gün
      case AYLIK -> 29; // bugün dahil 30 gün
    };
  }

  /** En Çok İndirilen Veri Setleri başlığını ve açıklamasını doğrular. */
  @Test
  public void enCokIndirilenlerGoruntuleme() {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    ReportManager.step("En Çok İndirilen Veri Setleri alanı doğrulanıyor.");
    Assert.assertTrue(
            dashboardPage.enCokIndirilenBasligiGorunurMu(),
            "En Çok İndirilen Veri Setleri başlığı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.enCokIndirilenMetniGorunurMu(),
            "En Çok İndirilen Veri Setleri açıklaması görüntülenemedi.");
    List<Integer> indirmeler = dashboardPage.enCokIndirilenSayilariAlma();
    ReportManager.info("En çok indirilenler: " + indirmeler);
    Assert.assertFalse(indirmeler.isEmpty(), "En Çok İndirilen listesi boş.");
    Assert.assertTrue(
            buyuktenKucugeMu(indirmeler),
            "En Çok İndirilen listesi büyükten küçüğe sıralı değil: " + indirmeler);

    alanlariCercevele(dashboardPage.enCokIndirilenBasligi());

    ReportManager.info("EN ÇOK İNDİRİLEN VERİ SETLERİ ALANI DOĞRULANDI");
  }

  /** En Çok API ile Sorgulanan Veri Setleri başlığını ve açıklamasını doğrular. */
  @Test
  public void enCokSorgulananlarGoruntuleme() {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    ReportManager.step("En Çok API ile Sorgulanan Veri Setleri alanı doğrulanıyor.");
    Assert.assertTrue(
            dashboardPage.enCokApiBasligiGorunurMu(),
            "En Çok API ile Sorgulanan Veri Setleri başlığı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.enCokApiMetniGorunurMu(),
            "En Çok API ile Sorgulanan Veri Setleri açıklaması görüntülenemedi.");
    List<Integer> cagrilar = dashboardPage.enCokApiSayilariAlma();
    ReportManager.info("En çok API ile sorgulananlar: " + cagrilar);
    Assert.assertFalse(cagrilar.isEmpty(), "En Çok API ile Sorgulanan listesi boş.");
    Assert.assertTrue(
            buyuktenKucugeMu(cagrilar),
            "En Çok API ile Sorgulanan listesi büyükten küçüğe sıralı değil: " + cagrilar);
    alanlariCercevele(dashboardPage.enCokApiBasligi());

    ReportManager.info("EN ÇOK API İLE SORGULANAN VERİ SETLERİ ALANI DOĞRULANDI");
  }

  /** Kategori Dağılımı başlığını ve açıklamasını doğrular. */
  @Test
  public void kategoriDagiliminiGoruntuleme() {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    ReportManager.step("Kategori Dağılımı alanı doğrulanıyor.");
    Assert.assertTrue(
            dashboardPage.kategoriBasligiGorunurMu(), "Kategori Dağılımı başlığı görüntülenemedi.");
    Assert.assertTrue(
            dashboardPage.kategoriMetniGorunurMu(), "Kategori Dağılımı açıklaması görüntülenemedi.");

    alanlariCercevele(dashboardPage.kategoriDagilimiBasligi());

    ReportManager.info("KATEGORİ DAĞILIMI ALANI DOĞRULANDI");
  }

  /** Sayılar büyükten küçüğe sıralıysa true; eşit sayılar art arda gelebilir. */
  private static boolean buyuktenKucugeMu(List<Integer> sayilar) {
    for (int i = 1; i < sayilar.size(); i++) {
      if (sayilar.get(i) > sayilar.get(i - 1)) {
        return false;
      }
    }
    return true;
  }

  /**
   * "Rapor İndir" menüsünden önce PDF, sonra Excel raporunun indirildiğini doğrular. Excel'de
   * rakamların ve dönemin dashboard ile aynı olduğu, PDF'te dosyanın eksiksiz olduğu kontrol
   * edilir.
   */
  @Test
  public void raporIndirme() throws IOException {

    OpenDataDashboardPage dashboardPage = dashboardAc();

    // Rapor anındaki kart değerleri; Excel'deki Özet sayfasıyla karşılaştırılır.
    Map<String, Integer> kartlar =
            Map.of(
                    "Yayındaki Veri Seti", dashboardPage.yayindakiVeriSetiAlma(),
                    "Toplam İndirme", dashboardPage.toplamIndirmeAlma(),
                    "API Çağrısı", dashboardPage.apiCagrisiAlma(),
                    "Portal Ziyaretçi Sayısı", dashboardPage.portalZiyaretciAlma());

    Download pdf = raporuIndirme(dashboardPage, RaporFormati.PDF);
    pdfYapiKontrolu(
            Files.readString(pdf.path(), StandardCharsets.ISO_8859_1), pdf.suggestedFilename());
    ReportManager.info("PDF RAPORU DOĞRULANDI | " + pdf.suggestedFilename());

    Download excel = raporuIndirme(dashboardPage, RaporFormati.EXCEL);
    excelIcerikKontrolu(excel.path(), kartlar);
    ReportManager.info("EXCEL RAPORU DOĞRULANDI | " + excel.suggestedFilename());
  }

  /**
   * Raporu verilen formatta indirir; dosya adını, boş olmadığını ve gerçekten o formatta olduğunu
   * doğrular. İnen dosya Playwright'ın geçici klasöründedir (path()), test bitince silinir.
   */
  private static Download raporuIndirme(OpenDataDashboardPage dashboardPage, RaporFormati format)
          throws IOException {

    ReportManager.step(format + " raporu indiriliyor.");
    Download indirme = dashboardPage.raporIndirme(format);
    Assert.assertNull(indirme.failure(), format + " raporu indirilemedi: " + indirme.failure());

    String dosyaAdi = indirme.suggestedFilename();
    Assert.assertTrue(
            dosyaAdi.toLowerCase().endsWith(format.uzanti()),
            format + " raporunun dosya adı " + format.uzanti() + " ile bitmeli: " + dosyaAdi);

    Path dosya = indirme.path();
    ReportManager.step("Dosya doğrulanıyor: " + dosyaAdi + " | " + Files.size(dosya) + " bayt");
    Assert.assertTrue(Files.size(dosya) > 0, format + " raporu boş indi: " + dosyaAdi);
    try (InputStream girdi = Files.newInputStream(dosya)) {
      String imza =
              new String(girdi.readNBytes(format.imza().length()), StandardCharsets.ISO_8859_1);
      Assert.assertEquals(
              imza, format.imza(), dosyaAdi + " gerçek bir " + format + " dosyası değil.");
    }
    return indirme;
  }

  /**
   * Excel'in Özet sayfasındaki rakamların dashboard kartlarıyla, Rapor Bilgisi sayfasındaki dönem
   * ve kullanıcının ekrandakiyle aynı olduğunu doğrular.
   */
  private static void excelIcerikKontrolu(Path dosya, Map<String, Integer> kartlar)
          throws IOException {

    Map<String, String> ozet = XlsxReader.sayfaOkuma(dosya, "Özet");
    kartlar.forEach(
            (olcut, kartDegeri) -> {
              String excelDegeri = ozet.get(olcut);
              Assert.assertNotNull(excelDegeri, "Excel Özet sayfasında '" + olcut + "' satırı yok.");
              Assert.assertEquals(
                      (int) Double.parseDouble(excelDegeri),
                      (int) kartDegeri,
                      "Excel'deki " + olcut + " dashboard kartıyla aynı değil.");
            });
    ReportManager.info("Excel Özet = dashboard kartları: " + kartlar);

    Map<String, String> bilgi = XlsxReader.sayfaOkuma(dosya, "Rapor Bilgisi");
    LocalDate beklenenBaslangic = LocalDate.now().minusDays(geriGunSayisi(TrendDonemi.AYLIK));
    Assert.assertEquals(
            XlsxReader.tarihCevirme(bilgi.get("Dönem Başlangıcı")),
            beklenenBaslangic,
            "Excel'deki dönem başlangıcı dashboard dönemiyle aynı değil.");
    Assert.assertEquals(
            XlsxReader.tarihCevirme(bilgi.get("Dönem Bitişi")),
            LocalDate.now(),
            "Excel'deki dönem bitişi dashboard dönemiyle aynı değil.");
    Assert.assertEquals(
            bilgi.get("Üreten Kullanıcı"),
            PortalRol.HAZIRLAYAN.kullaniciAdi(),
            "Excel'deki Üreten Kullanıcı giriş yapan kullanıcı değil.");
    ReportManager.info(
            "Excel dönemi: " + TARIH.format(beklenenBaslangic) + " – " + TARIH.format(LocalDate.now()));
  }

  /** PDF'in yarım inmediğini ve en az bir sayfası olduğunu doğrular. */
  private static void pdfYapiKontrolu(String metin, String dosyaAdi) {
    Assert.assertTrue(
            metin.stripTrailing().endsWith("%%EOF"), dosyaAdi + " eksik inmiş: %%EOF ile bitmiyor.");
    Assert.assertTrue(
            metin.contains("/Type/Page") || metin.contains("/Type /Page"),
            dosyaAdi + " içinde sayfa bulunamadı.");
  }

  /**
   * Verilen alanların bulunduğu kartı kırmızı çerçeveyle işaretler.
   *
   * <p>Çerçeveler kaldırılmaz: test sonunda TestListener'ın aldığı ekran görüntüsünde doğrulanan
   * alanların görünmesi amaçlanır. Çerçeveleme başarısız olursa test etkilenmez.
   */
  private void alanlariCercevele(Locator... alanlar) {

    for (Locator alan : alanlar) {
      try {
        alan.first().scrollIntoViewIfNeeded();
        alan.first()
                .evaluate(
                        """
                                element => {
                                  let hedef = element.closest('.MuiCard-root, .MuiPaper-root');
                                  if (!hedef) {
                                    let parent = element.parentElement;
                                    while (parent) {
                                      const rect = parent.getBoundingClientRect();
                                      if (rect.width >= 180 && rect.height >= 80) {
                                        hedef = parent;
                                        break;
                                      }
                                      parent = parent.parentElement;
                                    }
                                  }
                                  if (hedef) {
                                    hedef.style.outline = '5px solid red';
                                    hedef.style.outlineOffset = '-5px';
                                  }
                                }
                                """);
      } catch (RuntimeException e) {
        ReportManager.warn("Alan çerçevelenemedi: " + e.getMessage());
      }
    }
  }
}