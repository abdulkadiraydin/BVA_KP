package com.bvakp.automation.tests.openData;

import com.bvakp.automation.api.publicportal.DatastoreSonuc;
import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.base.ApiTesti;
import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.config.TestDataConfig;
import com.bvakp.automation.core.playwright.PlaywrightManager;
import com.bvakp.automation.flows.avpFlows.OpenDataCreateFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataPublishFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataSetupFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataUpdateCalendarFlow;
import com.bvakp.automation.model.GuncellemePlani;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.pages.openData.OpenDataUpdateCalendarPage;
import com.bvakp.automation.reporting.ReportManager;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Güncelleme Takvimi sekmesi testleri.
 *
 * <p>Bütün testler, @BeforeClass'ta bir kez hazırlanan ortak veri setini kullanır (yayında ve bir
 * kez manuel güncellenmiş, v2). Manuel güncellemenin geçmişe, plana ve detay ekranına yansıması bu
 * veri üzerinden doğrulanır.
 *
 * <p>Testler ortak veri setini yalnızca okur; bu sayede paralel çalışabilirler. Bu sınıfa veriyi
 * değiştiren bir test eklenecekse kendi veri setini oluşturmalıdır.
 */
public class OpenDataUpdateCalendarTest extends AvpBaseTest {

  /** Türkçe biçimli tam sayı: "42", "1.234", "174.579". */
  private static final String SAYI_DESENI = "\\d{1,3}(\\.\\d{3})*";

  /** Dönem seçicideki dönemler, kısadan uzuna. */
  private static final List<String> DONEMLER = List.of("7d", "30d", "90d", "1y");

  /** Portal verisinin hazır olması için en fazla beklenecek süre. */
  private static final int PORTAL_BEKLEME_SN = 240;

  /** Periyodik plan testinde girilen güncelleme planı. */
  private static final GuncellemePlani PERIYODIK_PLAN = new GuncellemePlani("2", "Hafta");

  /** Plan düzenleme testinde periyodik planın değiştirileceği yeni plan. */
  private static final GuncellemePlani DUZENLENEN_PLAN = new GuncellemePlani("3", "Ay");

  /** Plan tablosundaki Sonraki Çalışma biçimi: "21.12.2026 03:00". */
  private static final DateTimeFormatter PLAN_TARIH_SAAT =
          DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

  /** Zamanlanmış güncellemelerin çalıştığı saat. */
  private static final LocalTime PLAN_CALISMA_SAATI = LocalTime.of(3, 0);

  /** Henüz hiç güncellenmemiş veri setinin plan tablosundaki durumu. */
  private static final String HENUZ_GUNCELLENMEDI = "Henüz güncellenmedi";

  private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

  private static final Locale TR = Locale.forLanguageTag("tr");

  /** Plan tablosunun Sıklık filtresi seçenekleri ve süzülen satırların sıklık metni deseni. */
  private static final Map<String, Pattern> SIKLIK_FILTRELERI =
          new LinkedHashMap<>(
                  Map.of(
                          "Günlük", Pattern.compile("gün"),
                          "Haftalık", Pattern.compile("hafta"),
                          "Aylık", Pattern.compile("(^|\\s)ay(da)?(\\s|$)")));

  /**
   * Takvim gün etiketi: "14 Ekim 2026: 0 planlı, 2 başarılı, 0 portala aktarılamadı, 0 başarısız".
   */
  private static final Pattern GUN_ETIKETI =
          Pattern.compile(
                  "^(\\d+) \\S+ \\d{4}: (\\d+) planlı, (\\d+) başarılı, (\\d+) portala aktarılamadı, "
                          + "(\\d+) başarısız");

  /** Zamanlanmış güncellemenin İşlem Geçmişindeki tetikleyici adı. */
  private static final String OTOMATIK = "Otomatik";

  /** Takvimde geçmişe en fazla kaç ay gidileceği. */
  private static final int GECMIS_AY_SINIRI = 24;

  /**
   * @BeforeClass'ta yazılır, testler yalnızca okur. Yayında ve bir kez manuel güncellenmiş (v2).
   */
  private String hazirVeriSeti;

  /**
   * Ortak veri setinin kamuya açık portaldaki (API) toplam kayıt sayısı; @BeforeClass'ta okunur.
   */
  private int portalKayitSayisi;

  /** Ortak veri setinin güncelleme sonrası portaldaki DataStore kaynağı; @BeforeClass'ta okunur. */
  private String portalKaynakId;

  /** Ortak veri setinin manuel güncellemesinin tamamlandığı an; @BeforeClass'ta yazılır. */
  private LocalDateTime guncellemeAni;

  /** Tek bir testin kullandığı takvim, yayın ve hazırlık nesneleri. */
  private record TestContext(
          OpenDataUpdateCalendarPage calendarPage,
          OpenDataUpdateCalendarFlow calendarFlow,
          OpenDataPublishPage publishPage,
          OpenDataPublishFlow publishFlow,
          OpenDataSetupFlow setupFlow) {}

  // ------------------------------------------------------------------
  // Hazırlık
  // ------------------------------------------------------------------

  /** Oturumu açar, Açık Veri Portalına geçer ve test nesnelerini döndürür. */
  private TestContext nesneleriOlusturma() {

    avpOturumuHazirlama(PortalRol.HAZIRLAYAN);
    new OpenDataPage(page()).acikVeriPortalinaGitme();

    OpenDataPublishPage publishPage = new OpenDataPublishPage(page());
    OpenDataPublishFlow publishFlow = new OpenDataPublishFlow(publishPage);
    OpenDataUpdateCalendarPage calendarPage = new OpenDataUpdateCalendarPage(page());

    return new TestContext(
            calendarPage,
            new OpenDataUpdateCalendarFlow(calendarPage),
            publishPage,
            publishFlow,
            new OpenDataSetupFlow(new OpenDataCreateFlow(page()), publishPage, publishFlow));
  }

  /** Takvim sekmesi açık olarak başlayan test hazırlığı. */
  private TestContext testHazirligi() {
    TestContext ctx = nesneleriOlusturma();
    ReportManager.step("Güncelleme Takvimi sekmesi açılıyor.");
    ctx.calendarPage().takvimSekmesineGecme();
    return ctx;
  }

  /**
   * Ortak veri seti: oluştur, yayınla, bir kez manuel güncelle (v2). Sınıftaki testlerden önce bir
   * kez çalışır. BaseTest'in her test öncesi oturumu bu aşamada henüz açılmadığı için kendi
   * Playwright oturumunu açıp kapatır.
   */
  @BeforeClass
  public void ortakVeriSetiHazirlama() {

    PlaywrightManager.initialize(authStateKullan());
    boolean basarili = false;

    try {
      TestContext ctx = nesneleriOlusturma();

      hazirVeriSeti = ctx.setupFlow().yayindaVeriSetiOlusturma("otomasyon_takvim_ortak");

      ctx.publishFlow().manuelGuncellemeBaslatma(hazirVeriSeti);

      // Salt okunur testler, güncelleme tamamen bitmiş haliyle çalışsın.
      Assert.assertTrue(
              ctx.calendarPage().gecmisteSonucaUlastiMi(hazirVeriSeti, "Başarılı"),
              "Ön koşul: manuel güncelleme geçmişte Başarılı olmadı.");
      guncellemeAni = LocalDateTime.now(ISTANBUL);

      // Takvimdeki kayıt sayıları portaldaki gerçek kayıt sayısıyla karşılaştırılır.
      PublicPortalApi api = PublicPortalApi.portaldan();
      JsonNode paket = api.paketHazirOlanaKadarBekleme(hazirVeriSeti, PORTAL_BEKLEME_SN);
      portalKaynakId = PublicPortalApi.datastoreKaynakId(paket).orElseThrow();
      portalKayitSayisi = portalKayitSayisiniBekleme(api, portalKaynakId);

      ReportManager.info(
              "Ortak veri seti hazır: "
                      + hazirVeriSeti
                      + " | Portal kayıt sayısı: "
                      + portalKayitSayisi);
      basarili = true;

    } finally {
      // Hazırlık patlarsa trace/video saklansın diye statü HATALI olarak verilir.
      PlaywrightManager.close("ortakVeriSetiHazirlama", basarili ? "HAZIRLIK" : "HATALI");
    }
  }

  /**
   * Portaldaki kayıt sayısını döndürür. Manuel güncellemeden sonra portal veriyi yeniden yüklerken
   * toplam bir süre 0 görünür; bu yüzden sayı dolana kadar 5 saniyede bir tekrar sorulur.
   */
  private static int portalKayitSayisiniBekleme(PublicPortalApi api, String kaynakId) {
    try {
      return Awaitility.await("Portal kayıtları")
              .atMost(Duration.ofSeconds(PORTAL_BEKLEME_SN))
              .pollDelay(Duration.ZERO)
              .pollInterval(Duration.ofSeconds(5))
              .until(() -> api.kayitlariGetir(kaynakId, 1).toplam(), toplam -> toplam > 0);
    } catch (ConditionTimeoutException e) {
      throw new AssertionError(
              "Ön koşul: portalda kayıtlar " + PORTAL_BEKLEME_SN + " sn içinde yüklenmedi.", e);
    }
  }

  // ------------------------------------------------------------------
  // Sayfa genel yapısı
  // ------------------------------------------------------------------

  /** Güncelleme Takvimi sekmesinin açıldığını ve seçili olduğunu doğrular. */
  @Test
  public void sekmeGoruntuleme() {
    TestContext ctx = testHazirligi();

    ReportManager.step("Sekmenin seçili olduğu kontrol ediliyor.");
    Assert.assertTrue(
            ctx.calendarPage().sekmeSeciliMi(), "Güncelleme Takvimi sekmesi seçili değil.");

    ReportManager.pass("Güncelleme Takvimi sekmesi görüntülendi.");
  }

  /**
   * Dönem seçicide her seçimin seçili olduğunu ve verileri değiştirdiğini doğrular: dönem uzadıkça
   * Başarılı Güncelleme sayısı azalamaz; son 7 günde bugünkü güncelleme olduğu için en az 1
   * olmalıdır. Önümüzdeki 7 Gün kartı ise dönemden bağımsızdır, her dönemde aynı kalır.
   */
  @Test
  public void donemSeciciCalisir() {
    TestContext ctx = testHazirligi();

    Assert.assertTrue(ctx.calendarPage().donemSeciliMi("30d"), "Varsayılan dönem 30 gün değil.");

    List<Integer> basarililar = new ArrayList<>();
    List<Integer> onumuzdekiYediGun = new ArrayList<>();

    for (String donem : DONEMLER) {
      ctx.calendarFlow().donemSecme(donem);

      Assert.assertTrue(ctx.calendarPage().donemSeciliMi(donem), donem + " seçili değil.");

      Assert.assertTrue(
              ctx.calendarPage().ozetKartiSayisalMi("Başarılı Güncelleme"),
              donem + ": Başarılı Güncelleme sayısal değil.");
      basarililar.add(ctx.calendarPage().ozetKartiSayisiAlma("Başarılı Güncelleme"));
      onumuzdekiYediGun.add(ctx.calendarPage().ozetKartiSayisiAlma("Önümüzdeki 7 Gün"));
    }

    ReportManager.info("Başarılı Güncelleme (7g, 30g, 90g, 1y): " + basarililar);
    ReportManager.info("Önümüzdeki 7 Gün (7g, 30g, 90g, 1y): " + onumuzdekiYediGun);
    Assert.assertEquals(
            Set.copyOf(onumuzdekiYediGun).size(),
            1,
            "Önümüzdeki 7 Gün kartı dönem değişince değişti: " + onumuzdekiYediGun);

    Assert.assertTrue(basarililar.get(0) >= 1, "Son 7 günde başarılı güncelleme görünmüyor.");
    for (int i = 1; i < basarililar.size(); i++) {
      Assert.assertTrue(
              basarililar.get(i) >= basarililar.get(i - 1),
              "Dönem uzadığı halde Başarılı Güncelleme azaldı: " + basarililar);
    }

    ReportManager.pass("Dönem seçici doğru çalışıyor: " + basarililar);
  }

  /** Özet kartlarının sayısal değerlerle, Ortalama Süre kartının dolu görüntülendiğini doğrular. */
  @Test
  public void ozetKartlariGoruntulenir() {
    TestContext ctx = testHazirligi();

    ReportManager.step("Özet kartları kontrol ediliyor.");
    for (String baslik :
            new String[] {"Başarılı Güncelleme", "Başarısız Güncelleme", "Önümüzdeki 7 Gün"}) {
      Assert.assertTrue(
              ctx.calendarPage().ozetKartiSayisalMi(baslik), baslik + " kartı sayısal değil.");
    }
    Assert.assertTrue(
            ctx.calendarPage().ozetKartiDoluMu("Ortalama Süre"), "Ortalama Süre kartı boş.");

    ReportManager.pass("Özet kartları doğru görüntüleniyor.");
  }

  /** Başarılı Güncelleme kartının bugünkü manuel güncellemeyi saydığını (en az 1) doğrular. */
  @Test
  public void ozetKartiBugunuIcerir() {
    TestContext ctx = testHazirligi();

    ReportManager.step("Başarılı Güncelleme kartı kontrol ediliyor.");
    Assert.assertTrue(
            ctx.calendarPage().ozetKartiSayisalMi("Başarılı Güncelleme"),
            "Başarılı Güncelleme kartı sayısal değil.");
    Assert.assertTrue(
            ctx.calendarPage().ozetKartiSayisiAlma("Başarılı Güncelleme") >= 1,
            "Başarılı Güncelleme kartı bugünkü güncellemeyi saymıyor.");

    ReportManager.pass("Özet kartı bugünkü güncellemeyi içeriyor.");
  }

  // ------------------------------------------------------------------
  // Takvim
  // ------------------------------------------------------------------

  /** Takvimde bugünün başarılı güncelleme ile işaretlendiğini doğrular. */
  @Test
  public void takvimBugunuBasariliGosterir() {
    TestContext ctx = testHazirligi();

    int bugun = LocalDate.now(ISTANBUL).getDayOfMonth();

    ReportManager.step("Takvimde bugünün (" + bugun + ") durumu kontrol ediliyor.");
    Assert.assertTrue(
            ctx.calendarPage().gunBasariliMi(bugun),
            "Takvimde bugün (" + bugun + ") başarılı güncelleme ile işaretli değil.");

    ReportManager.pass("Takvim bugünü başarılı güncelleme ile gösteriyor.");
  }

  /** Seçili günün listesinde ortak veri setinin güncelleme kaydının göründüğünü doğrular. */
  @Test
  public void gunListesindeKayitGorunur() {
    TestContext ctx = testHazirligi();

    ReportManager.step("Seçili günün listesinde kayıt aranıyor: " + hazirVeriSeti);
    Assert.assertTrue(
            ctx.calendarPage().gunDetayindaKayitVarMi(hazirVeriSeti),
            "Seçili günün listesinde güncelleme kaydı yok: " + hazirVeriSeti);

    ReportManager.pass("Seçili günün listesinde güncelleme kaydı görünüyor.");
  }

  /**
   * Güncelleme Planı tablosunun sıklığa göre filtrelendiğini doğrular: Günlük, Haftalık ve Aylık
   * filtreleri sırayla uygulanır; her birinde tabloda yalnız o sıklıktaki planlar kalır. Ortamda o
   * sıklıkta plan yoksa tablo boş kalır; en az bir filtrenin sonuç getirmesi beklenir.
   */
  @Test
  public void planSiklikFiltresiCalisir() {
    TestContext ctx = testHazirligi();
    OpenDataUpdateCalendarPage takvim = ctx.calendarPage();

    SoftAssert soft = new SoftAssert();
    int toplam = 0;
    for (var filtre : SIKLIK_FILTRELERI.entrySet()) {
      ReportManager.step("Sıklık filtresi uygulanıyor: " + filtre.getKey());
      takvim.planSiklikFiltresiDegistirme(filtre.getKey());
      List<String> sikliklar = takvim.planSikliklariniOkuma(filtre.getValue());
      ReportManager.info(filtre.getKey() + " | " + sikliklar.size() + " plan | " + sikliklar);
      if (sikliklar.isEmpty()) {
        ReportManager.warn(filtre.getKey() + " filtresinde plan yok; bu sıklık kontrol edilmedi.");
      }
      soft.assertTrue(
              sikliklar.stream().allMatch(s -> filtre.getValue().matcher(s).find()),
              filtre.getKey() + " filtresinde başka sıklıkta plan var: " + sikliklar);
      toplam += sikliklar.size();
      takvim.planSiklikFiltresiDegistirme(filtre.getKey());
    }
    soft.assertTrue(toplam > 0, "Hiçbir sıklık filtresi sonuç getirmedi.");
    soft.assertAll();

    ReportManager.pass("Güncelleme planı sıklığa göre filtreleniyor.");
  }

  /**
   * Takvimde geçmiş güncelleme kayıtlarının durumlarıyla görüntülendiğini doğrular: bu aydan geriye
   * doğru, kendi gününde kaydı olan ay kalmayana kadar (canlıya alma öncesi) gidilir. Geçmiş
   * günlerde en az bir tamamlanmış güncelleme bulunmalı ve her kayıtlı gün planlı, başarılı,
   * portala aktarılamadı ve başarısız sayılarıyla gösterilmelidir.
   */
  @Test
  public void takvimdeGecmisKayitlarGorunur() {
    TestContext ctx = testHazirligi();
    OpenDataUpdateCalendarPage takvim = ctx.calendarPage();
    DateTimeFormatter ayBicimi = DateTimeFormatter.ofPattern("MMMM yyyy", TR);
    LocalDate bugun = LocalDate.now(ISTANBUL);
    YearMonth ay = YearMonth.from(bugun);

    SoftAssert soft = new SoftAssert();
    List<String> gecmisKayitlar = new ArrayList<>();
    String ilkKayitliAy = null;
    for (int adim = 0; adim < GECMIS_AY_SINIRI; adim++) {
      String ayAdi = ay.format(ayBicimi);
      List<String> etiketler =
              takvim.takvimGunEtiketleriniOkuma().stream().filter(e -> e.contains(ayAdi)).toList();
      ReportManager.info(ayAdi + " | Kayıtlı gün: " + etiketler.size());
      if (etiketler.isEmpty() && adim > 0) {
        break;
      }
      for (String etiket : etiketler) {
        Matcher m = GUN_ETIKETI.matcher(etiket);
        soft.assertTrue(m.find(), "Gün etiketinde durum sayıları yok: " + etiket);
        if (m.find(0)
                && ay.atDay(Integer.parseInt(m.group(1))).isBefore(bugun)
                && Integer.parseInt(m.group(3)) + Integer.parseInt(m.group(4))
                + Integer.parseInt(m.group(5))
                > 0) {
          gecmisKayitlar.add(etiket);
        }
      }
      if (!etiketler.isEmpty()) {
        ilkKayitliAy = ayAdi;
      }
      ReportManager.step("Önceki aya geçiliyor.");
      takvim.takvimAyiDegistirme(false);
      ay = ay.minusMonths(1);
    }
    ReportManager.info(
            "En eski kayıtlı ay: " + ilkKayitliAy + " | Geçmiş günlerdeki kayıt: " + gecmisKayitlar);
    soft.assertFalse(gecmisKayitlar.isEmpty(), "Takvimde geçmiş güncelleme kaydı görünmüyor.");
    soft.assertAll();

    ReportManager.pass(
            "Geçmiş güncelleme kayıtları " + ilkKayitliAy + "'dan itibaren durumlarıyla görünüyor.");
  }

  /**
   * Zamanlanmış (otomatik) güncellemenin İşlem Geçmişinde tetikleyici türüyle gösterildiğini
   * doğrular: Tetikleyen filtresinde "Otomatik" seçilince yalnız otomatik kayıtlar listelenir ve
   * kaydın ayrıntısında Tetikleyen otomatik görünür. Periyodik planların gece çalışmasından kalan
   * kayıtlar kullanılır; geçmişin dönemi 30 gün yapılır.
   */
  @Test
  public void otomatikGuncellemeTetikleyiciGosterilir() {
    TestContext ctx = testHazirligi();
    OpenDataUpdateCalendarPage takvim = ctx.calendarPage();
    takvim.donemSecme("30d");

    ReportManager.step("İşlem Geçmişinde Tetikleyen filtresi: " + OTOMATIK);
    takvim.gecmisTetikleyenFiltresiDegistirme(OTOMATIK);
    List<String> tetikleyenler = takvim.gecmisTetikleyenleriOkuma(OTOMATIK);
    List<String> veriSetleri = takvim.gecmisVeriSetleriniOkuma();
    ReportManager.info("Otomatik kayıtlar: " + veriSetleri);
    Assert.assertFalse(
            tetikleyenler.isEmpty(), "Ön koşul: son 30 günde otomatik güncelleme kaydı yok.");

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            tetikleyenler.stream().allMatch(t -> t.startsWith(OTOMATIK)),
            "Otomatik filtresinde başka tetikleyici var: " + tetikleyenler);

    String veriSeti = veriSetleri.get(0);
    ReportManager.step("Otomatik güncelleme kaydının ayrıntısı açılıyor: " + veriSeti);
    takvim.gecmisKaydiAcma(veriSeti);
    String detayTetikleyen = takvim.detayAlanDegeriAlma("Tetikleyen");
    ReportManager.info("Ayrıntıdaki Tetikleyen: " + detayTetikleyen);
    soft.assertTrue(
            detayTetikleyen.startsWith(OTOMATIK),
            "Ayrıntıda Tetikleyen otomatik değil: " + detayTetikleyen);
    takvim.detayiKapatma();
    soft.assertAll();

    ReportManager.pass("Otomatik güncelleme İşlem Geçmişinde tetikleyici türüyle gösteriliyor.");
  }

  /**
   * Takvimde önceki aya geçilince o ayın kayıtlarının gösterildiğini; bu aydan başlayarak 12 ay
   * ileriye kadar her geçişte doğru ayın açıldığını doğrular.
   */
  @Test
  public void takvimdeAyGecisiCalisir() {
    TestContext ctx = testHazirligi();
    OpenDataUpdateCalendarPage takvim = ctx.calendarPage();
    DateTimeFormatter ayBicimi = DateTimeFormatter.ofPattern("MMMM yyyy", TR);
    YearMonth buAy = YearMonth.now(ISTANBUL);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(takvim.takvimAyiAlma(), buAy.format(ayBicimi), "Takvim bu ayla açılmadı.");

    ReportManager.step("Önceki aya geçiliyor.");
    takvim.takvimAyiDegistirme(false);
    String oncekiAy = buAy.minusMonths(1).format(ayBicimi);
    soft.assertEquals(takvim.takvimAyiAlma(), oncekiAy, "Önceki ay açılmadı.");
    // Takvim ilk ve son haftayı komşu ayların günleriyle doldurur; o günler de etiketlidir.
    List<String> izinliAylar =
            List.of(buAy.minusMonths(2).format(ayBicimi), oncekiAy, buAy.format(ayBicimi));
    List<String> gunler = takvim.takvimGunEtiketleriniOkuma();
    long oAyaAit = gunler.stream().filter(gun -> gun.contains(oncekiAy)).count();
    ReportManager.info(
            oncekiAy + " görünümü | Kayıtlı gün: " + oAyaAit + " | Bütün etiketler: " + gunler);
    soft.assertTrue(
            gunler.stream().allMatch(gun -> izinliAylar.stream().anyMatch(gun::contains)),
            "Önceki ay görünümünde ilgisiz bir aya ait kayıt var: " + gunler);

    ReportManager.step("Bu aya dönülüp 12 ay ileri gidiliyor.");
    takvim.takvimAyiDegistirme(true);
    for (int ay = 1; ay <= 12; ay++) {
      takvim.takvimAyiDegistirme(true);
      soft.assertEquals(
              takvim.takvimAyiAlma(), buAy.plusMonths(ay).format(ayBicimi), ay + ". ileri ay");
    }
    ReportManager.info("12 ay sonrası: " + takvim.takvimAyiAlma());
    soft.assertAll();

    ReportManager.pass("Takvimde önceki aya ve 12 ay ileriye geçiş çalışıyor.");
  }

  // ------------------------------------------------------------------
  // Güncelleme Planı
  // ------------------------------------------------------------------

  /** Güncelleme Planında veri setinin Manuel sıklık ve v2 sürümle göründüğünü doğrular. */
  @Test
  public void planTablosundaVeriSetiGorunur() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().planAramaYapma(hazirVeriSeti);

    Assert.assertTrue(
            ctx.calendarPage().planListesindeVarMi(hazirVeriSeti),
            "Veri seti plan tablosunda görünmüyor.");

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            ctx.calendarPage().planSikligiAlma(hazirVeriSeti), "Manuel", "Plan sıklığı Manuel değil.");
    soft.assertEquals(
            ctx.calendarPage().planSonGuncellemeSurumuAlma(hazirVeriSeti),
            "v2",
            "Plan tablosundaki sürüm v2 değil (manuel güncelleme plana yansımadı).");
    soft.assertAll();

    ReportManager.pass("Veri seti plan tablosunda doğru bilgilerle görünüyor.");
  }

  /**
   * Periyodik güncelleme planıyla yayınlanan veri setinin Güncelleme Planında seçilen sıklıkla,
   * hesaplanan sonraki çalışma zamanıyla ve "Henüz güncellenmedi" durumuyla göründüğünü doğrular.
   * Ortak veri seti Manuel olduğu için kendi veri setini oluşturur.
   */
  @Test
  public void periyodikPlanTakvimdeGorunur() {
    TestContext ctx = nesneleriOlusturma();

    String veriSeti =
            ctx.setupFlow().yayindaVeriSetiOlusturma("otomasyon_takvim_periyodik", PERIYODIK_PLAN);
    LocalDateTime yayinAni = LocalDateTime.now(ISTANBUL);

    ReportManager.step("Güncelleme Takvimi sekmesi açılıyor.");
    ctx.calendarPage().takvimSekmesineGecme();
    ctx.calendarFlow().planAramaYapma(veriSeti);
    Assert.assertTrue(
            ctx.calendarPage().planListesindeVarMi(veriSeti), "Veri seti plan tablosunda görünmüyor.");

    String siklik = ctx.calendarPage().planSikligiAlma(veriSeti);
    String sonrakiCalisma = ctx.calendarPage().planSonrakiCalismaAlma(veriSeti);
    String durum = ctx.calendarPage().planSonCalismaDurumuAlma(veriSeti);
    LocalDateTime beklenenSonraki = beklenenSonrakiCalisma(yayinAni, PERIYODIK_PLAN);
    ReportManager.info(
            "Plan | Sıklık: "
                    + siklik
                    + " | Sonraki çalışma: "
                    + sonrakiCalisma
                    + " (beklenen: "
                    + beklenenSonraki
                    + ") | Durum: "
                    + durum);

    SoftAssert soft = new SoftAssert();
    String kucukSiklik = siklik.toLowerCase(TR);
    soft.assertTrue(
            kucukSiklik.contains(PERIYODIK_PLAN.siklik())
                    && kucukSiklik.contains(PERIYODIK_PLAN.aralik().toLowerCase(TR)),
            "Plan sıklığı seçilen periyodu göstermiyor: " + siklik);
    soft.assertEquals(
            planTarihiCozme(sonrakiCalisma),
            beklenenSonraki,
            "Sonraki çalışma plan kuralına uymuyor (ekranda: " + sonrakiCalisma + ").");
    soft.assertEquals(durum, HENUZ_GUNCELLENMEDI, "Yeni yayınlanan veri setinin durumu farklı.");
    soft.assertAll();

    ReportManager.pass("Periyodik plan Güncelleme Planında doğru görünüyor: " + siklik);
  }

  /**
   * Güncelleme planı düzenleme penceresinin mevcut planla açıldığını; plan değiştirilip
   * kaydedilince yeni planın saklandığını, listede göründüğünü ve sonraki çalışma zamanının yeni
   * plana göre güncellendiğini doğrular. Planı değiştirdiği için kendi veri setini oluşturur.
   */
  @Test
  public void periyodikPlanDuzenlenir() {
    TestContext ctx = nesneleriOlusturma();
    OpenDataUpdateCalendarPage takvim = ctx.calendarPage();

    String veriSeti =
            ctx.setupFlow().yayindaVeriSetiOlusturma("otomasyon_takvim_duzenleme", PERIYODIK_PLAN);

    ReportManager.step("Güncelleme Takvimi sekmesi açılıyor.");
    takvim.takvimSekmesineGecme();
    ctx.calendarFlow().planAramaYapma(veriSeti);
    Assert.assertTrue(takvim.planListesindeVarMi(veriSeti), "Veri seti plan tablosunda yok.");
    String eskiSiklik = takvim.planSikligiAlma(veriSeti);
    String eskiSonraki = takvim.planSonrakiCalismaAlma(veriSeti);

    SoftAssert soft = new SoftAssert();

    ReportManager.step("Planı düzenle açılıyor; mevcut plan kontrol ediliyor.");
    takvim.planDuzenlemeAcma(veriSeti);
    String mevcutBilgi = takvim.planDuzenlemeMevcutBilgiAlma();
    ReportManager.info("Penceredeki mevcut bilgi: " + mevcutBilgi);
    soft.assertEquals(takvim.planDuzenlemeSiklikAlma(), PERIYODIK_PLAN.siklik(), "Mevcut sıklık");
    soft.assertEquals(takvim.planDuzenlemeAralikAlma(), PERIYODIK_PLAN.aralik(), "Mevcut aralık");
    soft.assertTrue(mevcutBilgi.contains(eskiSiklik), "Şu anki plan listedekiyle aynı değil.");
    // Pencere de liste gibi göreli ("Bugün 03:00") ya da tam tarih yazabilir.
    soft.assertTrue(
            mevcutBilgi.contains("Sonraki çalışma: " + eskiSonraki)
                    || mevcutBilgi.contains(planTarihiCozme(eskiSonraki).format(PLAN_TARIH_SAAT)),
            "Penceredeki sonraki çalışma listedekiyle aynı değil: " + eskiSonraki);
    soft.assertFalse(takvim.planDuzenlemeKaydetAktifMi(), "Değişiklik yokken Kaydet aktif.");

    ReportManager.step(
            "Plan değiştiriliyor: " + DUZENLENEN_PLAN.siklik() + " " + DUZENLENEN_PLAN.aralik());
    takvim.planDuzenlemeSiklikGirme(DUZENLENEN_PLAN.siklik());
    takvim.planDuzenlemeAralikSecme(DUZENLENEN_PLAN.aralik());
    List<String> siradakiler = aylikOnizlemeBekleme(takvim, DUZENLENEN_PLAN);
    ReportManager.info("Sıradaki çalışmalar: " + siradakiler);
    Assert.assertTrue(siradakiler.size() >= 2, "Önizlemede en az iki çalışma bekleniyordu.");
    LocalDateTime beklenenSonraki = LocalDateTime.parse(siradakiler.get(0), PLAN_TARIH_SAAT);
    LocalDateTime ikinciCalisma = LocalDateTime.parse(siradakiler.get(1), PLAN_TARIH_SAAT);
    soft.assertEquals(
            ikinciCalisma,
            beklenenSonraki.plusMonths(Integer.parseInt(DUZENLENEN_PLAN.siklik())),
            "Önizlemede çalışmalar arası yeni plan kadar (3 ay) değil: " + siradakiler);
    takvim.planDuzenlemeKaydetme();

    ReportManager.step("Plan listesi kontrol ediliyor.");
    Assert.assertTrue(
            takvim.planSikligiDegistiMi(veriSeti, eskiSiklik), "Plan listesinde sıklık değişmedi.");
    String yeniSiklik = takvim.planSikligiAlma(veriSeti).toLowerCase(TR);
    String yeniSonraki = takvim.planSonrakiCalismaAlma(veriSeti);
    ReportManager.info(
            "Plan | " + eskiSiklik + " → " + yeniSiklik + " | " + eskiSonraki + " → " + yeniSonraki);
    soft.assertTrue(
            yeniSiklik.contains(DUZENLENEN_PLAN.siklik())
                    && yeniSiklik.contains(DUZENLENEN_PLAN.aralik().toLowerCase(TR)),
            "Listedeki sıklık yeni planı göstermiyor: " + yeniSiklik);
    soft.assertEquals(
            planTarihiCozme(yeniSonraki),
            beklenenSonraki,
            "Listedeki sonraki çalışma yeni planın ilk çalışması değil (ekranda: "
                    + yeniSonraki
                    + ").");

    ReportManager.step("Pencere tekrar açılıyor; yeni planın saklandığı kontrol ediliyor.");
    takvim.planDuzenlemeAcma(veriSeti);
    soft.assertEquals(
            takvim.planDuzenlemeSiklikAlma(), DUZENLENEN_PLAN.siklik(), "Saklanan sıklık");
    soft.assertEquals(
            takvim.planDuzenlemeAralikAlma(), DUZENLENEN_PLAN.aralik(), "Saklanan aralık");
    takvim.planDuzenlemeIptal();
    soft.assertAll();

    ReportManager.pass("Güncelleme planı düzenlendi: " + eskiSiklik + " → " + yeniSiklik);
  }

  /**
   * Manuel güncellemeden sonra (v2) portaldaki verinin maskelenen kolonunda bütün değerlerin hâlâ
   * maskeli olduğunu doğrular; anonimleştirme kuralı güncel veriye de uygulanıyor.
   */
  @ApiTesti
  @Test
  public void guncelVeriMaskelidir() {
    String kolon = TestDataConfig.maskelenecekKolon();

    ReportManager.step("Güncel (v2) kayıtlar API'den alınıyor | Maskeli kolon: " + kolon);
    DatastoreSonuc sonuc =
            PublicPortalApi.portaldan().kayitlariGetir(portalKaynakId, portalKayitSayisi);
    Assert.assertEquals(
            sonuc.kayitlar().size(), portalKayitSayisi, "Ön koşul: bütün kayıtlar alınamadı.");

    List<String> acikDegerler =
            sonuc.degerler(kolon).stream()
                    .filter(deger -> deger == null || !deger.contains("*"))
                    .toList();
    Assert.assertTrue(
            acikDegerler.isEmpty(),
            "Güncel veride maskelenmemiş " + kolon + " değeri var: " + acikDegerler);

    ReportManager.pass(
            "Güncel verinin " + sonuc.kayitlar().size() + " kaydında " + kolon + " maskeli.");
  }

  /** Plan listesindeki "Veri setine git" aksiyonunun veri seti detayını açtığını doğrular. */
  @Test
  public void planListesindenDetayAcilir() {
    TestContext ctx = testHazirligi();

    ctx.calendarFlow().planAramaYapma(hazirVeriSeti);
    Assert.assertTrue(
            ctx.calendarPage().planListesindeVarMi(hazirVeriSeti), "Veri seti plan tablosunda yok.");

    ReportManager.step("Plan satırında 'Veri setine git' tıklanıyor.");
    ctx.calendarPage().planSatirindanVeriSetineGitme(hazirVeriSeti);
    Assert.assertTrue(
            ctx.calendarPage().detayBasligiDogruMu(hazirVeriSeti),
            "Plan listesinden açılan detay farklı veri setine ait: " + hazirVeriSeti);

    ReportManager.pass("Plan listesinden veri seti detayı açılıyor.");
  }

  /**
   * Plan listesindeki son güncelleme zamanının, ortak veri setinin manuel güncellemesinin
   * tamamlandığı zamanla (dakika hassasiyetinde, en fazla 5 dk fark) aynı olduğunu doğrular.
   */
  @Test
  public void sonGuncellemeZamaniGuncellenir() {
    TestContext ctx = testHazirligi();

    ctx.calendarFlow().planAramaYapma(hazirVeriSeti);
    Assert.assertTrue(
            ctx.calendarPage().planListesindeVarMi(hazirVeriSeti), "Veri seti plan tablosunda yok.");

    String metin = ctx.calendarPage().planSonGuncellemeZamaniAlma(hazirVeriSeti);
    LocalDateTime sonGuncelleme = planTarihiCozme(metin);
    long farkDakika = Math.abs(Duration.between(sonGuncelleme, guncellemeAni).toMinutes());
    ReportManager.info(
            "Son güncelleme: "
                    + metin
                    + " | Güncellemenin bittiği an: "
                    + guncellemeAni.format(PLAN_TARIH_SAAT));

    Assert.assertTrue(
            farkDakika <= 5,
            "Son güncelleme zamanı manuel güncellemeyle uyuşmuyor (" + farkDakika + " dk fark).");

    ReportManager.pass("Son güncelleme zamanı güncellemenin tamamlandığı zamanı gösteriyor.");
  }

  // ------------------------------------------------------------------
  // İşlem Geçmişi
  // ------------------------------------------------------------------

  /**
   * İşlem Geçmişinde güncelleme kaydının Başarılı, Manuel, v2 ve portaldaki kayıt sayısıyla
   * oluştuğunu doğrular.
   */
  @Test
  public void gecmisKaydiDogruOlusur() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().gecmisiFiltrele(hazirVeriSeti);

    Assert.assertTrue(
            ctx.calendarPage().gecmisteVarMi(hazirVeriSeti), "Güncelleme geçmişte görünmüyor.");

    SoftAssert soft = new SoftAssert();
    List<String> listelenenler = ctx.calendarPage().gecmisVeriSetleriniOkuma();
    soft.assertTrue(
            !listelenenler.isEmpty() && listelenenler.stream().allMatch(hazirVeriSeti::equals),
            "Veri seti filtresi başka veri setlerini de gösteriyor: " + listelenenler);
    soft.assertEquals(
            ctx.calendarPage().gecmisSonucuAlma(hazirVeriSeti),
            "Başarılı",
            "Geçmiş sonucu Başarılı değil.");
    soft.assertEquals(
            ctx.calendarPage().gecmisTetikleyenAlma(hazirVeriSeti),
            "Manuel",
            "Tetikleyen Manuel değil.");
    soft.assertEquals(
            ctx.calendarPage().gecmisSurumuAlma(hazirVeriSeti),
            "v2",
            "Geçmişteki sürüm v2 değil (manuel güncelleme sürümü artırmadı).");
    String kayitSayisi = ctx.calendarPage().gecmisKayitSayisiAlma(hazirVeriSeti);
    soft.assertTrue(
            kayitSayisi.matches(SAYI_DESENI),
            "Geçmişteki kayıt sayısı sayısal değil: [" + kayitSayisi + "]");
    soft.assertEquals(
            sayiyaCevir(kayitSayisi),
            portalKayitSayisi,
            "Geçmişteki kayıt sayısı portaldaki kayıt sayısından farklı.");
    soft.assertAll();

    ReportManager.pass("Güncelleme geçmişi kaydı doğru bilgilerle oluşmuş.");
  }

  /**
   * İşlem Geçmişi sonuç filtresinin (Başarılı, Başarısız, Tümü) kayıtları doğru süzdüğünü doğrular.
   */
  @Test
  public void gecmisSonucFiltresiCalisir() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().gecmisiFiltrele(hazirVeriSeti);

    ctx.calendarFlow().gecmisSonucFiltresiSecme("COMPLETED");
    Assert.assertTrue(
            ctx.calendarPage().gecmisteVarMi(hazirVeriSeti), "Başarılı filtresinde kayıt görünmüyor.");

    ctx.calendarFlow().gecmisSonucFiltresiSecme("FAILED");
    Assert.assertTrue(
            ctx.calendarPage().gecmisteYokMu(hazirVeriSeti),
            "Başarısız filtresinde başarılı güncelleme kaydı görünüyor.");

    ctx.calendarFlow().gecmisSonucFiltresiSecme("ALL");
    Assert.assertTrue(
            ctx.calendarPage().gecmisteVarMi(hazirVeriSeti), "Tümü filtresinde kayıt görünmüyor.");

    ReportManager.pass("Geçmiş sonuç filtresi doğru çalışıyor.");
  }

  // ------------------------------------------------------------------
  // Güncelleme Ayrıntısı çekmecesi
  // ------------------------------------------------------------------

  /**
   * Güncelleme Ayrıntısı çekmecesindeki sonuç, tetikleyen, sürüm, işlenen kayıt (portaldaki kayıt
   * sayısıyla) ve akış bilgilerini doğrular.
   */
  @Test
  public void detayCekmecesiBilgileriDogru() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().gunKaydiniAcma(hazirVeriSeti);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            ctx.calendarPage().detayVeriSetiAdiAlma(),
            hazirVeriSeti,
            "Çekmecede farklı veri seti görüntüleniyor.");
    soft.assertEquals(
            ctx.calendarPage().detaySonucAlma(), "Başarılı", "Güncelleme sonucu Başarılı değil.");
    soft.assertTrue(
            ctx.calendarPage().detayAlanDegeriAlma("Tetikleyen").startsWith("Manuel"),
            "Tetikleyen Manuel değil.");
    soft.assertEquals(
            ctx.calendarPage().detayAlanDegeriAlma("Versiyon"), "v2", "Versiyon v2 değil.");
    String islenenKayit = ctx.calendarPage().detayAlanDegeriAlma("İşlenen kayıt");
    soft.assertTrue(
            islenenKayit.matches(SAYI_DESENI), "İşlenen kayıt sayısal değil: [" + islenenKayit + "]");
    soft.assertEquals(
            sayiyaCevir(islenenKayit),
            portalKayitSayisi,
            "İşlenen kayıt sayısı portaldaki kayıt sayısından farklı.");
    soft.assertEquals(
            ctx.calendarPage().detayAlanDegeriAlma("Deneme"), "1", "Deneme sayısı 1 değil.");

    String akis = ctx.calendarPage().detayAkisMetniAlma();
    soft.assertTrue(akis.contains("Tamamlandı"), "Akışta 'Tamamlandı' adımı yok.");
    soft.assertTrue(akis.contains("Aktarıldı"), "Akışta portala 'Aktarıldı' adımı yok.");
    soft.assertAll();

    ReportManager.pass("Güncelleme ayrıntısı bilgileri doğru.");
  }

  /**
   * Ayrıntı çekmecesindeki Veri setine git bağlantısının doğru detay sayfasını açtığını doğrular.
   */
  @Test
  public void veriSetineGitDetaySayfasiniAcar() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().gunKaydiniAcma(hazirVeriSeti);
    ctx.calendarFlow().detaydanVeriSetineGitme();

    Assert.assertTrue(
            ctx.calendarPage().detayBasligiDogruMu(hazirVeriSeti),
            "Veri setine git farklı bir sayfa açtı: " + hazirVeriSeti);

    ReportManager.pass("Veri setine git doğru detay sayfasını açıyor.");
  }

  /**
   * Veri seti detayının Versiyonlar sekmesinde v2'nin Aktif, v1'in Arşiv olduğunu ve arşivdeki v1
   * verilerinin görüntülenebildiğini doğrular.
   */
  @Test
  public void guncellemeYeniVersiyonOlusturur() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().gunKaydiniAcma(hazirVeriSeti);
    ctx.calendarFlow().detaydanVeriSetineGitme();

    Assert.assertTrue(
            ctx.calendarPage().detayBasligiDogruMu(hazirVeriSeti),
            "Veri setine git farklı bir sayfa açtı: " + hazirVeriSeti);

    ctx.calendarFlow().detaySekmesineGecme("Versiyonlar");

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(ctx.calendarPage().versiyonDurumuAlma("v2"), "Aktif", "v2 Aktif değil.");
    soft.assertEquals(
            ctx.calendarPage().versiyonDurumuAlma("v1"), "Arşiv", "v1 Arşiv durumuna geçmedi.");

    ReportManager.step("Arşivdeki v1 verileri açılıyor.");
    ctx.calendarPage().versiyonVerileriniGoruntuleme("v1");
    Assert.assertTrue(
            ctx.calendarPage().versiyonVerileriAcikMi("v1"), "Arşivdeki v1 verileri açılmadı.");
    int satirSayisi = ctx.calendarPage().versiyonOnizlemeSatirSayisi();
    ReportManager.info("v1 önizlemesindeki satır sayısı: " + satirSayisi);
    soft.assertTrue(satirSayisi > 0, "Arşivdeki v1 verilerinde kayıt görünmüyor.");
    soft.assertAll();

    ReportManager.pass("v2 Aktif, v1 Arşiv ve arşivdeki v1 verileri görüntülenebiliyor.");
  }

  /** Güncelleme Ayrıntısı çekmecesinin kapatılabildiğini doğrular. */
  @Test
  public void detayCekmecesiKapatilabilir() {
    TestContext ctx = testHazirligi();

    ReportManager.info("Veri seti: " + hazirVeriSeti);
    ctx.calendarFlow().gunKaydiniAcma(hazirVeriSeti);
    ctx.calendarFlow().detayiKapatma();
    Assert.assertTrue(
            ctx.calendarPage().detayCekmecesiKapaliMi(), "Güncelleme ayrıntısı çekmecesi kapanmadı.");

    ReportManager.pass("Güncelleme ayrıntısı çekmecesi kapatıldı.");
  }

  // ------------------------------------------------------------------
  // Yardımcılar
  // ------------------------------------------------------------------

  /**
   * İlk zamanlanmış çalışma: plan yayın gününden başlar, çalışmalar 03:00'te olur. Yayın gününün
   * 03:00'ü henüz geçmediyse ilk çalışma o gün; geçtiyse yayın günü + sıklık × aralık.
   */
  private static LocalDateTime beklenenSonrakiCalisma(
          LocalDateTime yayinAni, GuncellemePlani plan) {
    LocalDateTime ayniGun = yayinAni.toLocalDate().atTime(PLAN_CALISMA_SAATI);
    if (ayniGun.isAfter(yayinAni)) {
      return ayniGun;
    }
    int adet = Integer.parseInt(plan.siklik());
    LocalDate gun =
            switch (plan.aralik()) {
              case "Gün" -> yayinAni.toLocalDate().plusDays(adet);
              case "Hafta" -> yayinAni.toLocalDate().plusWeeks(adet);
              case "Ay" -> yayinAni.toLocalDate().plusMonths(adet);
              case "Yıl" -> yayinAni.toLocalDate().plusYears(adet);
              default -> throw new IllegalArgumentException("Bilinmeyen aralık: " + plan.aralik());
            };
    return gun.atTime(PLAN_CALISMA_SAATI);
  }

  /** Plan tablosundaki tarihi çözer: "Bugün 03:00", "Yarın 03:00" ya da "21.12.2026 03:00". */
  private static LocalDateTime planTarihiCozme(String metin) {
    String deger = metin.trim();
    LocalDate bugun = LocalDate.now(ISTANBUL);
    if (deger.startsWith("Dün ")) {
      return bugun.minusDays(1).atTime(LocalTime.parse(deger.substring("Dün ".length())));
    }
    if (deger.startsWith("Bugün ")) {
      return bugun.atTime(LocalTime.parse(deger.substring("Bugün ".length())));
    }
    if (deger.startsWith("Yarın ")) {
      return bugun.plusDays(1).atTime(LocalTime.parse(deger.substring("Yarın ".length())));
    }
    return LocalDateTime.parse(deger, PLAN_TARIH_SAAT);
  }

  /**
   * Sıradaki çalışmalar önizlemesi alan değişikliğinden sonra gecikmeli yenilenir; ilk iki çalışma
   * arası planın ay sayısı kadar olana kadar (en fazla 5 sn) bekler ve son listeyi döndürür. Süre
   * dolarsa son okunan liste döner; doğrulama testte yapılır.
   */
  private static List<String> aylikOnizlemeBekleme(
          OpenDataUpdateCalendarPage takvim, GuncellemePlani plan) {
    int ay = Integer.parseInt(plan.siklik());
    try {
      return Awaitility.await("Sıradaki çalışmalar önizlemesi")
              .atMost(Duration.ofSeconds(5))
              .pollInSameThread()
              .pollDelay(Duration.ZERO)
              .pollInterval(Duration.ofMillis(250))
              .until(
                      takvim::planDuzenlemeSiradakiCalismalar,
                      liste ->
                              liste.size() >= 2
                                      && LocalDateTime.parse(liste.get(1), PLAN_TARIH_SAAT)
                                      .equals(
                                              LocalDateTime.parse(liste.get(0), PLAN_TARIH_SAAT).plusMonths(ay)));
    } catch (ConditionTimeoutException e) {
      return takvim.planDuzenlemeSiradakiCalismalar();
    }
  }

  /** Ekrandaki Türkçe biçimli sayıyı çevirir: "3.529" → 3529. */
  private static int sayiyaCevir(String metin) {
    return Integer.parseInt(metin.trim().replace(".", ""));
  }
}