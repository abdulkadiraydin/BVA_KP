package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.pages.publicPortal.PublicPortalApiDocPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage.SonucKarti;
import com.bvakp.automation.reporting.ReportManager;
import java.util.*;
import java.util.function.Function;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Kamuya açık portalda kategori listesi, Veri Setleri filtreleri, sıralama ve arama testleri.
 *
 * <p>Portalda zaten yayında olan veri setleriyle çalışır; veri seti oluşturmaz. Beklenen sayılar
 * ekrandan okunur, sabit değer kullanılmaz.
 */
public class PublicPortalSearchTest extends AvpBaseTest {

  /** Hiçbir veri setiyle eşleşmeyecek arama metni. */
  private static final String ESLESMEYEN_ARAMA = "qzxwvykjh";

  /** Türkçe alfabe; portal başlıkları bu sırayla dizer. */
  private static final String TURKCE_ALFABE = "abcçdefgğhıijklmnoöpqrsştuüvwxyz";

  private static final Locale TR = Locale.forLanguageTag("tr");

  /**
   * Portalın ad sıralaması: Türkçe alfabe, büyük/küçük harf ayrımı yok, boşluk ve noktalama
   * işaretleri ("/", "-", "_") yok sayılır; rakamlar harflerden önce gelir.
   */
  private static final Comparator<String> TURKCE_SIRA = PublicPortalSearchTest::turkceKarsilastir;

  /**
   * Filtre başlığı → kartta görünen değer(ler). Kartta görünmeyen filtrelerde (Etiket, Lisans)
   * kayıt yoktur; onlar yalnız filtre panelindeki sayıyla doğrulanır.
   */
  private static final Map<String, Function<SonucKarti, List<String>>> KARTTAKI_DEGER =
          Map.of(
                  "Kategori", kart -> List.of(kart.kategori()),
                  "Organizasyon", kart -> List.of(kart.organizasyon()),
                  "Format", SonucKarti::formatlar);

  /** API dokümantasyonunda bulunması gereken bölümler. */
  private static final List<String> API_DOKUMAN_BOLUMLERI =
          List.of(
                  "Temel adres",
                  "Veri sorgulama — datastore_search",
                  "Çalışan örnekler",
                  "Yanıt şeması",
                  "Tüm veriyi indirme",
                  "Kullanım sınırları",
                  "Katalog sorgulama");

  /** datastore_search için belgelenmesi gereken parametreler. */
  private static final List<String> API_PARAMETRELERI =
          List.of("resource_id", "limit", "offset", "sort", "filters", "q");

  // ------------------------------------------------------------------
  // Ana sayfa kategorileri
  // ------------------------------------------------------------------

  /**
   * Ana sayfada veri setlerinin kategoriler altında sayılarıyla listelendiğini ve kategori kartının
   * o kategorideki veri setlerini açtığını doğrular.
   */
  @Test
  public void anaSayfaKategorileriListelenir() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    ReportManager.step("Ana sayfadaki kategoriler okunuyor.");
    arama.portaliAcma();
    Map<String, Integer> kategoriler = arama.anaSayfaKategorileriniOkuma();
    Assert.assertFalse(kategoriler.isEmpty(), "Ana sayfada kategori yok.");

    SoftAssert soft = new SoftAssert();
    kategoriler.forEach(
            (ad, sayi) -> soft.assertTrue(sayi > 0, ad + " kategorisinde veri seti sayısı 0."));

    Map.Entry<String, Integer> ilk = kategoriler.entrySet().iterator().next();
    ReportManager.step("Kategori kartı açılıyor: " + ilk.getKey());
    arama.anaSayfaKategorisiAcma(ilk.getKey());

    soft.assertEquals(arama.sonucSayisiOkuma(), (int) ilk.getValue(), "Kategori sonuç sayısı");
    soft.assertTrue(
            arama.sonucKartlariniOkuma().stream()
                    .allMatch(kart -> kart.kategori().equals(ilk.getKey())),
            "Listede başka kategoriden veri seti var.");
    soft.assertAll();

    ReportManager.pass("Ana sayfada " + kategoriler.size() + " kategori listeleniyor.");
  }

  // ------------------------------------------------------------------
  // Filtreler ve sıralama
  // ------------------------------------------------------------------

  @DataProvider(name = "filtreler")
  public Object[][] filtreler() {
    return new Object[][] {{"Kategori"}, {"Etiket"}, {"Organizasyon"}, {"Format"}, {"Lisans"}};
  }

  /**
   * Veri Setleri'nde filtrenin toplam sayıyı güncellediğini ve yalnız seçilen kritere uyan veri
   * setlerini listelediğini doğrular.
   */
  @Test(dataProvider = "filtreler")
  public void filtreIleListelenir(String filtre) {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    ReportManager.step("Veri Setleri sayfası açılıyor | Filtre: " + filtre);
    arama.veriSetleriSayfasiniAcma();
    int toplam = arama.sonucSayisiOkuma();
    Map<String, Integer> secenekler = arama.filtreSecenekleriniOkuma(filtre);
    Assert.assertFalse(secenekler.isEmpty(), filtre + " filtresinde seçenek yok.");

    // Sayının güncellendiği görülsün diye toplamdan küçük sayılı seçenek tercih edilir.
    Map.Entry<String, Integer> secilen =
            secenekler.entrySet().stream()
                    .filter(secenek -> secenek.getValue() < toplam)
                    .findFirst()
                    .orElse(secenekler.entrySet().iterator().next());

    ReportManager.step(
            filtre + " seçiliyor: " + secilen.getKey() + " (" + secilen.getValue() + ")");
    arama.filtreSecme(filtre, secilen.getKey());

    int sonuc = arama.sonucSayisiOkuma();
    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            sonuc, (int) secilen.getValue(), "Sonuç sayısı filtredeki sayıyla aynı değil.");
    if (secilen.getValue() < toplam) {
      soft.assertTrue(sonuc < toplam, "Toplam veri seti sayısı güncellenmedi: " + sonuc);
    }
    soft.assertEquals(
            arama.filtreSecenekleriniOkuma(filtre).get(secilen.getKey()),
            Integer.valueOf(sonuc),
            "Sonuçların hepsi seçilen " + filtre + " değerini taşımıyor.");

    Function<SonucKarti, List<String>> karttaki = KARTTAKI_DEGER.get(filtre);
    if (karttaki != null) {
      List<String> uymayanlar = new ArrayList<>();
      for (SonucKarti kart : arama.sonucKartlariniOkuma()) {
        if (!karttaki.apply(kart).contains(secilen.getKey())) {
          uymayanlar.add(kart.baslik() + " " + karttaki.apply(kart));
        }
      }
      soft.assertTrue(uymayanlar.isEmpty(), "Kritere uymayan kartlar: " + uymayanlar);
    }
    soft.assertAll();

    ReportManager.pass(
            filtre + " filtresi çalışıyor: " + secilen.getKey() + " | " + toplam + " → " + sonuc);
  }

  /** Sırala menüsünde ada göre A-Z ve Z-A seçilince listenin buna göre sıralandığını doğrular. */
  @Test
  public void siralamaDegistirilir() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    ReportManager.step("Veri Setleri sayfası açılıyor.");
    arama.veriSetleriSayfasiniAcma();

    SoftAssert soft = new SoftAssert();

    ReportManager.step("Ada göre A-Z sıralanıyor.");
    arama.siralamaSecme("Ada Göre (A-Z)");
    List<String> artan = basliklar(arama);
    soft.assertEquals(siraBozulmasi(artan, TURKCE_SIRA), "", "A-Z sıralı değil.");

    ReportManager.step("Ada göre Z-A sıralanıyor.");
    arama.siralamaSecme("Ada Göre (Z-A)");
    List<String> azalan = basliklar(arama);
    soft.assertEquals(siraBozulmasi(azalan, TURKCE_SIRA.reversed()), "", "Z-A sıralı değil.");
    soft.assertNotEquals(azalan, artan, "Sıralama değiştiği halde liste aynı kaldı.");
    soft.assertAll();

    ReportManager.pass("Sıralama değiştirildi ve liste yeniden sıralandı.");
  }

  // ------------------------------------------------------------------
  // Arama
  // ------------------------------------------------------------------

  /** Eşleşmeyen aramada bilgilendirme mesajının çıktığını ve listede kart olmadığını doğrular. */
  @Test
  public void eslesmeyenAramaMesajGosterir() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    ReportManager.step("Eşleşmeyen kelimeyle aranıyor: " + ESLESMEYEN_ARAMA);
    arama.portaliAcma();
    arama.veriSetiArama(ESLESMEYEN_ARAMA);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(arama.sonucSayisiOkuma(), 0, "Sonuç sayısı 0 değil.");
    soft.assertTrue(
            arama.sonucBulunamadiMesajiVarMi(),
            "'Aramanızla eşleşen veri seti bulunamadı.' mesajı görünmüyor.");
    soft.assertEquals(arama.sonucKartiSayisi(), 0, "Listede veri seti kartı var.");
    soft.assertAll();

    ReportManager.pass("Eşleşmeyen aramada bilgilendirme mesajı gösteriliyor.");
  }

  // ------------------------------------------------------------------
  // Çoklu filtre
  // ------------------------------------------------------------------

  /**
   * Kategori grubundan iki kategori seçilebildiğini ve listede yalnız bu iki kategorinin veri
   * setlerinin, ikisinin toplamı kadar listelendiğini doğrular (aynı grupta OR).
   */
  @Test
  public void cokluKategoriFiltrelenir() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    arama.veriSetleriSayfasiniAcma();
    int toplam = arama.sonucSayisiOkuma();
    List<Map.Entry<String, Integer>> secilenler =
            toplamdanKucukler(arama.filtreSecenekleriniOkuma("Kategori"), toplam).stream()
                    .sorted(Map.Entry.comparingByValue())
                    .limit(2)
                    .toList();
    Assert.assertEquals(secilenler.size(), 2, "Seçilebilecek iki kategori yok.");

    for (Map.Entry<String, Integer> kategori : secilenler) {
      ReportManager.step(
              "Kategori seçiliyor: " + kategori.getKey() + " (" + kategori.getValue() + ")");
      arama.filtreTiklama("Kategori", kategori.getKey());
    }

    int a = secilenler.get(0).getValue();
    int b = secilenler.get(1).getValue();
    int sonuc = arama.sonucSayisiOkuma();
    Set<String> kategoriler = Set.of(secilenler.get(0).getKey(), secilenler.get(1).getKey());
    ReportManager.info("Sonuç: " + sonuc + " | Beklenen: " + Math.max(a, b) + " – " + (a + b));

    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            sonuc >= Math.max(a, b) && sonuc <= a + b,
            "İki kategoride " + sonuc + " sonuç var; " + Math.max(a, b) + " – " + (a + b) + " olmalı.");
    List<String> disarida =
            arama.sonucKartlariniOkuma().stream()
                    .filter(kart -> !kategoriler.contains(kart.kategori()))
                    .map(kart -> kart.baslik() + " [" + kart.kategori() + "]")
                    .toList();
    soft.assertTrue(disarida.isEmpty(), "Seçilmeyen kategoriden veri setleri var: " + disarida);
    soft.assertAll();

    ReportManager.pass("İki kategori birlikte seçildi: " + sonuc + " veri seti listelendi.");
  }

  /**
   * Farklı filtre gruplarından (Kategori ve Lisans) birlikte seçim yapılabildiğini ve seçimlerin
   * birlikte (AND) uygulandığını doğrular: Kategori seçilince Lisans seçenekleri o kategoriye
   * daralır, ikisi birlikte seçilince sonuç ikisini de karşılayanlar kadardır. Bir seçim
   * kaldırılınca liste ve toplam sayı güncellenir.
   */
  @Test
  public void farkliGruplarBirlikteUygulanir() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    arama.veriSetleriSayfasiniAcma();
    int toplam = arama.sonucSayisiOkuma();
    Map.Entry<String, Integer> kategori =
            toplamdanKucukler(arama.filtreSecenekleriniOkuma("Kategori"), toplam).stream()
                    .max(Map.Entry.comparingByValue())
                    .orElseThrow(() -> new AssertionError("Seçilebilecek kategori yok."));

    ReportManager.step(
            "Kategori seçiliyor: " + kategori.getKey() + " (" + kategori.getValue() + ")");
    arama.filtreTiklama("Kategori", kategori.getKey());
    int kategoriSonucu = arama.sonucSayisiOkuma();

    // Lisans sayıları artık yalnız seçili kategorideki veri setlerine göre (AND) gösterilir.
    Map<String, Integer> lisanslar = arama.filtreSecenekleriniOkuma("Lisans");
    Assert.assertFalse(lisanslar.isEmpty(), "Kategori seçilince Lisans seçeneği kalmadı.");
    Map.Entry<String, Integer> lisans =
            lisanslar.entrySet().stream().min(Map.Entry.comparingByValue()).orElseThrow();

    ReportManager.step("Lisans seçiliyor: " + lisans.getKey() + " (" + lisans.getValue() + ")");
    arama.filtreTiklama("Lisans", lisans.getKey());
    int ikiFiltre = arama.sonucSayisiOkuma();
    ReportManager.info(
            "Kategori: " + kategoriSonucu + " | + Lisans: " + ikiFiltre + " | Tümü: " + toplam);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            ikiFiltre,
            (int) lisans.getValue(),
            "İki filtrede sonuç, Lisans seçeneğinin kategori içindeki sayısı kadar olmalı.");
    soft.assertTrue(
            ikiFiltre <= kategoriSonucu, "İkinci filtre listeyi genişletti: " + ikiFiltre);
    List<String> disarida =
            arama.sonucKartlariniOkuma().stream()
                    .filter(kart -> !kart.kategori().equals(kategori.getKey()))
                    .map(kart -> kart.baslik() + " [" + kart.kategori() + "]")
                    .toList();
    soft.assertTrue(disarida.isEmpty(), "Seçilmeyen kategoriden veri setleri var: " + disarida);

    ReportManager.step("Lisans seçimi kaldırılıyor: " + lisans.getKey());
    arama.filtreTiklama("Lisans", lisans.getKey());
    soft.assertEquals(
            arama.sonucSayisiOkuma(),
            kategoriSonucu,
            "Lisans kaldırılınca sonuç yeniden kategorininki kadar olmalı.");
    soft.assertAll();

    ReportManager.pass(
            "Farklı gruplar birlikte uygulanıyor: " + kategoriSonucu + " → " + ikiFiltre + " sonuç.");
  }

  // ------------------------------------------------------------------
  // Sıralama ve görünüm
  // ------------------------------------------------------------------

  /** Veri Setleri sayfası açıldığında "Sırala" alanında "En Güncel" seçili olduğunu doğrular. */
  @Test
  public void varsayilanSiralamaEnGuncel() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    arama.veriSetleriSayfasiniAcma();
    String siralama = arama.siralamaSecimiOkuma();
    ReportManager.info("Varsayılan sıralama: " + siralama);
    Assert.assertEquals(siralama, "En Güncel", "Varsayılan sıralama");

    ReportManager.pass("Varsayılan sıralama En Güncel.");
  }

  /**
   * Arama ve kategori filtresi uygulanmışken liste → ızgara (kart) → liste görünümüne geçildiğinde
   * görünümün değiştiğini, arama/filtre kriterlerinin ve sonuçların korunduğunu doğrular.
   */
  @Test
  public void gorunumDegisinceKriterKorunur() {
    PublicPortalSearchPage arama = new PublicPortalSearchPage(page());

    arama.veriSetleriSayfasiniAcma();
    String kategori = arama.filtreSecenekleriniOkuma("Kategori").keySet().iterator().next();
    ReportManager.step("Kategori seçiliyor ve sonuçlarda aranıyor: " + kategori + " / otomasyon");
    arama.filtreTiklama("Kategori", kategori);
    arama.sonuclarIcindeArama("otomasyon");

    int sonuc = arama.sonucSayisiOkuma();
    List<String> basliklar = basliklar(arama);
    String kriterler = arama.adresParametreleri();
    ReportManager.info("Kriterler: " + kriterler + " | Sonuç: " + sonuc);
    Assert.assertTrue(sonuc > 0, "Arama ve filtreyle sonuç yok.");
    Assert.assertEquals(arama.gorunumOkuma(), "list", "Varsayılan görünüm liste olmalı.");

    SoftAssert soft = new SoftAssert();
    for (String gorunum : List.of("grid", "list")) {
      ReportManager.step("Görünüm değiştiriliyor: " + gorunum);
      arama.gorunumSecme(gorunum);
      soft.assertEquals(arama.gorunumOkuma(), gorunum, "Görünüm değişmedi.");
      soft.assertTrue(
              arama.adresParametreleri().contains("groups=")
                      && arama.adresParametreleri().contains("q=otomasyon"),
              gorunum + " görünümünde arama/filtre kriteri kayboldu: " + arama.adresParametreleri());
      soft.assertEquals(arama.sonucSayisiOkuma(), sonuc, gorunum + " görünümünde sonuç sayısı");
      soft.assertEquals(basliklar(arama), basliklar, gorunum + " görünümünde liste değişti.");
    }
    soft.assertAll();

    ReportManager.pass(
            "Görünüm değişti, arama ve filtre kriterleri korundu (" + sonuc + " sonuç).");
  }

  // ------------------------------------------------------------------
  // Yardımcılar
  // ------------------------------------------------------------------

  /** Sonuç listesindeki kart başlıkları (ekrandaki sırayla). */
  private static List<String> basliklar(PublicPortalSearchPage arama) {
    return arama.sonucKartlariniOkuma().stream().map(SonucKarti::baslik).toList();
  }

  /** Listede sırası bozulan ilk ardışık ikiliyi döndürür; liste sıralıysa boş metin. */
  private static String siraBozulmasi(List<String> liste, Comparator<String> sira) {
    for (int i = 1; i < liste.size(); i++) {
      if (sira.compare(liste.get(i - 1), liste.get(i)) > 0) {
        return "[" + (i - 1) + "] " + liste.get(i - 1) + " > [" + i + "] " + liste.get(i);
      }
    }
    return "";
  }

  /** Sayısı toplamdan küçük (seçilince listeyi gerçekten daraltan) filtre seçenekleri. */
  private static List<Map.Entry<String, Integer>> toplamdanKucukler(
          Map<String, Integer> secenekler, int toplam) {
    return secenekler.entrySet().stream().filter(s -> s.getValue() < toplam).toList();
  }

  /** İki başlığı harf harf Türkçe alfabe sırasıyla karşılaştırır. */
  private static int turkceKarsilastir(String a, String b) {
    String x = sadelestir(a);
    String y = sadelestir(b);
    for (int i = 0; i < Math.min(x.length(), y.length()); i++) {
      int fark = karakterSirasi(x.charAt(i)) - karakterSirasi(y.charAt(i));
      if (fark != 0) {
        return fark;
      }
    }
    return x.length() - y.length();
  }

  /**
   * Küçük harfe çevirir, şapkalı harfleri (â, î, û) düz harfe indirir; harf ve rakam dışındaki her
   * şeyi (boşluk, noktalama) atar.
   */
  private static String sadelestir(String metin) {
    return metin
            .toLowerCase(TR)
            .replace('â', 'a')
            .replace('î', 'i')
            .replace('û', 'u')
            .replaceAll("[^\\p{L}\\p{N}]", "");
  }

  /** Harflerin alfabedeki yeri; harf dışı işaretler karakter koduyla harflerden önce gelir. */
  private static int karakterSirasi(char karakter) {
    int yer = TURKCE_ALFABE.indexOf(karakter);
    return yer < 0 ? karakter : 1_000 + yer;
  }

  // ------------------------------------------------------------------
  // API dokümantasyonu
  // ------------------------------------------------------------------

  /**
   * Üst menüden API dokümantasyonunun açıldığını; temel adres, uç nokta bölümleri, parametreler ve
   * çalışan örneklerin görüntülendiğini doğrular.
   */
  @Test
  public void apiDokumantasyonuGoruntulenir() {
    PublicPortalApiDocPage dokuman = new PublicPortalApiDocPage(page());

    ReportManager.step("Üst menüden API dokümantasyonu açılıyor.");
    dokuman.menudenAcma();
    Assert.assertTrue(dokuman.sayfaAcikMi(), "API Dokümantasyonu sayfası açılmadı.");

    ReportManager.step("Bölümler, parametreler ve örnekler kontrol ediliyor.");
    SoftAssert soft = new SoftAssert();
    soft.assertTrue(
            dokuman.bolumBasliklariniOkuma().containsAll(API_DOKUMAN_BOLUMLERI),
            "Eksik bölüm var: " + dokuman.bolumBasliklariniOkuma());
    soft.assertTrue(
            dokuman.temelAdresOkuma().endsWith("/api/3/action/"),
            "Temel adres beklenen biçimde değil: " + dokuman.temelAdresOkuma());
    soft.assertTrue(
            dokuman.sorguParametreleriniOkuma().containsAll(API_PARAMETRELERI),
            "Eksik parametre var: " + dokuman.sorguParametreleriniOkuma());
    List<String> ornekler = dokuman.ornekleriOkuma();
    soft.assertFalse(ornekler.isEmpty(), "Çalışan örnek yok.");
    soft.assertTrue(
            ornekler.stream().allMatch(ornek -> ornek.contains("datastore_search")),
            "datastore_search içermeyen örnek var.");
    soft.assertAll();

    ReportManager.pass(
            "API dokümantasyonu görüntüleniyor: "
                    + ornekler.size()
                    + " örnek, "
                    + dokuman.sorguParametreleriniOkuma().size()
                    + " parametre.");
  }
}