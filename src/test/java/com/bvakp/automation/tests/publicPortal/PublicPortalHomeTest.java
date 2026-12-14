package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.pages.publicPortal.PublicPortalDataSetPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalHomePage;
import com.bvakp.automation.pages.publicPortal.PublicPortalHomePage.OneCikanKart;
import com.bvakp.automation.pages.publicPortal.PublicPortalSearchPage;
import com.bvakp.automation.reporting.ReportManager;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Kamuya açık portal ana sayfası testleri: üst bölüm, istatistikler, kategoriler, öne çıkan veri
 * setleri ve alt bölüm bağlantıları.
 *
 * <p>Oturum açmadan çalışır; portalda zaten yayında olan veri setlerini kullanır. Sayılar ekrandan
 * okunur, sabit değer kullanılmaz.
 */
public class PublicPortalHomeTest extends AvpBaseTest {

  /** Ana menüde beklenen bağlantılar, ekrandaki sırayla. */
  private static final List<String> MENU =
          List.of("Ana Sayfa", "Veri Setleri", "Veri Talepleri", "API", "Hakkında");

  /** İstatistik kartlarında beklenen etiketler, ekrandaki sırayla. */
  private static final List<String> ISTATISTIKLER =
          List.of("Veri Seti", "Kategori", "Kurum", "İndirme", "API Çağrısı");

  /** İstatistik değeri: "65", "2,3B" (bin), "1,2M" (milyon). */
  private static final Pattern ISTATISTIK_DEGERI = Pattern.compile("^\\d+(,\\d+)?[BMK]?$");

  /** "Nasıl Çalışır?" bölümündeki adım başlıkları, ekrandaki sırayla. */
  private static final List<String> NASIL_CALISIR = List.of("Arayın", "İnceleyin", "Kullanın");

  /** Karttaki tarih: "8 Ara 2026". */
  private static final Pattern KART_TARIHI = Pattern.compile("^\\d{1,2} \\p{L}{3} \\d{4}$");

  /** Karttaki indirme sayısı: "2 indirme". */
  private static final Pattern KART_INDIRME = Pattern.compile("^\\d+ indirme$");

  /** Ana sayfayı açar. */
  private PublicPortalHomePage anaSayfaAcma() {
    PublicPortalHomePage anaSayfa = new PublicPortalHomePage(page());
    ReportManager.step("Portal ana sayfası açılıyor.");
    anaSayfa.anaSayfaAcma();
    return anaSayfa;
  }

  /**
   * Üst bölümde TCDD logosunun ve "Açık Veri Portalı" başlığının, ana menüde de beklenen
   * bağlantıların görüntülendiğini doğrular.
   */
  @Test
  public void ustBolumGoruntulenir() {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();

    ReportManager.step("Logo ve başlık doğrulanıyor.");
    SoftAssert soft = new SoftAssert();
    soft.assertTrue(anaSayfa.logoGorunurMu(), "TCDD logosu görünmüyor.");
    soft.assertEquals(
            anaSayfa.markaBasliklariniOkuma(),
            List.of("TCDD Taşımacılık A.Ş.", "Açık Veri Portalı"),
            "Logonun yanındaki başlık");

    ReportManager.step("Ana menü bağlantıları doğrulanıyor.");
    Map<String, String> menu = anaSayfa.menuBaglantilariniOkuma();
    ReportManager.info("Ana menü: " + menu);
    soft.assertEquals(List.copyOf(menu.keySet()), MENU, "Ana menü bağlantıları");
    menu.forEach(
            (ad, adres) ->
                    soft.assertTrue(adres != null && !adres.isBlank(), ad + " bağlantısının adresi yok."));
    soft.assertAll();

    ReportManager.pass("Üst bölümde logo, başlık ve menü bağlantıları görüntüleniyor.");
  }

  /**
   * "Nasıl Çalışır?" bölümünde veri setlerini arama, inceleme ve kullanmaya ilişkin üç
   * bilgilendirme adımının sırasıyla ve açıklamalarıyla görüntülendiğini doğrular.
   */
  @Test
  public void nasilCalisirGoruntulenir() {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();

    ReportManager.step("Nasıl Çalışır? bölümü okunuyor.");
    Assert.assertTrue(anaSayfa.nasilCalisirBasligiGorunurMu(), "Nasıl Çalışır? bölümü yok.");
    List<PublicPortalHomePage.NasilCalisirAdimi> adimlar = anaSayfa.nasilCalisirAdimlariniOkuma();
    ReportManager.info("Adımlar: " + adimlar);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            adimlar.stream().map(PublicPortalHomePage.NasilCalisirAdimi::numara).toList(),
            List.of("01", "02", "03"),
            "Adım numaraları");
    soft.assertEquals(
            adimlar.stream().map(PublicPortalHomePage.NasilCalisirAdimi::baslik).toList(),
            NASIL_CALISIR,
            "Adım başlıkları");
    adimlar.forEach(
            adim ->
                    soft.assertFalse(adim.aciklama().isBlank(), adim.baslik() + " adımının açıklaması yok."));
    soft.assertAll();

    ReportManager.pass("Nasıl Çalışır? bölümünde " + adimlar.size() + " adım görüntüleniyor.");
  }

  /**
   * Genel kullanım istatistiklerinin (veri seti, kategori, kurum, indirme, API çağrısı) kartlarda
   * görüntülendiğini ve Kategori sayısının Kategoriler bölümündeki kart sayısıyla aynı olduğunu
   * doğrular.
   */
  @Test
  public void istatistiklerGoruntulenir() {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();

    ReportManager.step("İstatistik kartları okunuyor.");
    Map<String, String> istatistikler = anaSayfa.istatistikleriOkuma();
    ReportManager.info("İstatistikler: " + istatistikler);

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(
            List.copyOf(istatistikler.keySet()), ISTATISTIKLER, "İstatistik kartı etiketleri");
    istatistikler.forEach(
            (etiket, deger) ->
                    soft.assertTrue(
                            ISTATISTIK_DEGERI.matcher(deger).matches(),
                            etiket + " değeri sayı değil: " + deger));

    int kategoriKartlari = anaSayfa.kategoriKartiSayisi();
    soft.assertEquals(
            istatistikler.get("Kategori"),
            String.valueOf(kategoriKartlari),
            "Kategori sayısı Kategoriler bölümündeki kart sayısıyla aynı değil.");
    soft.assertAll();

    ReportManager.pass("Genel kullanım istatistikleri görüntüleniyor.");
  }

  /**
   * Kategoriler bölümündeki "Tümünü gör" bağlantısının Veri Setleri sayfasını açtığını ve orada ana
   * sayfadaki bütün kategorilere erişilebildiğini doğrular.
   */
  @Test
  public void kategorilerTumunuGorAcilir() {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();
    int anaSayfadakiKategoriler = anaSayfa.kategoriKartiSayisi();

    ReportManager.step("Kategoriler → Tümünü gör tıklanıyor.");
    anaSayfa.kategorilerTumunuGorTiklama();

    Map<String, Integer> filtredekiKategoriler =
            new PublicPortalSearchPage(page()).filtreSecenekleriniOkuma("Kategori");
    ReportManager.info("Kategori filtresi: " + filtredekiKategoriler);
    Assert.assertTrue(
            filtredekiKategoriler.size() >= anaSayfadakiKategoriler,
            "Veri Setleri'nde "
                    + filtredekiKategoriler.size()
                    + " kategori var, ana sayfada "
                    + anaSayfadakiKategoriler
                    + ".");

    ReportManager.pass("Tümünü gör ile bütün kategorilere erişiliyor.");
  }

  /**
   * Öne çıkan veri setlerinin kart yapısında (ad, kurum, formatlar, tarih, indirme sayısı)
   * görüntülendiğini ve karta tıklanınca veri setinin detay sayfasının açıldığını doğrular.
   */
  @Test
  public void oneCikanVeriSetleriAcilir() {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();

    ReportManager.step("Öne çıkan veri seti kartları okunuyor.");
    List<OneCikanKart> kartlar = anaSayfa.oneCikanKartlariOkuma();
    ReportManager.info("Öne çıkan kart sayısı: " + kartlar.size());
    Assert.assertFalse(kartlar.isEmpty(), "Öne Çıkan Veri Setleri bölümünde kart yok.");

    SoftAssert soft = new SoftAssert();
    for (OneCikanKart kart : kartlar) {
      soft.assertFalse(kart.baslik().isBlank(), "Kartta veri seti adı yok.");
      soft.assertFalse(kart.kurum().isBlank(), kart.baslik() + ": kurum yok.");
      soft.assertFalse(kart.formatlar().isEmpty(), kart.baslik() + ": format yok.");
      soft.assertTrue(
              KART_TARIHI.matcher(kart.tarih()).matches(),
              kart.baslik() + ": tarih beklenen biçimde değil: " + kart.tarih());
      soft.assertTrue(
              KART_INDIRME.matcher(kart.indirme()).matches(),
              kart.baslik() + ": indirme sayısı beklenen biçimde değil: " + kart.indirme());
    }

    OneCikanKart ilk = kartlar.get(0);
    ReportManager.step("Öne çıkan veri seti açılıyor: " + ilk.baslik());
    anaSayfa.oneCikanVeriSetiAcma(ilk.baslik());
    soft.assertTrue(
            new PublicPortalDataSetPage(page()).veriSetiSayfasiGoruntulendiMi(ilk.baslik()),
            ilk.baslik() + " detay sayfası açılmadı.");
    soft.assertAll();

    ReportManager.pass("Öne çıkan veri setleri kartlarda görünüyor, detay sayfası açılıyor.");
  }

  /**
   * "Tüm veri setleri" bağlantısının Veri Setleri sayfasını açtığını ve listelenen veri seti
   * sayısının ana sayfadaki Veri Seti istatistiğiyle aynı olduğunu doğrular.
   */
  @Test
  public void tumVeriSetleriListelenir() {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();
    String anaSayfadakiSayi = anaSayfa.istatistikleriOkuma().get("Veri Seti");

    ReportManager.step("Öne Çıkan Veri Setleri → Tüm veri setleri tıklanıyor.");
    anaSayfa.tumVeriSetleriTiklama();

    int listelenen = new PublicPortalSearchPage(page()).sonucSayisiOkuma();
    ReportManager.info("Listelenen: " + listelenen + " | Ana sayfa: " + anaSayfadakiSayi);
    Assert.assertTrue(listelenen > 0, "Veri Setleri sayfasında veri seti listelenmiyor.");
    Assert.assertEquals(
            String.valueOf(listelenen),
            anaSayfadakiSayi,
            "Listelenen veri seti sayısı ana sayfadaki Veri Seti sayısıyla aynı değil.");

    ReportManager.pass("Tüm veri setleri bağlantısı " + listelenen + " veri setini listeliyor.");
  }

  /** Alt bölümde kontrol edilen bilgilendirme bağlantıları. */
  @DataProvider(name = "altBaglantilar")
  public Object[][] altBaglantilar() {
    return new Object[][] {
            {"API Dokümantasyonu"},
            {"Veri Sözlüğü"},
            {"Sık Sorulan Sorular"},
            {"Açık Veri Lisansı"},
            {"KVKK Aydınlatma Metni"},
            {"Kullanım Koşulları"}
    };
  }

  /** Alt bölümdeki bilgilendirme bağlantısının ilgili sayfayı hatasız açtığını doğrular. */
  @Test(dataProvider = "altBaglantilar")
  public void altBaglantiAcilir(String baglanti) {

    PublicPortalHomePage anaSayfa = anaSayfaAcma();
    String adres = anaSayfa.altBaglantiAdresi(baglanti);
    Assert.assertNotNull(adres, baglanti + " bağlantısının adresi yok.");

    ReportManager.step(baglanti + " açılıyor: " + adres);
    int durum = anaSayfa.altBaglantiAcma(baglanti);

    Assert.assertTrue(durum < 400, baglanti + " sayfası hata döndü: HTTP " + durum);
    Assert.assertTrue(
            page().url().endsWith(adres),
            baglanti + " bağlantısı beklenen sayfayı açmadı: " + page().url());

    ReportManager.pass(baglanti + " sayfası açıldı (HTTP " + durum + ").");
  }
}