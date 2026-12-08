package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.playwright.PlaywrightManager;
import com.bvakp.automation.flows.avpFlows.OpenDataCreateFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataPublishFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataSetupFlow;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.pages.openData.OpenDataUpdateCalendarPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalDataSetPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalDataSetPage.GecmisKaydi;
import com.bvakp.automation.reporting.ReportManager;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Download;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Kamuya açık portaldaki veri seti detay sayfası testleri: Değişiklik Geçmişi, arşivden versiyon
 * indirme, güncellik bilgisi, istatistikler, atıf metni, benzer veri setleri ve API örnek kodu.
 *
 * <p>Testler, @BeforeClass'ta bir kez hazırlanan veri setini kullanır: yayınlanır ve bir kez manuel
 * güncellenir (v2). Böylece Değişiklik Geçmişi'nde hem "İlk yayın" (v1) hem "Güncelleme" (v2)
 * satırı bulunur.
 */
public class PublicPortalDetailTest extends AvpBaseTest {

  /** Portal verisinin hazır olması için en fazla beklenecek süre. */
  private static final int PORTAL_BEKLEME_SN = 240;

  /** İndirme sayısının artması için en fazla beklenecek süre. */
  private static final int SAYAC_BEKLEME_SN = 20;

  /** API örneklerinin sorguladığı kayıt sayısı (limit). */
  private static final int ORNEK_LIMIT = 5;

  /** Örnek koddaki tırnak içindeki adres. */
  private static final Pattern ORNEK_ADRES = Pattern.compile("\"(https?://[^\"]+)\"");

  private static final ObjectMapper JSON = new ObjectMapper();

  /**
   * @BeforeClass'ta yazılır, testler yalnızca okur. Yayında ve bir kez güncellenmiş (v2).
   */
  private String veriSeti;

  /** Veri setinin portaldaki adres adı (/dataset/{ad}); @BeforeClass'ta okunur. */
  private String portalAdresAdi;

  /** Veri setinin portaldaki DataStore kaynağı (API örneklerindeki resource_id). */
  private String kaynakId;

  // ------------------------------------------------------------------
  // Hazırlık
  // ------------------------------------------------------------------

  /**
   * Veri setini oluşturur, yayınlar, bir kez manuel günceller ve portala inmesini bekler.
   * BaseTest'in her test öncesi oturumu bu aşamada henüz açılmadığı için kendi Playwright oturumunu
   * açıp kapatır.
   */
  @BeforeClass
  public void veriSetiHazirlama() {

    PlaywrightManager.initialize(authStateKullan());
    boolean basarili = false;

    try {
      avpOturumuHazirlama(PortalRol.HAZIRLAYAN);
      new OpenDataPage(page()).acikVeriPortalinaGitme();

      OpenDataPublishPage publishPage = new OpenDataPublishPage(page());
      OpenDataPublishFlow publishFlow = new OpenDataPublishFlow(publishPage);
      OpenDataSetupFlow setupFlow =
          new OpenDataSetupFlow(new OpenDataCreateFlow(page()), publishPage, publishFlow);

      veriSeti = setupFlow.yayindaVeriSetiOlusturma("otomasyon_portal_detay");
      publishFlow.manuelGuncellemeBaslatma(veriSeti);
      Assert.assertTrue(
          new OpenDataUpdateCalendarPage(page()).gecmisteSonucaUlastiMi(veriSeti, "Başarılı"),
          "Ön koşul: manuel güncelleme Başarılı olmadı.");

      PublicPortalApi api = PublicPortalApi.portaldan();
      JsonNode paket = api.paketHazirOlanaKadarBekleme(veriSeti, PORTAL_BEKLEME_SN);
      portalAdresAdi = paket.path("name").asText();
      kaynakId = PublicPortalApi.datastoreKaynakId(paket).orElseThrow();
      portalKayitlariniBekleme(api, kaynakId);

      ReportManager.info("Portal detay veri seti hazır: " + veriSeti + " | " + portalAdresAdi);
      basarili = true;

    } finally {
      // Hazırlık patlarsa trace/video saklansın diye statü HATALI olarak verilir.
      PlaywrightManager.close("veriSetiHazirlama", basarili ? "HAZIRLIK" : "HATALI");
    }
  }

  /**
   * Güncellemeden sonra portal veriyi yeniden yüklerken kayıtlar bir süre 0 görünür; kayıtlar
   * dolana kadar 5 saniyede bir tekrar sorar.
   */
  private static void portalKayitlariniBekleme(PublicPortalApi api, String kaynakId) {
    try {
      Awaitility.await("Portal kayıtları")
          .atMost(Duration.ofSeconds(PORTAL_BEKLEME_SN))
          .pollDelay(Duration.ZERO)
          .pollInterval(Duration.ofSeconds(5))
          .until(() -> api.kayitlariGetir(kaynakId, 1).toplam(), toplam -> toplam > 0);
    } catch (ConditionTimeoutException e) {
      throw new AssertionError(
          "Ön koşul: portalda kayıtlar " + PORTAL_BEKLEME_SN + " sn içinde yüklenmedi.", e);
    }
  }

  /** Veri setinin portaldaki detay sayfasını açar. */
  private PublicPortalDataSetPage detayAcma() {
    PublicPortalDataSetPage detay = new PublicPortalDataSetPage(page());
    ReportManager.step("Portalda detay sayfası açılıyor: " + veriSeti);
    detay.veriSetiSayfasiniAcma(portalAdresAdi);
    return detay;
  }

  /** Kopyala butonlarının panoya yazdığını okuyabilmek için pano iznini verir. */
  private void panoIzniVerme() {
    page().context().grantPermissions(List.of("clipboard-read", "clipboard-write"));
  }

  /** Panodaki metin. */
  private String panoyuOkuma() {
    return ((String) page().evaluate("() => navigator.clipboard.readText()")).trim();
  }

  // ------------------------------------------------------------------
  // Değişiklik Geçmişi ve güncellik
  // ------------------------------------------------------------------

  /**
   * Değişiklik Geçmişi'nin ilk yayın ve güncelleme kayıtlarını listelediğini, önceki versiyonun
   * (v1) arşivden indirilebildiğini ve güncellik bilgisinin gösterildiğini doğrular.
   */
  @Test
  public void gecmisVersiyonIndirilir() {
    PublicPortalDataSetPage detay = detayAcma();

    List<GecmisKaydi> gecmis = detay.degisiklikGecmisiniOkuma();
    ReportManager.info("Değişiklik Geçmişi: " + gecmis);

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
        gecmis.stream().anyMatch(kayit -> kayit.tur().equals("Güncelleme")),
        "Değişiklik Geçmişi'nde Güncelleme kaydı yok.");
    for (GecmisKaydi kayit : gecmis) {
      soft.assertFalse(kayit.tarih().isBlank(), kayit.tur() + " kaydında tarih yok.");
      soft.assertNotNull(kayit.indirmeAdresi(), kayit.tur() + " kaydında İndir bağlantısı yok.");
    }

    GecmisKaydi ilkYayin =
        gecmis.stream()
            .filter(kayit -> kayit.tur().equals("İlk yayın"))
            .findFirst()
            .orElseThrow(() -> new AssertionError("İlk yayın kaydı yok: " + gecmis));
    soft.assertTrue(
        ilkYayin.indirmeAdresi().endsWith("-v1.csv"),
        "İlk yayın kaydı v1 dosyasını göstermiyor: " + ilkYayin.indirmeAdresi());

    // Ham CSV bağlantısı tarayıcıda açılabilir; indirme isteği doğrudan gönderilir.
    ReportManager.step("Önceki versiyon (v1) arşivden indiriliyor.");
    APIResponse v1 = page().request().get(ilkYayin.indirmeAdresi());
    soft.assertEquals(v1.status(), 200, "v1 indirilemedi.");
    soft.assertTrue(v1.body().length > 0, "v1 dosyası boş indi.");
    ReportManager.info("v1 indirildi: " + v1.body().length + " bayt");

    String guncellik = detay.guncellikBilgisiOkuma();
    ReportManager.info("Güncellik: " + guncellik);
    soft.assertTrue(guncellik.contains("güncellendi"), "Güncellik bilgisi yok: " + guncellik);
    soft.assertNotNull(
        detay.ekBilgileriOkuma().get("Son Güncelleme"), "Ek Bilgiler'de Son Güncelleme yok.");
    soft.assertAll();

    ReportManager.pass("Değişiklik Geçmişi listeleniyor, v1 arşivden indirilebiliyor.");
  }

  // ------------------------------------------------------------------
  // İstatistikler
  // ------------------------------------------------------------------

  /**
   * Görüntülenme, İndirme ve Takipçi sayılarının gösterildiğini ve bir kaynak indirildiğinde
   * İndirme sayısının hemen bir arttığını doğrular.
   */
  @Test
  public void indirmeSayisiAnindaArtar() {
    PublicPortalDataSetPage detay = detayAcma();

    Map<String, Integer> istatistikler = detay.istatistikleriOkuma();
    ReportManager.info("İstatistikler: " + istatistikler);
    Assert.assertEquals(
        List.copyOf(istatistikler.keySet()),
        List.of("Görüntülenme", "İndirme", "Takipçi"),
        "Detay sayfası istatistikleri");
    int onceki = istatistikler.get("İndirme");

    ReportManager.step("CSV indiriliyor | Önceki indirme sayısı: " + onceki);
    Download indirme = detay.kaynakIndirme("CSV");
    Assert.assertNull(indirme.failure(), "CSV indirilemedi: " + indirme.failure());

    int sonraki;
    try {
      sonraki =
          Awaitility.await("İndirme sayısı")
              .atMost(Duration.ofSeconds(SAYAC_BEKLEME_SN))
              .pollDelay(Duration.ZERO)
              .pollInterval(Duration.ofSeconds(2))
              .pollInSameThread()
              .until(
                  () -> {
                    detay.veriSetiSayfasiniAcma(portalAdresAdi);
                    return detay.istatistikleriOkuma().get("İndirme");
                  },
                  sayi -> sayi > onceki);
    } catch (ConditionTimeoutException e) {
      throw new AssertionError(
          "İndirme sayısı " + SAYAC_BEKLEME_SN + " sn içinde artmadı: " + onceki, e);
    }

    Assert.assertEquals(sonraki, onceki + 1, "İndirme sayısı bir artmalı.");
    ReportManager.pass("İndirme sayısı güncellendi: " + onceki + " → " + sonraki);
  }

  // ------------------------------------------------------------------
  // Atıf ve benzer veri setleri
  // ------------------------------------------------------------------

  /**
   * "Nasıl atıf yapılır" metninin yayımcı, yıl, veri seti adı ve portal adını içerdiğini; Kopyala
   * ile aynı metnin panoya kopyalandığını doğrular.
   */
  @Test
  public void atifMetniKopyalanir() {
    panoIzniVerme();
    PublicPortalDataSetPage detay = detayAcma();

    String atif = detay.atifMetniOkuma();
    ReportManager.info("Atıf metni: " + atif);

    SoftAssert soft = new SoftAssert();
    for (String parca :
        List.of(
            "TCDD Taşımacılık",
            "(" + LocalDate.now().getYear() + ")",
            veriSeti,
            "[Veri seti]",
            "Açık Veri Portalı")) {
      soft.assertTrue(atif.contains(parca), "Atıf metninde '" + parca + "' yok: " + atif);
    }

    ReportManager.step("Atıf metni kopyalanıyor.");
    soft.assertEquals(detay.atifKopyalama(), "Kopyalandı", "Kopyala butonu etiketi");
    soft.assertEquals(panoyuOkuma(), atif, "Panodaki metin atıf metniyle aynı değil.");
    soft.assertAll();

    ReportManager.pass("Atıf metni doğru ve kopyalanabiliyor.");
  }

  /**
   * Benzer Veri Setleri listesinin dolu olduğunu, veri setinin kendisini içermediğini ve listeden
   * seçilen veri setinin detay sayfasının açıldığını doğrular.
   */
  @Test
  public void benzerVeriSetiAcilir() {
    PublicPortalDataSetPage detay = detayAcma();

    Map<String, String> benzerler = detay.benzerVeriSetleriniOkuma();
    ReportManager.info("Benzer veri setleri: " + benzerler);
    Assert.assertFalse(benzerler.isEmpty(), "Benzer Veri Setleri listesi boş.");

    SoftAssert soft = new SoftAssert();
    soft.assertFalse(
        benzerler.containsKey(veriSeti), "Veri seti kendine benzer olarak listelendi.");
    benzerler.forEach(
        (ad, altSatir) ->
            soft.assertTrue(
                altSatir.contains("indirme"), ad + ": kurum/indirme bilgisi yok: " + altSatir));

    String secilen = benzerler.keySet().iterator().next();
    ReportManager.step("Benzer veri seti açılıyor: " + secilen);
    detay.benzerVeriSetiAcma(secilen);
    soft.assertTrue(
        detay.veriSetiSayfasiGoruntulendiMi(secilen), secilen + " detay sayfası açılmadı.");
    soft.assertAll();

    ReportManager.pass("Benzer veri setleri listeleniyor, seçilen veri seti açılıyor.");
  }

  // ------------------------------------------------------------------
  // API ile kullanın
  // ------------------------------------------------------------------

  /**
   * "API ile kullanın" bölümünde Python, JavaScript ve cURL sekmelerinin bu veri setinin
   * resource_id'siyle datastore_search örneği gösterdiğini; örnekteki sorgunun çalışıp limit kadar
   * kayıt döndürdüğünü ve Kopyala ile kodun panoya kopyalandığını doğrular.
   */
  @Test
  public void apiOrnekKodlariCalisir() throws JsonProcessingException {
    panoIzniVerme();
    PublicPortalDataSetPage detay = detayAcma();

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(detay.seciliApiSekmesiOkuma(), "Python", "Varsayılan sekme");

    for (String dil : List.of("Python", "JavaScript", "cURL")) {
      ReportManager.step(dil + " sekmesi açılıyor.");
      detay.apiSekmesiSecme(dil);
      String kod = detay.apiKoduOkuma();
      ReportManager.info(dil + " örneği:\n" + kod);

      soft.assertTrue(kod.contains("datastore_search"), dil + ": datastore_search yok.");
      soft.assertTrue(kod.contains(kaynakId), dil + ": bu veri setinin resource_id'si yok.");
      soft.assertTrue(
          kod.contains(dilAnahtari(dil)), dil + ": " + dilAnahtari(dil) + " kullanılmıyor.");

      // Örnekteki sorgu gerçekten çalıştırılır.
      String adres = ornekAdresi(dil, kod);
      APIResponse yanit = page().request().get(adres);
      soft.assertEquals(yanit.status(), 200, dil + " örneğindeki sorgu başarısız: " + adres);
      JsonNode sonuc = JSON.readTree(yanit.text());
      soft.assertTrue(sonuc.path("success").asBoolean(), dil + ": API success=false döndü.");
      soft.assertEquals(
          sonuc.path("result").path("records").size(),
          ORNEK_LIMIT,
          dil + ": örnek sorgu limit kadar kayıt döndürmedi.");
    }

    ReportManager.step("cURL örneği kopyalanıyor.");
    String kod = detay.apiKoduOkuma();
    soft.assertEquals(detay.apiKoduKopyalama(), "Kopyalandı", "Kopyala butonu etiketi");
    soft.assertEquals(panoyuOkuma(), kod, "Panodaki kod cURL örneğiyle aynı değil.");
    soft.assertAll();

    ReportManager.pass("API örnekleri üç dilde doğru, çalışıyor ve kopyalanabiliyor.");
  }

  /** Dilin örnekte kullanması beklenen ifade. */
  private static String dilAnahtari(String dil) {
    return switch (dil) {
      case "Python" -> "requests.get";
      case "JavaScript" -> "fetch(";
      default -> "curl ";
    };
  }

  /**
   * Örnek koddan çalıştırılacak adresi çıkarır. JavaScript ve cURL'de parametreler adrestedir;
   * Python'da adres parametresizdir, parametreler sözlükte verilir ve burada eklenir.
   */
  private String ornekAdresi(String dil, String kod) {
    Matcher eslesme = ORNEK_ADRES.matcher(kod);
    Assert.assertTrue(eslesme.find(), dil + " örneğinde adres bulunamadı.");
    String adres = eslesme.group(1);
    if (dil.equals("Python")) {
      Assert.assertTrue(
          kod.contains("\"limit\": " + ORNEK_LIMIT),
          "Python örneğinde limit " + ORNEK_LIMIT + " değil.");
      return adres + "?resource_id=" + kaynakId + "&limit=" + ORNEK_LIMIT;
    }
    Assert.assertTrue(
        adres.contains("limit=" + ORNEK_LIMIT),
        dil + " örneğinde limit " + ORNEK_LIMIT + " değil.");
    return adres;
  }
}
