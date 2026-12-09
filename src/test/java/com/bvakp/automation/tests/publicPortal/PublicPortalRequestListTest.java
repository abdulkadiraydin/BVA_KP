package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage.TalepKarti;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage.TalepOzeti;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage.Yorum;
import com.bvakp.automation.reporting.ReportManager;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Kamuya açık portalda Veri Talepleri genel listesi testleri; oturum açmadan çalışır.
 *
 * <p>Portalda zaten bulunan taleplerle çalışır, talep oluşturmaz. Sayılar ekrandan okunur.
 */
public class PublicPortalRequestListTest extends BaseTest {

  /** Ziyaretçinin gördüğü durum sekmeleri, ekrandaki sırayla. */
  private static final List<String> ZIYARETCI_SEKMELERI =
          List.of("Tümü", "Talep kabul edildi", "Veri erişime hazır", "Talep reddedildi");

  /** Hiçbir talep başlığı ya da amacıyla eşleşmeyecek arama metni. */
  private static final String ESLESMEYEN_ARAMA = "qzxwvykjh";
  private static final Locale TR = Locale.forLanguageTag("tr");
  private static final String REDDEDILDI = "Talep reddedildi";
  private static final String RET_NOTU = "Talep uygun bulunmamıştır";

  /** Genel listeyi oturumsuz açar. */
  private PublicPortalRequestListPage listeAcma() {
    PublicPortalRequestListPage liste = new PublicPortalRequestListPage(page());
    ReportManager.step("Veri Talepleri oturum açmadan açılıyor.");
    liste.listeyiAcma();
    return liste;
  }

  /**
   * Veri Talepleri listesinin oturum açmadan görüntülendiğini, ziyaretçiye yalnız sonuçlanmış durum
   * sekmelerinin gösterildiğini ve "Veri Talebi Oluştur"un girişe yönlendirdiğini doğrular.
   */
  @Test
  public void listeOturumsuzAcilir() {
    PublicPortalRequestListPage liste = listeAcma();

    List<String> sekmeler = liste.durumSekmeleriniOkuma();
    int toplam = liste.talepSayisiOkuma();
    ReportManager.info("Sekmeler: " + sekmeler + " | Toplam: " + toplam);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(sekmeler, ZIYARETCI_SEKMELERI, "Ziyaretçinin gördüğü durum sekmeleri");
    soft.assertTrue(toplam > 0, "Listede talep yok.");
    soft.assertFalse(liste.kartlariOkuma().isEmpty(), "Listede talep kartı yok.");
    soft.assertTrue(
            liste.talepOlusturAdresiOkuma().startsWith("/user/login"),
            "Veri Talebi Oluştur girişe yönlendirmiyor: " + liste.talepOlusturAdresiOkuma());
    soft.assertAll();

    ReportManager.pass("Veri Talepleri oturumsuz açılıyor: " + toplam + " talep.");
  }

  /** Ziyaretçinin seçebildiği durum sekmeleri (Tümü hariç). */
  @DataProvider(name = "durumSekmeleri")
  public Object[][] durumSekmeleri() {
    return new Object[][] {{"Talep kabul edildi"}, {"Veri erişime hazır"}, {"Talep reddedildi"}};
  }

  /**
   * Durum sekmesinin yalnız o durumdaki talepleri listelediğini ve talep sayısını güncellediğini
   * doğrular.
   */
  @Test(dataProvider = "durumSekmeleri")
  public void durumSekmesiFiltreler(String sekme) {
    PublicPortalRequestListPage liste = listeAcma();
    int tumu = liste.talepSayisiOkuma();

    ReportManager.step("Durum sekmesi açılıyor: " + sekme);
    liste.durumSekmesiAcma(sekme);
    int sayi = liste.talepSayisiOkuma();
    List<TalepKarti> kartlar = liste.kartlariOkuma();
    ReportManager.info(sekme + ": " + sayi + " talep (Tümü: " + tumu + ")");

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(sayi > 0 && sayi < tumu, sekme + " sayısı güncellenmedi: " + sayi);
    List<TalepKarti> farkliDurumdakiler =
            kartlar.stream().filter(kart -> !kart.durum().equals(sekme)).toList();
    soft.assertTrue(
            farkliDurumdakiler.isEmpty(),
            sekme + " sekmesinde başka durumdaki talepler var: " + farkliDurumdakiler);
    soft.assertAll();

    ReportManager.pass(sekme + " sekmesi yalnız o durumdaki talepleri listeliyor: " + sayi);
  }

  /**
   * Başlıkla aramanın o talebi bulduğunu ve talep sayısını güncellediğini; eşleşmeyen aramada
   * listenin boş kaldığını doğrular.
   */
  @Test
  public void talepBasligiylaAranir() {
    PublicPortalRequestListPage liste = listeAcma();
    int tumu = liste.talepSayisiOkuma();

    // Otomasyon talep başlıkları zaman damgalı ve tekildir.
    String baslik =
            liste.kartlariOkuma().stream()
                    .map(TalepKarti::baslik)
                    .filter(ad -> ad.startsWith("otomasyon_talep_2"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Listede aranacak otomasyon talebi yok."));

    ReportManager.step("Başlıkla aranıyor: " + baslik);
    liste.talepArama(baslik);
    List<TalepKarti> sonuclar = liste.kartlariOkuma();
    ReportManager.info("Sonuç: " + liste.talepSayisiOkuma() + " | " + sonuclar);

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            sonuclar.stream().anyMatch(kart -> kart.baslik().equals(baslik)),
            "Aranan talep sonuçlarda yok: " + baslik);
    soft.assertTrue(liste.talepSayisiOkuma() < tumu, "Arama sonrası talep sayısı güncellenmedi.");

    ReportManager.step("Eşleşmeyen ifadeyle aranıyor: " + ESLESMEYEN_ARAMA);
    liste.talepArama(ESLESMEYEN_ARAMA);
    soft.assertTrue(liste.kartlariOkuma().isEmpty(), "Eşleşmeyen aramada talep listelendi.");
    soft.assertAll();

    ReportManager.pass("Başlıkla arama talebi buluyor; eşleşmeyen arama boş dönüyor.");
  }

  /**
   * Talep amacında geçen bir ifadeyle aramanın o talebi bulduğunu doğrular. Aranan kelimeler
   * başlıkta geçmeyenlerden seçilir; böylece eşleşmenin amaçtan geldiği kesinleşir.
   */
  @Test
  public void talepAmaciylaAranir() {
    PublicPortalRequestListPage liste = listeAcma();

    TalepOzeti talep =
            liste.kartOzetleriniOkuma().stream()
                    .filter(kart -> !amactanArama(kart).isEmpty())
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Listede amacı olan talep yok."));
    String arama = amactanArama(talep);

    ReportManager.step("Amaçtaki ifadeyle aranıyor: " + arama + " | Talep: " + talep.baslik());
    liste.talepArama(arama);
    List<TalepOzeti> sonuclar = liste.kartOzetleriniOkuma();
    ReportManager.info("Sonuç: " + liste.talepSayisiOkuma() + " talep");

    Assert.assertTrue(
            sonuclar.stream().anyMatch(kart -> kart.baslik().equals(talep.baslik())),
            "Amaçla aranan talep sonuçlarda yok: " + talep.baslik());

    ReportManager.pass("Amaçtaki ifadeyle arama talebi buluyor: " + arama);
  }

  /** Amaçta geçen, başlıkta geçmeyen ve 3 harften uzun ilk üç kelime. */
  private static String amactanArama(TalepOzeti kart) {
    String baslik = kart.baslik().toLowerCase(TR);
    return Arrays.stream(kart.amac().replaceAll("[^\\p{L}\\p{N} ]", " ").split("\\s+"))
            .filter(kelime -> kelime.length() > 3 && !baslik.contains(kelime.toLowerCase(TR)))
            .limit(3)
            .collect(Collectors.joining(" "));
  }

  /**
   * Varsayılan sıralamanın "En yeni" olduğunu; "En eski" seçilince talep sayısı değişmeden listenin
   * ters sırayla geldiğini doğrular.
   */
  @Test
  public void siralamaDegistirilir() {
    PublicPortalRequestListPage liste = listeAcma();
    int toplam = liste.talepSayisiOkuma();
    List<String> enYeniler = liste.kartlariOkuma().stream().map(TalepKarti::baslik).toList();

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(liste.seciliSiralamaOkuma(), "En yeni", "Varsayılan sıralama");

    ReportManager.step("Sıralama değiştiriliyor: En eski");
    liste.siralamaSecme("En eski");
    List<String> enEskiler = liste.kartlariOkuma().stream().map(TalepKarti::baslik).toList();
    ReportManager.info("En yeni ilk: " + enYeniler.get(0) + " | En eski ilk: " + enEskiler.get(0));

    soft.assertEquals(liste.seciliSiralamaOkuma(), "En eski", "Seçili sıralama");
    soft.assertTrue(page().url().contains("sort=oldest"), "Adreste sort=oldest yok: " + page().url());
    soft.assertEquals(liste.talepSayisiOkuma(), toplam, "Sıralama talep sayısını değiştirdi.");
    soft.assertFalse(
            enYeniler.contains(enEskiler.get(0)),
            "En eski sıralamadaki ilk talep, en yeni sıralamanın ilk sayfasında da var.");
    soft.assertAll();

    ReportManager.pass("Talep listesi seçilen sıralamaya göre yeniden sıralanıyor.");
  }

  /**
   * Reddedilen bir talebin detayına oturum açmadan erişildiğini; ret durumunun ve yönetici
   * yorumlarının okunabildiğini, ziyaretçiye yorum yazma alanı ve yönetim düğmeleri
   * sunulmadığını doğrular.
   */
  @Test
  public void reddedilenTalepDetayiAcilir() {
    PublicPortalRequestListPage liste = listeAcma();

    ReportManager.step("Durum sekmesi açılıyor: " + REDDEDILDI);
    liste.durumSekmesiAcma(REDDEDILDI);
    TalepOzeti talep =
            liste.kartOzetleriniOkuma().stream()
                    .filter(kart -> kart.yorumSayisi() > 0)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Yorumu olan reddedilmiş talep yok."));

    ReportManager.step("Reddedilen talebin detayı açılıyor: " + talep.baslik());
    liste.talepDetayiAcma(talep.baslik());
    List<Yorum> yorumlar = liste.yorumlariOkuma();
    ReportManager.info("Yorumlar: " + yorumlar);

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            liste.detayBasligiGorunurMu(talep.baslik()), "Talep detayı oturumsuz açılmadı.");
    soft.assertEquals(liste.detayDurumuOkuma(), REDDEDILDI, "Detaydaki durum");
    soft.assertTrue(liste.detayDurumNotuOkuma().startsWith(RET_NOTU), "Ret notu görünmüyor.");
    soft.assertEquals(yorumlar.size(), talep.yorumSayisi(), "Yorum sayısı karttakiyle aynı değil.");
    soft.assertTrue(
            yorumlar.stream().noneMatch(yorum -> yorum.metin().isEmpty()), "Boş yorum var.");
    soft.assertFalse(liste.yorumAlaniVarMi(), "Ziyaretçiye yorum yazma alanı gösteriliyor.");
    soft.assertFalse(liste.yonetimDugmesiVarMi(), "Ziyaretçiye yönetim düğmeleri gösteriliyor.");
    soft.assertTrue(liste.yoneticiYorumNotuVarMi(), "Yorumları yöneticilerin yazdığı notu yok.");
    soft.assertAll();

    ReportManager.pass("Reddedilen talep detayı oturumsuz açılıyor; yönetici yorumu okunuyor.");
  }
}