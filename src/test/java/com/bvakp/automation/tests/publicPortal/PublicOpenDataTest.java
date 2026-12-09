package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.api.core.ApiYanit;
import com.bvakp.automation.api.publicportal.DatastoreSonuc;
import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.base.ApiTesti;
import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.model.VeriSetiTanimi;
import com.bvakp.automation.pages.publicPortal.PublicPortalDataSetPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalResourcePage;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage;
import com.bvakp.automation.reporting.ReportManager;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Kapalı portalda yayınlanan veri setinin kamuya açık portalda (UI ve API) doğru göründüğünü
 * doğrular.
 *
 * <p>Beklenen değerler, @BeforeClass'ta yayın sırasında ekranlardan toplanan {@link
 * VeriSetiTanimi}'dir. Testler ortak veri setini yalnızca okur; paralel çalışabilir. {@link
 * ApiTesti} işaretli testler tarayıcı açmaz; sayfa nesnesi kullanmamalıdır.
 */
public class PublicOpenDataTest extends AvpBaseTest {

  /** CKAN datastore_search'te limit verilmezse dönen kayıt sayısı. */
  private static final int VARSAYILAN_LIMIT = 100;

  /** Sayfalama testinde bir istekte alınan kayıt sayısı. */
  private static final int SAYFA_BOYU = 50;

  /** Portaldaki toplam kayıt sayısı; API'den bütün kayıtları almak için kullanılır. */
  private int portalKayitSayisi;

  /** Ortak veri seti yayınlanırken işareti kaldırılan format; portalda bulunmamalıdır. */
  private static final String HARIC_FORMAT = PORTAL_HARIC_FORMAT;
  /** Paylaş menüsünde beklenen seçenekler, ekrandaki sırayla. */
  private static final List<String> PAYLASIM_SECENEKLERI =
          List.of(
                  "Bağlantıyı kopyala",
                  "E-posta ile gönder",
                  "X ile paylaş",
                  "LinkedIn ile paylaş",
                  "Facebook ile paylaş");

  /**
   * @BeforeClass'ta yazılır, testler yalnızca okur.
   */
  private VeriSetiTanimi tanim;

  private String adresAdi;
  private String kaynakId;

  /** Tek bir testin kullandığı kamuya açık portal sayfaları ve API istemcisi. */
  private record TestContext(
      PublicPortalSearchPage aramaPage,
      PublicPortalDataSetPage veriSetiPage,
      PublicPortalResourcePage kaynakPage,
      PublicPortalApi api) {}

  // ------------------------------------------------------------------
  // Hazırlık
  // ------------------------------------------------------------------

  /**
   * Kamuya açık portal testlerinin ortak veri setini alır (koşuda ilk çağıran sınıf hazırlar; bkz.
   * AvpBaseTest#ortakPortalVeriSetiAlma).
   */
  @BeforeClass
  public void ortakVeriSetiHazirlama() {
    PortalVeriSeti ortak = ortakPortalVeriSetiAlma("ortakVeriSetiHazirlama");
    tanim = ortak.tanim();
    adresAdi = ortak.adresAdi();
    kaynakId = ortak.kaynakId();
    portalKayitSayisi = ortak.kayitSayisi();
  }

  /** Testin kullanacağı sayfa nesnelerini ve API istemcisini oluşturur. */
  private TestContext testHazirligi() {
    return new TestContext(
        new PublicPortalSearchPage(page()),
        new PublicPortalDataSetPage(page()),
        new PublicPortalResourcePage(page()),
        PublicPortalApi.portaldan());
  }

  /** Veri seti detay sayfası açık olarak başlayan test hazırlığı. */
  private TestContext detaySayfasiAcikHazirlik() {
    TestContext ctx = testHazirligi();
    ReportManager.step("Kamuya açık portalda veri seti detay sayfası açılıyor: " + tanim.ad());
    ctx.veriSetiPage().veriSetiSayfasiniAcma(adresAdi);
    Assert.assertTrue(
        ctx.veriSetiPage().veriSetiSayfasiGoruntulendiMi(tanim.ad()),
        "Ön koşul: veri seti detay sayfası açılamadı: " + tanim.ad());
    return ctx;
  }

  /** Kaynak (önizleme) sayfası açık olarak başlayan test hazırlığı. */
  private TestContext kaynakSayfasiAcikHazirlik() {
    TestContext ctx = detaySayfasiAcikHazirlik();
    ReportManager.step("Kaynak (önizleme) sayfası açılıyor.");
    ctx.veriSetiPage().onizlemeAcma();
    Assert.assertTrue(
        ctx.kaynakPage().kaynakSayfasiGoruntulendiMi(tanim.ad()),
        "Ön koşul: kaynak sayfası açılamadı: " + tanim.ad());
    return ctx;
  }

  /** Kart ve kaynak sayfasındaki format çipleri: yayın formatları + Data API açıksa "API". */
  private List<String> beklenenFormatCipleri() {
    List<String> cipler = new ArrayList<>(tanim.yayin().formatlar());
    if (tanim.yayin().dataApiAcik()) {
      cipler.add("API");
    }
    return cipler;
  }

  // ------------------------------------------------------------------
  // Arama ve detay (UI)
  // ------------------------------------------------------------------

  /**
   * Portal aramasında veri seti kartının bulunduğunu ve kart bilgilerinin doğru olduğunu doğrular.
   */
  @Test
  public void aramadaVeriSetiKartiGorunur() {
    TestContext ctx = testHazirligi();

    ReportManager.step("Kamuya açık portalda veri seti aranıyor: " + tanim.ad());
    ctx.aramaPage().portaliAcma();
    ctx.aramaPage().veriSetiArama(tanim.ad());

    Assert.assertTrue(
        ctx.aramaPage().veriSetiSonuclardaMi(tanim.ad()),
        "Veri seti arama sonuçlarında bulunamadı: " + tanim.ad());

    ReportManager.step("Veri seti kartının bilgileri kontrol ediliyor.");
    PublicPortalSearchPage.VeriSetiKarti kart = ctx.aramaPage().veriSetiKartiOkuma(tanim.ad());
    SoftAssert soft = new SoftAssert();
    soft.assertEquals(kart.kategori(), tanim.kategori(), "Kart kategorisi");
    soft.assertEquals(kart.aciklama(), tanim.aciklama(), "Kart açıklaması");
    soft.assertEquals(
        Set.copyOf(kart.formatlar()), Set.copyOf(beklenenFormatCipleri()), "Kart formatları");
    soft.assertEquals(kart.kolonSayisi(), tanim.kolonAdlari().size(), "Kart kolon sayısı");
    soft.assertEquals(kart.satirSayisi(), portalKayitSayisi, "Kart satır sayısı");
    soft.assertAll();

    ReportManager.step("Karttan veri seti detayı açılıyor.");
    ctx.aramaPage().veriSetiAcma(tanim.ad());
    Assert.assertTrue(
        ctx.veriSetiPage().veriSetiSayfasiGoruntulendiMi(tanim.ad()),
        "Karttan veri seti detayı açılamadı.");

    ReportManager.pass("Veri seti aramada bulundu ve kart bilgileri doğru.");
  }

  /**
   * Detay sayfasındaki kategori, açıklama, kolon sayısı, sorumlu birim, lisans ve ilk yayın notunu
   * doğrular.
   */
  @Test
  public void detaySayfasiBilgileriDogrudur() {
    TestContext ctx = detaySayfasiAcikHazirlik();
    PublicPortalDataSetPage veriSeti = ctx.veriSetiPage();

    ReportManager.step("Detay bilgileri kapalı portaldaki değerlerle karşılaştırılıyor.");
    SoftAssert soft = new SoftAssert();
    soft.assertEquals(veriSeti.kategoriOkuma(), tanim.kategori(), "Kategori");
    soft.assertEquals(veriSeti.aciklamaOkuma(), tanim.aciklama(), "Açıklama");
    soft.assertEquals(veriSeti.kolonSayisiOkuma(), tanim.kolonAdlari().size(), "Kolon sayısı");
    soft.assertEquals(
        veriSeti.ekBilgileriOkuma().get("Sorumlu Birim"), tanim.sorumluBirim(), "Sorumlu Birim");
    soft.assertEquals(veriSeti.lisansOkuma(), tanim.kullanimLisansi(), "Lisans");
    soft.assertEquals(
        veriSeti.ilkYayinNotuOkuma(), tanim.yayin().yayinAciklamasi(), "İlk yayın notu");
    soft.assertAll();

    ReportManager.pass("Detay sayfası bilgileri kapalı portaldaki değerlerle aynı.");
  }

  /**
   * Detay sayfasında KVKK onaycısının yazdığı notun gösterildiğini ve yayın penceresindeki notla
   * aynı olduğunu doğrular.
   */
  @Test
  public void kvkkNotuGorunur() {
    TestContext ctx = detaySayfasiAcikHazirlik();

    ReportManager.step("Detay sayfasındaki KVKK notu kontrol ediliyor.");
    String not = ctx.veriSetiPage().kvkkNotuOkuma();
    ReportManager.info("Portaldaki KVKK notu: " + not);

    Assert.assertFalse(not.isEmpty(), "Detay sayfasında KVKK notu yok.");
    Assert.assertEquals(
            not, tanim.yayin().kvkkNotu(), "Portaldaki KVKK notu yayın penceresindekiyle aynı değil.");

    ReportManager.pass("KVKK notu detay sayfasında görünüyor: " + not);
  }

  /**
   * İndirme linklerinin yayın formatlarıyla aynı olduğunu, yayından çıkarılan formatın olmadığını
   * ve her dosyanın makinece okunabilir olduğunu doğrular (CSV başlığı, JSON maskesi, XML
   * ayrıştırma).
   */
  @Test
  public void indirmeLinkleriCalisir() {
    TestContext ctx = detaySayfasiAcikHazirlik();

    ReportManager.step("İndirme linkleri okunuyor ve yayın formatlarıyla karşılaştırılıyor.");
    Map<String, String> linkler = ctx.veriSetiPage().indirmeLinkleriniOkuma();
    Assert.assertEquals(
        Set.copyOf(linkler.keySet()),
        Set.copyOf(tanim.yayin().formatlar()),
        "İndirilebilir formatlar yayın ayarlarıyla aynı değil.");

    Assert.assertFalse(
        linkler.containsKey(HARIC_FORMAT),
        "Yayından çıkarılan " + HARIC_FORMAT + " formatı portalda indirilebiliyor.");

    ReportManager.step("Dosyalar indirilip içerikleri kontrol ediliyor: " + linkler.keySet());
    SoftAssert soft = new SoftAssert();
    linkler.forEach(
        (format, link) -> {
          ApiYanit yanit = ctx.api().dosyaIndirme(link);
          soft.assertEquals(yanit.durumKodu(), 200, format + " indirme durum kodu");
          soft.assertFalse(
              yanit.govde() == null || yanit.govde().isBlank(), format + " dosyası boş");

          if ("CSV".equals(format) && yanit.basariliMi()) {
            String baslikSatiri = yanit.govde().lines().findFirst().orElse("");
            for (String kolon : tanim.kolonAdlari()) {
              soft.assertTrue(baslikSatiri.contains(kolon), "CSV başlığında kolon yok: " + kolon);
            }
          }
          if ("JSON".equals(format) && yanit.basariliMi()) {
            jsonMaskeKontrolu(yanit.govde(), soft);
          }
          if ("XML".equals(format) && yanit.basariliMi()) {
            xmlKontrolu(yanit.govde(), soft);
          }
        });
    soft.assertAll();

    ReportManager.pass("İndirme linkleri çalışıyor: " + linkler.keySet());
  }
  /**
   * Detay sayfasındaki Paylaş düğmesinin paylaşım seçeneklerini açtığını ve her seçeneğin bu veri
   * setinin bağlantısını paylaştığını doğrular.
   */
  @Test
  public void paylasimSecenekleriGorunur() {
    TestContext ctx = detaySayfasiAcikHazirlik();

    ReportManager.step("Paylaş menüsü açılıyor.");
    ctx.veriSetiPage().paylasMenusunuAcma();
    Assert.assertTrue(ctx.veriSetiPage().paylasMenusuAcikMi(), "Paylaş menüsü açılmadı.");

    List<PublicPortalDataSetPage.PaylasimSecenegi> secenekler =
            ctx.veriSetiPage().paylasimSecenekleriniOkuma();
    ReportManager.info("Paylaşım seçenekleri: " + secenekler);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            secenekler.stream().map(PublicPortalDataSetPage.PaylasimSecenegi::ad).toList(),
            PAYLASIM_SECENEKLERI,
            "Paylaş menüsündeki seçenekler");
    String baglanti = "/dataset/" + adresAdi;
    for (PublicPortalDataSetPage.PaylasimSecenegi secenek : secenekler) {
      soft.assertTrue(
              secenek.adres().contains(baglanti),
              secenek.ad() + " seçeneği bu veri setinin bağlantısını içermiyor: " + secenek.adres());
    }
    soft.assertAll();

    ReportManager.pass("Paylaş menüsü " + secenekler.size() + " seçenekle açılıyor.");
  }

  /** Paylaş menüsündeki "Bağlantıyı kopyala"nın veri setinin bağlantısını panoya kopyaladığını doğrular. */
  @Test
  public void paylasimBaglantisiKopyalanir() {
    TestContext ctx = detaySayfasiAcikHazirlik();

    ReportManager.step("Paylaş menüsünden bağlantı kopyalanıyor.");
    ctx.veriSetiPage().paylasMenusunuAcma();
    String kopyalanan = ctx.veriSetiPage().baglantiyiKopyalama();
    ReportManager.info("Panodaki bağlantı: " + kopyalanan);

    Assert.assertTrue(
            kopyalanan.startsWith("http") && kopyalanan.endsWith("/dataset/" + adresAdi),
            "Panodaki bağlantı veri setinin bağlantısı değil: " + kopyalanan);

    ReportManager.pass("Veri setinin bağlantısı panoya kopyalandı: " + kopyalanan);
  }

  // ------------------------------------------------------------------
  // Kaynak sayfası (UI)
  // ------------------------------------------------------------------

  /** Kaynak sayfasındaki veri sözlüğü ve API alanlarının kolonlarla aynı olduğunu doğrular. */
  @Test
  public void veriSozluguVeApiBolumuDogrudur() {
    TestContext ctx = kaynakSayfasiAcikHazirlik();
    PublicPortalResourcePage kaynak = ctx.kaynakPage();

    ReportManager.step("Veri Sözlüğü sekmesi açılıyor.");
    kaynak.sekmeAcma("Veri Sözlüğü");

    ReportManager.step("Veri sözlüğü, API alanları ve formatlar kontrol ediliyor.");

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
        List.copyOf(kaynak.veriSozluguOkuma().keySet()),
        tanim.kolonAdlari(),
        "Veri sözlüğü alanları");
    soft.assertEquals(
        List.copyOf(kaynak.apiAlanlariniOkuma().keySet()), tanim.kolonAdlari(), "API alanları");
    soft.assertEquals(kaynak.apiKaynakIdOkuma(), kaynakId, "API resource_id");
    soft.assertTrue(
        kaynak.apiAdresiOkuma().endsWith("/api/3/action/datastore_search"),
        "API adresi beklenen uç nokta değil: " + kaynak.apiAdresiOkuma());
    soft.assertEquals(
        Set.copyOf(kaynak.formatlariOkuma()),
        Set.copyOf(beklenenFormatCipleri()),
        "Kaynak formatları");
    soft.assertAll();

    ReportManager.pass("Veri sözlüğü ve API bölümü kolonlarla aynı.");
  }

  /** Detay ve kaynak sayfasındaki kayıt sayılarının API'deki toplamla aynı olduğunu doğrular. */
  @Test
  public void kayitSayilariApiIleTutarlidir() {
    TestContext ctx = kaynakSayfasiAcikHazirlik();

    ReportManager.step("API'den toplam kayıt sayısı alınıyor.");
    int apiToplam = ctx.api().kayitlariGetir(kaynakId, 1).toplam();
    Assert.assertTrue(apiToplam > 0, "API'de kayıt yok.");

    ReportManager.step("Kaynak ve detay sayfasındaki kayıt sayıları okunuyor.");
    int kaynakToplam = ctx.kaynakPage().toplamKayitSayisiOkuma();

    ctx.veriSetiPage().veriSetiSayfasiniAcma(adresAdi);
    int detaySatir = ctx.veriSetiPage().satirSayisiOkuma();

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(kaynakToplam, apiToplam, "Kaynak sayfası toplam kayıt");
    soft.assertEquals(detaySatir, apiToplam, "Detay sayfası satır sayısı");
    soft.assertAll();

    ReportManager.pass("Kayıt sayıları tutarlı: " + apiToplam);
  }

  /** Detay sayfasındaki API bağlantısının veri setinin kaynak API bölümünü açtığını doğrular. */
  @Test
  public void apiBaglantisiApiBolumunuAcar() {
    TestContext ctx = detaySayfasiAcikHazirlik();

    ReportManager.step("'API ile kullanın' bağlantısına tıklanıyor.");
    ctx.veriSetiPage().apiBaglantisinaTiklama();

    Assert.assertTrue(
        ctx.kaynakPage().kaynakSayfasiGoruntulendiMi(tanim.ad()), "Kaynak sayfası açılmadı.");
    SoftAssert soft = new SoftAssert();
    soft.assertTrue(page().url().endsWith("#api"), "API bölümüne gidilmedi: " + page().url());
    soft.assertEquals(ctx.kaynakPage().apiKaynakIdOkuma(), kaynakId, "API resource_id");
    soft.assertTrue(
        ctx.kaynakPage().apiAdresiOkuma().endsWith("/api/3/action/datastore_search"),
        "API adresi beklenen uç nokta değil: " + ctx.kaynakPage().apiAdresiOkuma());
    soft.assertAll();

    ReportManager.pass("API bağlantısı veri setinin API bölümünü açıyor.");
  }

  /**
   * Önizleme tablosunun sayfalara bölündüğünü, sayfa sayısının kayıt sayısıyla tutarlı olduğunu ve
   * ikinci sayfanın sonraki kayıtları gösterdiğini doğrular.
   */
  @Test
  public void onizlemeSayfalamaCalisir() {
    TestContext ctx = kaynakSayfasiAcikHazirlik();
    PublicPortalResourcePage kaynak = ctx.kaynakPage();

    int sayfaBoyu = kaynak.onizlemeSatirSayisi();
    int sonSayfa = kaynak.onizlemeSonSayfaNo();
    ReportManager.info(
        "Önizleme | Sayfa boyu: "
            + sayfaBoyu
            + " | Son sayfa: "
            + sonSayfa
            + " | Toplam kayıt: "
            + portalKayitSayisi);
    Assert.assertTrue(
        sayfaBoyu > 0 && sayfaBoyu < portalKayitSayisi,
        "Ön koşul: kayıtlar tek sayfaya sığıyor ya da tablo boş (sayfa boyu " + sayfaBoyu + ").");

    ReportManager.step("Önizlemede 2. sayfaya geçiliyor.");
    kaynak.onizlemeSayfasinaGecme(2);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
        sonSayfa,
        (portalKayitSayisi + sayfaBoyu - 1) / sayfaBoyu,
        "Sayfa sayısı kayıt sayısıyla tutarlı değil.");
    soft.assertEquals(
        kaynak.onizlemeIlkSatirNo(),
        String.valueOf(sayfaBoyu + 1),
        "2. sayfa sonraki kayıtlarla başlamıyor.");
    soft.assertAll();

    ReportManager.pass("Önizleme " + sonSayfa + " sayfaya bölünüyor ve sayfa geçişi çalışıyor.");
  }

  // ------------------------------------------------------------------
  // API
  // ------------------------------------------------------------------

  /** package_show yanıtındaki başlık, açıklama, lisans ve kategorinin doğru olduğunu doğrular. */
  @ApiTesti
  @Test
  public void apiPaketBilgileriDogrudur() {
    PublicPortalApi api = PublicPortalApi.portaldan();

    ReportManager.step("API: package_show isteği gönderiliyor.");
    ApiYanit yanit = api.paketGetir(adresAdi);
    Assert.assertTrue(
        PublicPortalApi.apiBasariliMi(yanit),
        "package_show başarısız | Durum: " + yanit.durumKodu() + " | " + yanit.kisaGovde());

    ReportManager.step("Paket bilgileri kapalı portaldaki değerlerle karşılaştırılıyor.");
    SoftAssert soft = new SoftAssert();
    soft.assertEquals(yanit.alan("/result/title").asText(), tanim.ad(), "title");
    soft.assertEquals(yanit.alan("/result/notes").asText(), tanim.aciklama(), "notes");
    soft.assertEquals(
        yanit.alan("/result/license_title").asText(), tanim.kullanimLisansi(), "license_title");
    soft.assertEquals(
        yanit.alan("/result/groups/0/title").asText(), tanim.kategori(), "groups[0].title");
    soft.assertAll();

    ReportManager.pass("API paket bilgileri doğru.");
  }

  /** API'deki kayıtlarda maskelenen kolonların bütün değerlerinin maskeli olduğunu doğrular. */
  @ApiTesti
  @Test
  public void apiKayitlariMaskelidir() {
    PublicPortalApi api = PublicPortalApi.portaldan();

    ReportManager.step("API: datastore_search ile bütün kayıtlar alınıyor.");
    DatastoreSonuc sonuc = api.kayitlariGetir(kaynakId, portalKayitSayisi);
    Assert.assertEquals(
        sonuc.alanAdlari(), tanim.kolonAdlari(), "API alanları kolonlarla aynı değil.");

    ReportManager.step("Maskelenen kolonların değerleri kontrol ediliyor.");
    SoftAssert soft = new SoftAssert();
    for (String kolon : tanim.maskelenenKolonlar()) {
      List<String> acikDegerler =
          sonuc.degerler(kolon).stream()
              .filter(deger -> deger == null || !deger.contains("*"))
              .toList();
      soft.assertTrue(
          acikDegerler.isEmpty(), kolon + " kolonunda maskelenmemiş değer var: " + acikDegerler);
    }
    soft.assertAll();

    ReportManager.pass("Maskeli kolonların bütün değerleri maskeli: " + tanim.maskelenenKolonlar());
  }

  /** Kapalı portal önizlemesindeki kayıtların API kayıtları arasında bulunduğunu doğrular. */
  @ApiTesti
  @Test
  public void apiKayitlariOnizlemeIleAynidir() {
    PublicPortalApi api = PublicPortalApi.portaldan();

    ReportManager.step("API: datastore_search ile bütün kayıtlar alınıyor.");
    List<Map<String, String>> onizleme = tanim.onizlemeKayitlari();
    Assert.assertFalse(onizleme.isEmpty(), "Ön koşul: kapalı portal önizlemesi okunamadı.");

    DatastoreSonuc sonuc = api.kayitlariGetir(kaynakId, portalKayitSayisi);
    ReportManager.info(
        "API kayıtları | Toplam: " + sonuc.toplam() + " | Alınan: " + sonuc.kayitlar().size());

    // Önizleme ile API'nin sıralaması farklı; her önizleme satırı API kayıtları içinde aranır.
    // Eşleşen kayıt listeden çıkarılır, böylece tekrar eden satırlar da doğru sayılır.
    List<Map<String, String>> apiSatirlari =
        new ArrayList<>(sonuc.kayitlar().stream().map(this::maskesizKolonlar).toList());
    List<Map<String, String>> tumApiSatirlari = List.copyOf(apiSatirlari);

    ReportManager.step("Kapalı portal önizlemesindeki kayıtlar API kayıtlarında aranıyor.");
    List<String> farklar = new ArrayList<>();
    for (Map<String, String> satir : onizleme) {
      Map<String, String> beklenen = maskesizKolonlar(satir);
      if (!apiSatirlari.remove(beklenen)) {
        farklar.add(enYakinKayitFarki(beklenen, tumApiSatirlari));
      }
    }

    Assert.assertTrue(
        farklar.isEmpty(),
        farklar.size()
            + " önizleme satırı API'de yok. En yakın API kaydıyla farklı kolonlar: "
            + farklar.subList(0, Math.min(3, farklar.size())));

    ReportManager.pass("Önizlemedeki " + onizleme.size() + " kaydın tamamı API'de var.");
  }

  /**
   * datastore_search'te limit, offset, sıralama ve filtre parametrelerinin uygulandığını doğrular.
   */
  @ApiTesti
  @Test
  public void apiSorguParametreleriCalisir() throws JsonProcessingException {
    PublicPortalApi api = PublicPortalApi.portaldan();

    ReportManager.step("Karşılaştırma için bütün kayıtlar _id sırasıyla alınıyor.");
    List<JsonNode> tumu =
        kayitlar(sorgula(api, Map.of("limit", portalKayitSayisi, "sort", "_id asc")));
    List<Integer> tumIdler = tumu.stream().map(kayit -> kayit.path("_id").asInt()).toList();
    Assert.assertEquals(tumu.size(), portalKayitSayisi, "Ön koşul: bütün kayıtlar alınamadı.");

    SoftAssert soft = new SoftAssert();

    ReportManager.step("limit=5");
    ApiYanit limitli = sorgula(api, Map.of("limit", 5, "sort", "_id asc"));
    soft.assertEquals(kayitlar(limitli).size(), 5, "limit=5 kayıt sayısı");
    soft.assertEquals(
        limitli.alan("/result/total").asInt(), portalKayitSayisi, "limit toplamı değiştirmemeli");

    ReportManager.step("offset=5, limit=5");
    soft.assertEquals(
        idler(sorgula(api, Map.of("limit", 5, "offset", 5, "sort", "_id asc"))),
        tumIdler.subList(5, 10),
        "offset=5 sonraki 5 kaydı getirmedi.");

    ReportManager.step("sort=_id desc");
    List<Integer> sonBes = new ArrayList<>(tumIdler.subList(tumIdler.size() - 5, tumIdler.size()));
    Collections.reverse(sonBes);
    soft.assertEquals(
        idler(sorgula(api, Map.of("limit", 5, "sort", "_id desc"))),
        sonBes,
        "Azalan sıralama son kayıtlarla başlamadı.");

    // Filtre için ilk kaydın maskesiz ve dolu ilk kolonu kullanılır.
    JsonNode ilkKayit = tumu.get(0);
    String kolon =
        tanim.kolonAdlari().stream()
            .filter(ad -> !tanim.maskelenenKolonlar().contains(ad))
            .filter(ad -> !ilkKayit.path(ad).isNull() && !ilkKayit.path(ad).asText().isBlank())
            .findFirst()
            .orElseThrow(() -> new AssertionError("Filtre için dolu kolon bulunamadı."));
    String deger = ilkKayit.path(kolon).asText();
    long beklenen = tumu.stream().filter(kayit -> deger.equals(kayit.path(kolon).asText())).count();

    ReportManager.step("filters={" + kolon + ": " + deger + "} | Beklenen: " + beklenen);
    String filtre = new ObjectMapper().writeValueAsString(Map.of(kolon, deger));
    ApiYanit filtreli = sorgula(api, Map.of("limit", portalKayitSayisi, "filters", filtre));
    soft.assertEquals(filtreli.alan("/result/total").asLong(), beklenen, "Filtre toplamı");
    soft.assertTrue(
        kayitlar(filtreli).stream().allMatch(kayit -> deger.equals(kayit.path(kolon).asText())),
        "Filtre sonucunda başka değer taşıyan kayıt var.");
    soft.assertAll();

    ReportManager.pass("limit, offset, sort ve filters parametreleri uygulanıyor.");
  }

  /** offset/limit ile sayfa sayfa alınan kayıtların eksiksiz ve tekrarsız olduğunu doğrular. */
  @ApiTesti
  @Test
  public void apiSayfalamaEksiksizdir() {
    PublicPortalApi api = PublicPortalApi.portaldan();

    ReportManager.step("Kayıtlar " + SAYFA_BOYU + "'şer alınıyor.");
    Set<Integer> idler = new LinkedHashSet<>();
    int tekrar = 0;
    int istek = 0;
    for (int offset = 0; offset < portalKayitSayisi; offset += SAYFA_BOYU) {
      istek++;
      for (int id :
          idler(sorgula(api, Map.of("limit", SAYFA_BOYU, "offset", offset, "sort", "_id asc")))) {
        if (!idler.add(id)) {
          tekrar++;
        }
      }
    }
    ReportManager.info(istek + " istekte " + idler.size() + " kayıt alındı.");

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
        idler.size(), portalKayitSayisi, "Sayfalarla alınan kayıt sayısı (veri kaybı)");
    soft.assertEquals(tekrar, 0, "Sayfalar arasında tekrar eden kayıt sayısı");
    soft.assertTrue(
        kayitlar(sorgula(api, Map.of("limit", SAYFA_BOYU, "offset", portalKayitSayisi))).isEmpty(),
        "Son kayıttan sonraki sayfa boş değil.");
    soft.assertAll();

    ReportManager.pass(
        "Sayfalama eksiksiz ve tekrarsız: " + idler.size() + " kayıt, " + istek + " istek.");
  }

  /** limit verilmediğinde varsayılan limitin (100) uygulandığını doğrular. */
  @ApiTesti
  @Test
  public void apiVarsayilanLimitUygulanir() {
    PublicPortalApi api = PublicPortalApi.portaldan();

    ReportManager.step("limit parametresi olmadan istek gönderiliyor.");
    ApiYanit yanit = api.datastoreSorgula(Map.of("resource_id", kaynakId));
    Assert.assertTrue(PublicPortalApi.apiBasariliMi(yanit), "datastore_search başarısız.");

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
        kayitlar(yanit).size(),
        Math.min(VARSAYILAN_LIMIT, portalKayitSayisi),
        "Dönen kayıt sayısı");
    soft.assertEquals(yanit.alan("/result/total").asInt(), portalKayitSayisi, "Toplam kayıt");
    soft.assertAll();

    ReportManager.pass("Varsayılan limit uygulanıyor: " + kayitlar(yanit).size() + " kayıt.");
  }

  /**
   * API'nin yazma işlemlerini (güncelleme, silme, paket güncelleme) reddettiğini ve kayıtların
   * değişmediğini doğrular. Denemeler kabul edilse bile veriyi bozmayacak şekilde seçilmiştir.
   */
  @ApiTesti
  @Test
  public void apiYazmaIslemleriReddedilir() {
    PublicPortalApi api = PublicPortalApi.portaldan();

    Map<String, Object> denemeler = new LinkedHashMap<>();
    denemeler.put(
        "datastore_upsert",
        Map.of("resource_id", kaynakId, "method", "update", "records", List.of(Map.of("_id", -1))));
    denemeler.put(
        "datastore_delete", Map.of("resource_id", kaynakId, "filters", Map.of("_id", -1)));
    denemeler.put("package_patch", Map.of("id", adresAdi, "notes", tanim.aciklama()));

    SoftAssert soft = new SoftAssert();
    denemeler.forEach(
        (action, govde) -> {
          ReportManager.step("Yazma denemesi: " + action);
          ApiYanit yanit = api.actionPost(action, govde);
          ReportManager.info(action + " | Durum: " + yanit.durumKodu() + " | " + yanit.kisaGovde());
          soft.assertEquals(yanit.durumKodu(), 403, action + " HTTP durum kodu");
          soft.assertEquals(
              yanit.alan("/error/code").asText(),
              "OPEN_DATA.PORTAL.ACCESS_DENIED",
              action + " hata kodu (yetki reddi bekleniyordu)");
        });

    soft.assertEquals(
        api.kayitlariGetir(kaynakId, 1).toplam(),
        portalKayitSayisi,
        "Yazma denemelerinden sonra kayıt sayısı değişti.");
    soft.assertAll();

    ReportManager.pass("API yazma işlemlerini reddediyor; yalnız okuma destekleniyor.");
  }

  /** Ortak kaynağa datastore_search; başarısızsa test durur. */
  private ApiYanit sorgula(PublicPortalApi api, Map<String, ?> parametreler) {
    Map<String, Object> tum = new LinkedHashMap<>(parametreler);
    tum.put("resource_id", kaynakId);
    ApiYanit yanit = api.datastoreSorgula(tum);
    Assert.assertTrue(
        PublicPortalApi.apiBasariliMi(yanit),
        "datastore_search başarısız | " + parametreler + " | " + yanit.kisaGovde());
    return yanit;
  }

  /** Yanıttaki kayıtlar. */
  private static List<JsonNode> kayitlar(ApiYanit yanit) {
    List<JsonNode> liste = new ArrayList<>();
    yanit.alan("/result/records").forEach(liste::add);
    return liste;
  }

  /** Yanıttaki kayıtların _id değerleri (sırayla). */
  private static List<Integer> idler(ApiYanit yanit) {
    return kayitlar(yanit).stream().map(kayit -> kayit.path("_id").asInt()).toList();
  }

  /**
   * Satıra en çok kolonu tutan API kaydını bulur ve farklı kolonları "kolon: önizleme | api" olarak
   * döndürür. Eşleşmeyen satırın sebebini (biçim farkı, eksik kayıt) görmek içindir.
   */
  private static String enYakinKayitFarki(
      Map<String, String> satir, List<Map<String, String>> apiKayitlari) {

    Map<String, String> enYakin = null;
    int enCokAyni = -1;
    for (Map<String, String> kayit : apiKayitlari) {
      int ayni = 0;
      for (Map.Entry<String, String> kolon : satir.entrySet()) {
        if (Objects.equals(kolon.getValue(), kayit.get(kolon.getKey()))) {
          ayni++;
        }
      }
      if (ayni > enCokAyni) {
        enCokAyni = ayni;
        enYakin = kayit;
      }
    }
    if (enYakin == null) {
      return "API'de hiç kayıt yok";
    }

    List<String> farkliKolonlar = new ArrayList<>();
    for (Map.Entry<String, String> kolon : satir.entrySet()) {
      String apiDegeri = enYakin.get(kolon.getKey());
      if (!Objects.equals(kolon.getValue(), apiDegeri)) {
        farkliKolonlar.add(
            kolon.getKey() + ": \"" + kolon.getValue() + "\" | \"" + apiDegeri + "\"");
      }
    }
    return farkliKolonlar.toString();
  }

  /** Satırın yalnızca maskesiz, yayına dahil kolonları (karşılaştırma için). */
  private Map<String, String> maskesizKolonlar(Map<String, String> satir) {
    Map<String, String> sonuc = new LinkedHashMap<>();
    for (String kolon : tanim.kolonAdlari()) {
      if (!tanim.maskelenenKolonlar().contains(kolon)) {
        // Tarihler saniyeye kadar karşılaştırılır: API "T" ile ve küsuratsız verebiliyor.
        sonuc.put(
            kolon,
            Objects.requireNonNullElse(satir.get(kolon), "")
                .replaceFirst(
                    "^(\\d{4}-\\d{2}-\\d{2})[T ](\\d{2}:\\d{2}:\\d{2})(\\.\\d+)?", "$1 $2"));
      }
    }
    return sonuc;
  }

  /**
   * JSON indirme dosyasında maskelenen kolonların bütün değerlerinin maskeli olduğunu kontrol eder.
   */
  private void jsonMaskeKontrolu(String govde, SoftAssert soft) {
    JsonNode dosya;
    try {
      dosya = new ObjectMapper().readTree(govde);
    } catch (JsonProcessingException e) {
      soft.fail("JSON dosyası okunamadı: " + e.getMessage());
      return;
    }

    // Kayıtlar dizi olarak gelir; kolonun sırası "fields" listesinden bulunur.
    List<String> alanlar = new ArrayList<>();
    dosya.path("fields").forEach(alan -> alanlar.add(alan.path("id").asText()));

    for (String kolon : tanim.maskelenenKolonlar()) {
      int sira = alanlar.indexOf(kolon);
      if (sira < 0) {
        soft.fail("JSON dosyasında kolon yok: " + kolon);
        continue;
      }
      long acikDeger = 0;
      for (JsonNode kayit : dosya.path("records")) {
        JsonNode deger = kayit.get(sira);
        if (deger == null || deger.isNull() || !deger.asText().contains("*")) {
          acikDeger++;
        }
      }
      soft.assertEquals(acikDeger, 0L, "JSON dosyasında maskelenmemiş " + kolon + " değeri sayısı");
    }
  }

  /**
   * XML indirme dosyasının makinece okunabilir (geçerli biçimde) olduğunu ve kök elemanın altındaki
   * satır sayısının portaldaki kayıt sayısıyla aynı olduğunu kontrol eder.
   */
  private void xmlKontrolu(String govde, SoftAssert soft) {
    Element kok;
    try {
      DocumentBuilderFactory fabrika = DocumentBuilderFactory.newInstance();
      // Dışarıdan gelen dosya: DTD ve dış varlıklar kapatılır (XXE koruması).
      fabrika.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      fabrika.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
      fabrika.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      kok =
          fabrika
              .newDocumentBuilder()
              .parse(new ByteArrayInputStream(govde.getBytes(StandardCharsets.UTF_8)))
              .getDocumentElement();
    } catch (Exception e) {
      soft.fail("XML dosyası ayrıştırılamadı: " + e.getMessage());
      return;
    }

    int satir = 0;
    for (Node dugum = kok.getFirstChild(); dugum != null; dugum = dugum.getNextSibling()) {
      if (dugum.getNodeType() == Node.ELEMENT_NODE) {
        satir++;
      }
    }
    ReportManager.info("XML kök: <" + kok.getTagName() + "> | Satır: " + satir);
    soft.assertEquals(satir, portalKayitSayisi, "XML dosyasındaki satır sayısı");
  }
}
