package com.bvakp.automation.utils;

import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.config.ConfigManager;
import com.bvakp.automation.core.playwright.PlaywrightManager;
import com.bvakp.automation.flows.avpFlows.OpenDataPublishFlow;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage.VeriSetiSatiri;
import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.Page;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Otomasyonun kapalı portaldaki Açık Veri Portalı'nda bıraktığı veri setlerini ve kaynakları siler.
 *
 * <p>Silinecek kayıt: adı cleanup.name.prefix (varsayılan "otomasyon_") ile başlar (büyük/küçük
 * harf duyarlı) ve adındaki tarih (TestDataUtil.dinamikAdOlusturma: ..._yyyyMMdd_HHmmss_SSS)
 * cleanup.min.age.hours saatten eskidir. Adından tarih okunamayan kayda dokunulmaz. Böylece o
 * sırada çalışan koşuların verisi silinmez; her koşu önceki günlerin artığını temizler.
 *
 * <p>Veri setleri statüsüne göre kapatılır; çoğu artık silinemez:
 *
 * <ul>
 *   <li>Yayında: arşivlenir (TEMIZLIK). Arşivlenen veri seti silinemez, öyle kalır.
 *   <li>KVKK Onayında, Yayın Onayında (Planlandı dahil), Düzenleme Bekliyor: iptal edilir; iptal
 *       edilen veri seti listeden kalkar. İptal Et yalnız oluşturana göründüğü için oluşturan
 *       detaydan okunur ve o kullanıcının rolüyle iptal edilir.
 *   <li>Satırında Sil butonu olan (ör. Taslak): silinir (TEMIZLIK).
 *   <li>Diğerleri (Arşivlendi, iptal edilmiş vb.): zaten kapalıdır, dokunulmaz.
 * </ul>
 *
 * <p>Sonra kaynaklar silinir; bağlı veri seti (arşivlenmiş ya da iptal edilmiş olsa bile) kalan
 * kaynak silinemez ve atlanır. Kayıtlar en eskiden başlanarak işlenir. İşlenemeyen kayıt atlanır,
 * temizlik durmaz; sonunda özet yazılır.
 *
 * <p>Güvenlik: base.url'in host'u cleanup.allowed.hosts listesinde değilse hiçbir şey silinmez.
 * İşlemler TEMIZLIK rolünün kullanıcısıyla, iptaller veri setini oluşturan rolle yapılır.
 *
 * <p>Ayarlar: cleanup.enabled, cleanup.allowed.hosts, cleanup.name.prefix, cleanup.min.age.hours
 */
public class OtomasyonKaynakTemizleyici extends AvpBaseTest {

  private static final String VARSAYILAN_ON_EK = "otomasyon_";
  private static final int VARSAYILAN_MINIMUM_SAAT = 48;

  private static final String YAYINDA = "Yayında";

  /** Oluşturan kullanıcının İptal Et ile kapatabildiği statüler. */
  private static final Set<String> IPTAL_EDILEBILIR =
          Set.of("KVKK Onayında", "Yayın Onayında", "Düzenleme Bekliyor");

  /**
   * Kapanmış statüler: bir daha işlem yapılamaz, beklemeden geçilir. Bu kayıtlar her temizlikte
   * yeniden listelendiği için buton aranıp beklenmez. İptal sonrası statünün adı kesin
   * bilinmediğinden "İptal" geçen her statü kapalı sayılır.
   */
  private static boolean kapaliMi(String durum) {
    return "Arşivlendi".equals(durum) || durum.contains("İptal");
  }

  private static final String IPTAL_GEREKCESI = "Otomasyon temizliği: test verisi kapatıldı.";

  /** Satırdaki işlem butonu liste yüklenince hemen görünür. */
  private static final int BUTON_TIMEOUT_MS = 10_000;

  /** Oluşturanla girildiğinde İptal Et butonu için kısa bekleme; yoksa uzun beklenmez. */
  private static final int BUTON_KISA_TIMEOUT_MS = 5_000;

  /**
   * Addaki zaman damgası: otomasyon_kaynak_20261114_232219_575 → 20261114_232219. Damgadan sonra ek
   * olabilir (ör. düzenleme testi: ..._232030_320_duzenlendi).
   */
  private static final Pattern AD_TARIHI = Pattern.compile("_(\\d{8}_\\d{6})_\\d{3}(?=_|$)");

  private static final DateTimeFormatter AD_TARIH_BICIMI =
          DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

  private static final DateTimeFormatter LOG_TARIH_BICIMI =
          DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

  /** Manuel çalıştırma: cleanup.enabled'dan bağımsızdır, ortam kilidi yine geçerlidir. */
  public static void main(String[] args) {
    kosuSonuTemizliginiCalistir();
  }

  /**
   * Temizliği testlerden bağımsız, yeni bir Playwright oturumunda çalıştırır. Ortam izinli değilse
   * tarayıcı açılmadan çıkar.
   */
  public static void kosuSonuTemizliginiCalistir() {

    if (!ortamIzinliMi()) {
      return;
    }

    OtomasyonKaynakTemizleyici temizleyici = new OtomasyonKaynakTemizleyici();

    ReportManager.info("OTOMASYON TEMİZLİĞİ İÇİN YENİ PLAYWRIGHT OTURUMU AÇILIYOR");

    try {
      // Testlerin Page'i kapanmış olabileceği için temizliğe özel oturum açılır.
      PlaywrightManager.initialize(temizleyici.authStateKullan());
      temizleyici.otomasyonKayitlariniTemizle();
    } finally {
      PlaywrightManager.close("otomasyonKaynaklariniTemizleme", "TEMIZLIK");
      ReportManager.info("OTOMASYON TEMİZLİĞİ PLAYWRIGHT OTURUMU KAPATILDI");
    }
  }

  /**
   * base.url'in host'u cleanup.allowed.hosts listesinde mi kontrol eder. Liste boşsa hiçbir ortamda
   * silme yapılmaz.
   */
  private static boolean ortamIzinliMi() {

    String host = URI.create(ConfigManager.get("base.url")).getHost();

    Set<String> izinliHostlar =
            Arrays.stream(ConfigManager.getOrDefault("cleanup.allowed.hosts", "").split(","))
                    .map(String::trim)
                    .filter(deger -> !deger.isEmpty())
                    .map(deger -> deger.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());

    if (host == null || !izinliHostlar.contains(host.toLowerCase(Locale.ROOT))) {
      ReportManager.warn(
              "Temizlik ATLANDI: '"
                      + host
                      + "' cleanup.allowed.hosts listesinde değil. "
                      + "Silme yalnızca izin verilen test ortamlarında yapılır.");
      return false;
    }

    return true;
  }

  /** Önce veri setlerini, sonra kaynakları temizler ve özeti yazar. */
  private void otomasyonKayitlariniTemizle() {

    String onEk = ConfigManager.getOrDefault("cleanup.name.prefix", VARSAYILAN_ON_EK);
    int minimumSaat = minimumSaat();
    LocalDateTime sinir = LocalDateTime.now().minusHours(minimumSaat);

    ReportManager.info(
            "OTOMASYON TEMİZLİĞİ BAŞLADI | Ön ek: '"
                    + onEk
                    + "' | "
                    + minimumSaat
                    + " saatten eski kayıtlar ("
                    + sinir.format(LOG_TARIH_BICIMI)
                    + " öncesi)");

    avpOturumuHazirlama(PortalRol.TEMIZLIK);

    Page aktifPage = page();
    OpenDataPage openDataPage = new OpenDataPage(aktifPage);
    OpenDataPublishPage publishPage = new OpenDataPublishPage(aktifPage);
    OpenDataPublishFlow publishFlow = new OpenDataPublishFlow(publishPage);

    Sayac veriSetleri = veriSetleriniTemizle(aktifPage, publishPage, publishFlow, onEk, sinir);
    Sayac kaynaklar = kaynaklariTemizle(aktifPage, openDataPage, onEk, sinir);

    ReportManager.info(
            "OTOMASYON TEMİZLİĞİ TAMAMLANDI | Veri seti: " + veriSetleri + " | Kaynak: " + kaynaklar);
  }

  // =====================================================================
  // Veri setleri
  // =====================================================================

  /**
   * Eski otomasyon veri setlerini en eskiden başlayarak statüsüne göre kapatır: Yayında olanı
   * arşivler, onay sürecindekini iptal eder, Sil butonu olanı siler. Önce TEMIZLIK rolünün
   * işleri, sonra oluşturana göre gruplanan iptaller yapılır; böylece kullanıcı az değişir.
   */
  private Sayac veriSetleriniTemizle(
          Page aktifPage,
          OpenDataPublishPage publishPage,
          OpenDataPublishFlow publishFlow,
          String onEk,
          LocalDateTime sinir) {

    Sayac sayac = new Sayac();

    aktifPage.navigate(acikVeriAdresi());
    publishPage.veriSetiYonetimiSekmesineGecme();

    List<VeriSetiSatiri> bulunanlar = publishPage.veriSetleriniListeleme(onEk);
    adlariRaporla("Veri seti", bulunanlar.stream().map(VeriSetiSatiri::ad).toList());

    List<VeriSetiSatiri> silinecekler =
            bulunanlar.stream()
                    .filter(satir -> eskiMi(satir.ad(), sinir))
                    .sorted(Comparator.comparing(satir -> adTarihi(satir.ad()).orElseThrow()))
                    .toList();

    ReportManager.info("İşlenecek veri seti sayısı: " + silinecekler.size());

    // 1. TEMIZLIK: Yayında olanı arşivle, Sil butonu olanı sil, kapalı olana dokunma.
    for (VeriSetiSatiri satir : silinecekler) {
      if (IPTAL_EDILEBILIR.contains(satir.durum())) {
        continue;
      }
      try {
        if (kapaliMi(satir.durum())) {
          sayac.kapali(satir.ad(), satir.durum());
        } else if (YAYINDA.equals(satir.durum())) {
          publishFlow.veriSetiArsivleme(satir.ad(), PortalRol.TEMIZLIK);
          sayac.arsivle(satir.ad());
        } else if (publishPage.islemButonuVarMi(satir.ad(), "Sil", BUTON_TIMEOUT_MS)) {
          publishFlow.veriSetiSilme(satir.ad(), PortalRol.TEMIZLIK);
          sayac.sil(satir.ad());
        } else {
          sayac.kapali(satir.ad(), satir.durum());
        }
      } catch (RuntimeException e) {
        sayac.atla(satir.ad(), e.getMessage());
        ekraniToparla(aktifPage);
      }
    }

    // 2. Onay sürecindekileri oluşturan kullanıcıyla iptal et (İptal Et yalnız oluşturana görünür).
    Map<String, PortalRol> kullaniciRolleri = kullaniciRolleri();
    Map<PortalRol, List<VeriSetiSatiri>> olusturanaGore = new LinkedHashMap<>();

    for (VeriSetiSatiri satir : silinecekler) {
      if (!IPTAL_EDILEBILIR.contains(satir.durum())) {
        continue;
      }
      try {
        String olusturan = publishFlow.olusturanOkuma(satir.ad(), PortalRol.TEMIZLIK);
        PortalRol rol = kullaniciRolleri.get(olusturan);
        if (rol == null) {
          sayac.atla(satir.ad(), "Oluşturan '" + olusturan + "' otomasyon rollerinden biri değil");
          continue;
        }
        olusturanaGore.computeIfAbsent(rol, r -> new ArrayList<>()).add(satir);
      } catch (RuntimeException e) {
        sayac.atla(satir.ad(), "Oluşturan okunamadı: " + e.getMessage());
        ekraniToparla(aktifPage);
      }
    }

    olusturanaGore.forEach(
            (rol, satirlar) -> {
              ReportManager.info(
                      "İptal edilecek " + satirlar.size() + " veri seti | Oluşturan rol: " + rol);
              for (VeriSetiSatiri satir : satirlar) {
                try {
                  if (!publishFlow.iptalEdilebilirMi(satir.ad(), rol, BUTON_KISA_TIMEOUT_MS)) {
                    sayac.atla(satir.ad(), "İptal Et butonu yok (oluşturan rol: " + rol + ")");
                    continue;
                  }
                  publishFlow.veriSetiIptalEtme(satir.ad(), rol, IPTAL_GEREKCESI);
                  sayac.iptal(satir.ad());
                } catch (RuntimeException e) {
                  sayac.atla(
                          satir.ad(), "İptal edilemedi (statü: " + satir.durum() + "): " + e.getMessage());
                  ekraniToparla(aktifPage);
                }
              }
            });

    return sayac;
  }

  // =====================================================================
  // Kaynaklar
  // =====================================================================

  /** Eski otomasyon kaynaklarını en eskiden başlayarak siler. */
  private Sayac kaynaklariTemizle(
          Page aktifPage, OpenDataPage openDataPage, String onEk, LocalDateTime sinir) {

    Sayac sayac = new Sayac();

    aktifPage.navigate(acikVeriAdresi());

    List<String> bulunanlar = openDataPage.kaynakAdlariniListeleme(onEk);
    adlariRaporla("Kaynak", bulunanlar);

    List<String> silinecekler =
            bulunanlar.stream()
                    .filter(ad -> eskiMi(ad, sinir))
                    .sorted(Comparator.comparing(ad -> adTarihi(ad).orElseThrow()))
                    .toList();

    ReportManager.info("Silinecek kaynak sayısı: " + silinecekler.size());

    for (String ad : silinecekler) {
      try {
        if (openDataPage.kaynakSilme(ad)) {
          sayac.sil(ad);
        } else {
          sayac.atla(ad, "listeden kalkmadı (bağlı veri seti olabilir)");
          ekraniToparla(aktifPage);
        }
      } catch (RuntimeException e) {
        sayac.atla(ad, e.getMessage());
        ekraniToparla(aktifPage);
      }
    }

    return sayac;
  }

  // =====================================================================
  // Yardımcılar
  // =====================================================================

  /**
   * Config'te kullanıcı adı tanımlı rolleri kullanıcı adına göre eşler (ör. test.steward →
   * HAZIRLAYAN). Kullanıcısı tanımlı olmayan rol atlanır. Aynı kullanıcı birden fazla rolde
   * tanımlıysa ilk rol kullanılır.
   */
  private static Map<String, PortalRol> kullaniciRolleri() {
    Map<String, PortalRol> eslesme = new LinkedHashMap<>();
    for (PortalRol rol : PortalRol.values()) {
      try {
        eslesme.putIfAbsent(rol.kullaniciAdi(), rol);
      } catch (RuntimeException e) {
        // Bu ortamda rolün kullanıcısı tanımlı değil.
      }
    }
    return eslesme;
  }

  /**
   * Bulunan kayıtların tarih aralığını ve adından tarih okunamayanları loga yazar. Tarihi
   * okunamayan kayda dokunulmaz; bu log, neden silinmediğini görmek içindir.
   */
  private static void adlariRaporla(String tur, List<String> adlar) {

    List<LocalDateTime> tarihler =
            adlar.stream()
                    .map(OtomasyonKaynakTemizleyici::adTarihi)
                    .flatMap(Optional::stream)
                    .sorted()
                    .toList();

    if (!tarihler.isEmpty()) {
      ReportManager.info(
              tur
                      + " tarih aralığı | En eski: "
                      + tarihler.get(0).format(LOG_TARIH_BICIMI)
                      + " | En yeni: "
                      + tarihler.get(tarihler.size() - 1).format(LOG_TARIH_BICIMI));
    }

    List<String> tarihsizler = adlar.stream().filter(ad -> adTarihi(ad).isEmpty()).toList();
    if (!tarihsizler.isEmpty()) {
      ReportManager.warn(
              tur
                      + " adından tarih okunamadı, dokunulmayacak ("
                      + tarihsizler.size()
                      + "): "
                      + String.join(", ", tarihsizler));
    }
  }

  /** Adındaki tarih sınırdan eskiyse true; tarih okunamazsa false (kayda dokunulmaz). */
  private static boolean eskiMi(String ad, LocalDateTime sinir) {
    return adTarihi(ad).map(tarih -> tarih.isBefore(sinir)).orElse(false);
  }

  /** Ad sonundaki zaman damgasını okur: ..._20261114_232219_575 → 14.11.2026 23:22:19. */
  private static Optional<LocalDateTime> adTarihi(String ad) {
    Matcher eslesme = AD_TARIHI.matcher(ad);
    if (!eslesme.find()) {
      return Optional.empty();
    }
    try {
      return Optional.of(LocalDateTime.parse(eslesme.group(1), AD_TARIH_BICIMI));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  /** Kapalı portaldaki Açık Veri Portalı adresi (ör. http://host:port/opendata). */
  private static String acikVeriAdresi() {
    return URI.create(ConfigManager.get("base.url")).resolve("opendata").toString();
  }

  /**
   * Hata sonrası açık kalan pencereyi kapatıp Açık Veri Portalı'na döner; sonraki kayıt temiz
   * başlar.
   */
  private static void ekraniToparla(Page aktifPage) {
    try {
      aktifPage.keyboard().press("Escape");
      aktifPage.navigate(acikVeriAdresi());
    } catch (RuntimeException e) {
      ReportManager.warn("Temizlik ekranı toparlanamadı: " + e.getMessage());
    }
  }

  /** cleanup.min.age.hours ayarını okur; geçersiz veya 1'den küçükse varsayılanı döndürür. */
  private static int minimumSaat() {
    String deger =
            ConfigManager.getOrDefault(
                    "cleanup.min.age.hours", String.valueOf(VARSAYILAN_MINIMUM_SAAT));
    try {
      int saat = Integer.parseInt(deger.trim());
      return saat >= 1 ? saat : VARSAYILAN_MINIMUM_SAAT;
    } catch (NumberFormatException e) {
      return VARSAYILAN_MINIMUM_SAAT;
    }
  }

  /** Bir ekranda işlenen kayıtların sayısı; her kayıt loga yazılır. */
  private static final class Sayac {

    private int silinen;
    private int arsivlenen;
    private int iptalEdilen;
    private int kapali;
    private int atlanan;

    /** Silinen kaydı sayar ve loga yazar. */
    void sil(String ad) {
      silinen++;
      ReportManager.info("Temizlik: silindi | " + ad);
    }

    /** Arşivlenen kaydı sayar ve loga yazar. */
    void arsivle(String ad) {
      arsivlenen++;
      ReportManager.info("Temizlik: arşivlendi | " + ad);
    }

    /** İptal edilen kaydı sayar ve loga yazar. */
    void iptal(String ad) {
      iptalEdilen++;
      ReportManager.info("Temizlik: iptal edildi | " + ad);
    }

    /** Zaten kapalı olduğu için dokunulmayan kaydı sayar (Arşivlendi, iptal edilmiş vb.). */
    void kapali(String ad, String durum) {
      kapali++;
      ReportManager.info("Temizlik: zaten kapalı, dokunulmadı | " + ad + " | " + durum);
    }

    /** Atlanan kaydı sebebiyle sayar ve loga yazar. */
    void atla(String ad, String sebep) {
      atlanan++;
      ReportManager.warn("Temizlik: atlandı | " + ad + " | " + sebep);
    }

    @Override
    public String toString() {
      StringBuilder ozet = new StringBuilder(silinen + " silindi");
      if (arsivlenen > 0) {
        ozet.append(", ").append(arsivlenen).append(" arşivlendi");
      }
      if (iptalEdilen > 0) {
        ozet.append(", ").append(iptalEdilen).append(" iptal edildi");
      }
      if (kapali > 0) {
        ozet.append(", ").append(kapali).append(" zaten kapalı");
      }
      return ozet.append(", ").append(atlanan).append(" atlandı").toString();
    }
  }
}