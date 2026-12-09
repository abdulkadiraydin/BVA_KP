package com.bvakp.automation.base;

import com.bvakp.automation.api.publicportal.PublicPortalApi;
import com.bvakp.automation.core.auth.AvpAuthStateManager;
import com.bvakp.automation.core.auth.AvpOturum;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.config.ConfigManager;
import com.bvakp.automation.core.playwright.PlaywrightManager;
import com.bvakp.automation.flows.avpFlows.OpenDataCreateFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataPublishFlow;
import com.bvakp.automation.flows.avpFlows.OpenDataSetupFlow;
import com.bvakp.automation.model.VeriSetiTanimi;
import com.bvakp.automation.pages.LoginPage;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.pages.openData.OpenDataUpdateCalendarPage;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.OtomasyonKaynakTemizleyici;
import com.fasterxml.jackson.databind.JsonNode;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.WaitUntilState;
import java.time.Duration;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionTimeoutException;
import org.testng.annotations.AfterSuite;

/**
 * AVP (Açık Veri Portalı) testlerinin ortak temeli: oturum hazırlığı, kamuya açık portal
 * testlerinin ortak veri seti ve koşu sonu temizliği.
 */
public abstract class AvpBaseTest extends BaseTest {

  private static final int PORTAL_ACILIS_TIMEOUT_MS = 30_000;
  private static final int MAKSIMUM_NAVIGASYON_DENEMESI = 2;

  /**
   * Kayıtlı oturum dosyasının kullanılıp kullanılmayacağını belirler.
   *
   * <p>false (varsayılan) ise her test kendi girişini yapar. Paralel koşuda oturum dosyasını
   * paylaşmak, sunucunun token'ları birbirine karşı geçersiz kılmasına yol açıyor.
   */
  @Override
  protected boolean authStateKullan() {
    return Boolean.parseBoolean(ConfigManager.getOrDefault("auth.state.reuse", "false"));
  }

  /** Portalı açar ve verilen rolün kullanıcısıyla oturum hazırlar. */
  protected void avpOturumuHazirlama(PortalRol rol) {

    String kullanici = rol.kullaniciAdi();
    AvpOturum.aktifKullaniciSifirlama();

    // Yalnız bu rolün kullanıcısına ait kayıtlı oturum yüklenir; başka kullanıcının oturumu açılmaz.
    boolean kayitliOturum =
            authStateKullan()
                    && AvpAuthStateManager.cerezleriYukleme(PlaywrightManager.getContext(), kullanici);

    ReportManager.step("AVP portalı açılıyor.");
    avpPortaliniAcma();
    if (kayitliOturum && AvpAuthStateManager.yerelDepolamayiYukleme(page(), kullanici)) {
      page().reload();
    }

    LoginPage loginPage = new LoginPage(page());

    switch (loginPage.oturumDurumunuBekle()) {
      case GOSTERGE_PANOSU -> {
        if (kayitliOturum) {
          AvpOturum.aktifKullaniciAtama(kullanici);
          ReportManager.info("Kayıtlı oturumla açıldı | Rol: " + rol + " | Kullanıcı: " + kullanici);
        } else {
          // Kayıtlı oturum yüklenmediği halde açık oturum var; sahibi bilinmediği için değiştirilir.
          AvpOturum.rolIleGirisYapma(page(), rol);
        }
      }

      case LOGIN_EKRANI -> {
        if (kayitliOturum) {
          ReportManager.info("Kayıtlı oturumun süresi dolmuş, yeniden giriş yapılıyor: " + kullanici);
        }
        ReportManager.step("Kullanıcı bilgileri ile giriş yapılıyor.");
        AvpOturum.girisYapma(page(), rol);
      }

      case BELIRSIZ ->
              throw new IllegalStateException(
                      "AVP oturum durumu belirlenemedi: ne giriş ekranı ne Gösterge Panosu görüntülendi. "
                              + "Mevcut URL: "
                              + page().url());
    }
  }

  /** Portalı açar; geçici ağ hatalarında bir kez daha dener. */
  private void avpPortaliniAcma() {

    String portalUrl = ConfigManager.get("base.url");

    for (int deneme = 1; deneme <= MAKSIMUM_NAVIGASYON_DENEMESI; deneme++) {
      try {
        page()
                .navigate(
                        portalUrl,
                        new Page.NavigateOptions()
                                .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                                .setTimeout(PORTAL_ACILIS_TIMEOUT_MS));
        return;

      } catch (PlaywrightException e) {
        if (!geciciAgHatasiMi(e) || deneme == MAKSIMUM_NAVIGASYON_DENEMESI) {
          throw e;
        }
        ReportManager.warn(
                "Geçici ağ hatası, portal tekrar açılıyor ("
                        + deneme
                        + "/"
                        + MAKSIMUM_NAVIGASYON_DENEMESI
                        + "): "
                        + e.getMessage());
      }
    }
  }

  /** Hata geçici bir ağ hatasıysa (ERR_NETWORK_CHANGED, ERR_ABORTED) true döner. */
  private static boolean geciciAgHatasiMi(PlaywrightException e) {
    String mesaj = e.getMessage();
    return mesaj != null
            && (mesaj.contains("ERR_NETWORK_CHANGED") || mesaj.contains("ERR_ABORTED"));
  }

  // =====================================================================
  // Kamuya açık portal testlerinin ortak veri seti
  // =====================================================================

  /**
   * Kamuya açık portal testlerinin (PublicOpenDataTest, PublicPortalDetailTest) ortak veri seti:
   * yayında, bir kez manuel güncellenmiş (v2) ve portalda kayıtları yüklü.
   *
   * @param tanim yayın sırasında ekranlardan toplanan beklenen değerler
   * @param adresAdi portaldaki adres adı (/dataset/{ad})
   * @param kaynakId portaldaki DataStore kaynağı (API'deki resource_id)
   * @param kayitSayisi portaldaki toplam kayıt sayısı
   */
  public record PortalVeriSeti(
          VeriSetiTanimi tanim, String adresAdi, String kaynakId, int kayitSayisi) {}

  /** Ortak veri seti yayınlanırken işareti kaldırılan format; portalda bulunmamalıdır. */
  protected static final String PORTAL_HARIC_FORMAT = "TSV";

  /** Ortak veri setinin portala inmesi ve kayıtlarının yüklenmesi için üst sınır. */
  private static final int PORTAL_HAZIR_BEKLEME_SN = 240;

  private static final Object PORTAL_VERI_SETI_KILIDI = new Object();
  private static PortalVeriSeti portalVeriSeti;

  /**
   * Kamuya açık portal testlerinin ortak veri setini döner; koşuda ilk çağıran sınıf hazırlar,
   * sonrakiler aynısını kullanır. Hazırlık: oluştur, yayınla, bir kez manuel güncelle (Değişiklik
   * Geçmişi'nde v1 ve v2 olsun), portala inmesini ve kayıtların yüklenmesini bekle. Hazırlık kendi
   * Playwright oturumunu açıp kapatır; @BeforeClass'tan çağrılmalıdır. Hazırlık başarısız olursa
   * sonraki sınıf yeniden dener.
   *
   * @param hazirlikAdi trace ve video kayıtlarında kullanılacak ad
   */
  protected PortalVeriSeti ortakPortalVeriSetiAlma(String hazirlikAdi) {

    synchronized (PORTAL_VERI_SETI_KILIDI) {
      if (portalVeriSeti != null) {
        ReportManager.info("Ortak portal veri seti kullanılıyor: " + portalVeriSeti.tanim().ad());
        return portalVeriSeti;
      }

      PlaywrightManager.initialize(authStateKullan());
      boolean basarili = false;

      try {
        avpOturumuHazirlama(PortalRol.HAZIRLAYAN);
        new OpenDataPage(page()).acikVeriPortalinaGitme();

        OpenDataPublishPage publishPage = new OpenDataPublishPage(page());
        OpenDataPublishFlow publishFlow = new OpenDataPublishFlow(publishPage);
        OpenDataSetupFlow setupFlow =
                new OpenDataSetupFlow(new OpenDataCreateFlow(page()), publishPage, publishFlow);

        VeriSetiTanimi tanim =
                setupFlow.yayindaVeriSetiTanimiOlusturma(
                        "otomasyon_public_portal", null, PORTAL_HARIC_FORMAT);

        publishFlow.manuelGuncellemeBaslatma(tanim.ad());
        OpenDataUpdateCalendarPage takvimPage = new OpenDataUpdateCalendarPage(page());
        if (!takvimPage.gecmisteSonucaUlastiMi(tanim.ad(), "Başarılı")) {
          throw new AssertionError("Ön koşul: ortak veri setinin manuel güncellemesi başarısız.");
        }

        PublicPortalApi api = PublicPortalApi.portaldan();
        JsonNode paket = api.paketHazirOlanaKadarBekleme(tanim.ad(), PORTAL_HAZIR_BEKLEME_SN);
        String kaynakId = PublicPortalApi.datastoreKaynakId(paket).orElseThrow();
        int kayitSayisi = portalKayitlariniBekleme(api, kaynakId);

        portalVeriSeti =
                new PortalVeriSeti(tanim, paket.path("name").asText(), kaynakId, kayitSayisi);
        ReportManager.info(
                "Ortak portal veri seti hazır | "
                        + tanim.ad()
                        + " | "
                        + portalVeriSeti.adresAdi()
                        + " | "
                        + kaynakId
                        + " | "
                        + kayitSayisi
                        + " kayıt");
        basarili = true;
        return portalVeriSeti;

      } finally {
        // Hazırlık patlarsa trace/video saklansın diye statü HATALI olarak verilir.
        PlaywrightManager.close(hazirlikAdi, basarili ? "HAZIRLIK" : "HATALI");
      }
    }
  }

  /**
   * Güncellemeden sonra portal veriyi yeniden yüklerken kayıtlar bir süre 0 görünür; kayıtlar
   * dolana kadar 5 saniyede bir sorar ve toplam kayıt sayısını döner.
   */
  private static int portalKayitlariniBekleme(PublicPortalApi api, String kaynakId) {
    try {
      return Awaitility.await("Portal kayıtları")
              .atMost(Duration.ofSeconds(PORTAL_HAZIR_BEKLEME_SN))
              .pollDelay(Duration.ZERO)
              .pollInterval(Duration.ofSeconds(5))
              .until(() -> api.kayitlariGetir(kaynakId, 1).toplam(), toplam -> toplam > 0);
    } catch (ConditionTimeoutException e) {
      throw new AssertionError(
              "Ön koşul: portalda kayıtlar " + PORTAL_HAZIR_BEKLEME_SN + " sn içinde yüklenmedi.", e);
    }
  }

  /** Suite sonunda, cleanup.enabled açıksa testlerin oluşturduğu kaynakları temizler. */
  @AfterSuite(alwaysRun = true)
  public void kosuSonuKaynakTemizleme() {

    if (!Boolean.parseBoolean(ConfigManager.getOrDefault("cleanup.enabled", "false"))) {
      ReportManager.info("Koşu sonu temizliği kapalı (cleanup.enabled=false). Atlandı.");
      return;
    }

    ReportManager.info("KOŞU SONU OTOMASYON KAYNAKLARI TEMİZLEME BAŞLATILDI");

    try {
      OtomasyonKaynakTemizleyici.kosuSonuTemizliginiCalistir();
      ReportManager.info("KOŞU SONU OTOMASYON KAYNAKLARI TEMİZLEME TAMAMLANDI");
    } catch (Exception e) {
      ReportManager.error("KOŞU SONU OTOMASYON KAYNAKLARI TEMİZLENEMEDİ: " + e.getMessage(), e);
    }
  }
}