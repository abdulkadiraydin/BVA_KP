package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRequestListPage.TalepKarti;
import com.bvakp.automation.reporting.ReportManager;
import java.util.List;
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
}
