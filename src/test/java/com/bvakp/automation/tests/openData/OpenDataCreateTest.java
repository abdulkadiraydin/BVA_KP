package com.bvakp.automation.tests.openData;

import com.bvakp.automation.base.AvpBaseTest;
import com.bvakp.automation.components.KaynakDuzenleModal;
import com.bvakp.automation.components.KaynakEkleModal;
import com.bvakp.automation.components.KaynakSilModal;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.config.TestDataConfig;
import com.bvakp.automation.flows.avpFlows.OpenDataCreateFlow;
import com.bvakp.automation.model.KolonTanimi;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.ScreenshotUtil;
import com.bvakp.automation.utils.TestDataUtil;
import com.microsoft.playwright.Page;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Açık Veri Portalı kaynak yönetimi, hazır sorgu ve veri seti oluşturma testleri.
 *
 * <p>Her test kendi kaynağını oluşturur ve kendi TestContext'ini kullanır; testler birbirine
 * bağımlı değildir ve paralel çalışmaya uygundur. Ön koşul kaynakları OpenDataCreateFlow ile
 * oluşturulur; kaynak oluşturmanın kendisi kaynakOlusturma testinde adım adım doğrulanır.
 */
public class OpenDataCreateTest extends AvpBaseTest {
  // ---- Kişisel veri tespiti testi: tablo veya alanlar değişirse yalnız burası güncellenir ----
  private static final String KISISEL_VERI_SEMASI = "dwh";
  private static final String KISISEL_VERI_TABLOSU = "f_yolcu";

  /** Alan Seçimi'nde seçimi kaldırılan alanın kural hücresinde görünen metin. */
  private static final String HARIC_TUTULDU = "Hariç tutuldu";

  /** Taslak kaydedilen veri setinin Veri Seti Yönetimi'ndeki durumu. */
  private static final String TASLAK_DURUMU = "Taslak";

  /** Alan Seçimi'nde kişisel veri diye işaretlenmesi beklenen alanlar ve önerilen kural. */
  private static final Map<String, String> BEKLENEN_KURAL_ONERILERI =
          Map.of(
                  "yolcu_adi", "Maskeleme",
                  "dogum_tarihi", "Toplulaştırma",
                  "telefon_no", "Maskeleme",
                  "tc_kimlik_no", "Maskeleme",
                  "email_adres", "Maskeleme");

  /** Önerilen kuralın önizleme uyarısındaki buton metni. */
  private static final Map<String, String> KURAL_BUTONU =
          Map.of("Maskeleme", "Alanı maskele", "Toplulaştırma", "Alanı toplulaştır");

  /** Alan Seçimi'nde elle maskelenecek alan; uyarıdan düşmesi beklenir. */
  private static final String ELLE_MASKELENECEK_ALAN = "email_adres";

  /** Önizlemede önerisi butonla uygulanacak alan; önerisi Maskeleme olmalı. */
  private static final String ONERISI_UYGULANACAK_ALAN = "yolcu_adi";

  /** Tek bir testin kullandığı Page, Page Object'ler ve flow. */
  private record TestContext(
          Page page,
          OpenDataPage openDataPage,
          KaynakEkleModal kaynakEkleModal,
          OpenDataCreateFlow createFlow) {}

  /**
   * Her test için AVP oturumunu hazırlar, Açık Veri Portalına geçer ve testin kullanacağı nesneleri
   * oluşturur.
   */
  private TestContext testHazirligi() {

    avpOturumuHazirlama(PortalRol.HAZIRLAYAN);

    Page aktifPage = page();
    OpenDataPage openDataPage = new OpenDataPage(aktifPage);
    KaynakEkleModal kaynakEkleModal = new KaynakEkleModal(aktifPage);

    ReportManager.step("Açık Veri Portalı açılıyor.");
    openDataPage.acikVeriPortalinaGitme();

    return new TestContext(
            aktifPage, openDataPage, kaynakEkleModal, new OpenDataCreateFlow(aktifPage));
  }

  // =====================================================================
  // Kaynak işlemleri
  // =====================================================================

  /** Kaynak ekleme alanlarını, veri önizlemesini ve kaydedilen kaynağı adım adım doğrular. */
  @Test
  public void kaynakOlusturma() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_kaynak");
    String kaynakAciklamasi = "Otomasyon kaynak oluşturma testi - " + kaynakAdi;

    ReportManager.info(
            "Test verisi | Kaynak: "
                    + kaynakAdi
                    + " | Şema: "
                    + TestDataConfig.kaynakSemasi()
                    + " | Tablo: "
                    + TestDataConfig.kaynakTablosu());

    Assert.assertTrue(
            openDataPage.kaynakTabloSorguGoruntulendiMi(),
            "Kaynak Tablo / Sorgu bölümü görüntülenemedi.");

    ReportManager.step("Kaynak Ekle formu açılıyor.");
    openDataPage.kaynakEklemeEkraniniAcma();
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(), "Kaynak Ekle formu görüntülenemedi.");

    ReportManager.step("Kaynak adı, şema, tablo ve açıklama giriliyor.");

    kaynakEkleModal.kaynakAdiGirme(kaynakAdi);
    Assert.assertEquals(
            kaynakEkleModal.kaynakAdiAlma(),
            kaynakAdi,
            "Kaynak adı alanındaki değer beklenenle uyuşmuyor.");
    kaynakEkleModal.kaynakSemasiSecme(TestDataConfig.kaynakSemasi());
    Assert.assertEquals(
            kaynakEkleModal.seciliSemayiAlma(),
            TestDataConfig.kaynakSemasi(),
            "Seçilen şema beklenenle uyuşmuyor.");

    kaynakEkleModal.kaynakTablosuSecme(TestDataConfig.kaynakTablosu());
    Assert.assertEquals(
            kaynakEkleModal.seciliTabloyuAlma(),
            TestDataConfig.kaynakTablosu(),
            "Seçilen kaynak tablosu beklenenle uyuşmuyor.");

    kaynakEkleModal.kaynakAciklamasiGirme(kaynakAciklamasi);
    Assert.assertEquals(
            kaynakEkleModal.kaynakAciklamasiAlma(),
            kaynakAciklamasi,
            "Kaynak açıklaması beklenenle uyuşmuyor.");

    Assert.assertTrue(
            kaynakEkleModal.veriOnizlemeGoruntulendiMi(), "Veri Önizleme bölümü görüntülenemedi.");

    ReportManager.step("Kaynak oluşturuluyor.");
    kaynakEkleModal.kaynakEkleme();
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuKapandiMi(),
            "Kaynak oluşturma işleminden sonra form kapanmadı.");

    ReportManager.step("Oluşturulan kaynak listede doğrulanıyor.");
    Assert.assertTrue(
            openDataPage.kaynakListedeMi(kaynakAdi),
            "Oluşturulan kaynak listede bulunamadı: " + kaynakAdi);
    Assert.assertTrue(
            openDataPage.kaynakBilgileriDogruMu(kaynakAdi, kaynakAciklamasi),
            "Kaynak bilgileri oluşturulan değerlerle uyuşmuyor.");

    ReportManager.info("KAYNAK OLUŞTURMA BAŞARILI | " + kaynakAdi);
  }

  /** Oluşturulan kaynağın silme modalı üzerinden silindiğini doğrular. */
  @Test
  public void kaynakSilme() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_silinecek_kaynak");
    context
            .createFlow()
            .createSource(
                    kaynakAdi, TestDataConfig.kaynakTablosu(), "Otomasyon silme testi - " + kaynakAdi);

    KaynakSilModal silModal = new KaynakSilModal(context.page());

    ReportManager.step("Kaynak siliniyor: " + kaynakAdi);
    openDataPage.kaynakSilmeButonunaTiklama(kaynakAdi);

    Assert.assertTrue(
            silModal.kaynakSilModalGoruntulendiMi(kaynakAdi),
            "Silme onay ekranında beklenen kaynak adı görüntülenemedi.");

    silModal.silmeOnaylama();

    Assert.assertTrue(
            silModal.kaynakSilModalKapandiMi(), "Silme işleminden sonra dialog kapanmadı.");
    Assert.assertTrue(
            openDataPage.kaynakListedeYokMu(kaynakAdi),
            "Silinen kaynak hâlâ listede görüntüleniyor: " + kaynakAdi);

    ReportManager.info("KAYNAK SİLME BAŞARILI | " + kaynakAdi);
  }

  /** Kaynağın Genel Bilgi ve Önizleme ekranlarını doğrular. */
  @Test
  public void kaynakGoruntuleme() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_goruntuleme_kaynak");
    context
            .createFlow()
            .createSource(
                    kaynakAdi,
                    TestDataConfig.kaynakTablosu(),
                    "Otomasyon kaynak görüntüleme testi - " + kaynakAdi);

    ReportManager.step("Kaynak detayı açılıyor: " + kaynakAdi);
    openDataPage.kaynakGoruntulemeyeTiklama(kaynakAdi);

    ReportManager.step("Genel Bilgi sekmesi doğrulanıyor.");
    openDataPage.genelBilgiSekmesineTiklama();
    Assert.assertTrue(
            openDataPage.genelBilgiSayfasiAcikMi(),
            "Kaynak Genel Bilgi ekranı doğru şekilde görüntülenemedi.");

    ReportManager.step("Önizleme sekmesi doğrulanıyor.");
    openDataPage.onizlemeSekmesineTiklama();
    Assert.assertTrue(
            openDataPage.onizlemeSayfasiGoruntulendiMi(), "Kaynak Önizleme ekranı görüntülenemedi.");

    ReportManager.info("KAYNAK GÖRÜNTÜLEME BAŞARILI | " + kaynakAdi);
  }

  /** Kaynak adı ve açıklamasının düzenleme modalından güncellenebildiğini doğrular. */
  @Test
  public void kaynakDuzenleme() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_duzenleme_kaynak");
    String aciklama = "Otomasyon kaynak düzenleme testi - " + kaynakAdi;
    String yeniKaynakAdi = kaynakAdi + "_duzenlendi";
    String yeniAciklama = "Otomasyon kaynak düzenleme testi güncellendi - " + yeniKaynakAdi;

    context.createFlow().createSource(kaynakAdi, TestDataConfig.kaynakTablosu(), aciklama);

    KaynakDuzenleModal duzenleModal = new KaynakDuzenleModal(context.page());

    ReportManager.step("Düzenleme ekranı açılıyor: " + kaynakAdi);
    openDataPage.kaynakDuzenlemeButonunaTiklama(kaynakAdi);

    Assert.assertTrue(
            duzenleModal.duzenleModaliAcikMi(), "Kaynak düzenleme ekranı görüntülenemedi.");
    Assert.assertEquals(
            duzenleModal.kaynakAdiAlma(), kaynakAdi, "Düzenleme ekranındaki kaynak adı hatalı.");
    Assert.assertEquals(
            duzenleModal.kaynakAciklamasiAlma(), aciklama, "Düzenleme ekranındaki açıklama hatalı.");

    ReportManager.step("Kaynak adı ve açıklaması güncelleniyor.");
    duzenleModal.adDegistirme(yeniKaynakAdi);
    duzenleModal.aciklamaDegistirme(yeniAciklama);

    Assert.assertEquals(
            duzenleModal.kaynakAdiAlma(), yeniKaynakAdi, "Yeni kaynak adı forma doğru yazılmadı.");
    Assert.assertEquals(
            duzenleModal.kaynakAciklamasiAlma(), yeniAciklama, "Yeni açıklama forma doğru yazılmadı.");

    duzenleModal.kaydetme();

    ReportManager.step("Güncellenen kaynak listede doğrulanıyor.");
    Assert.assertTrue(
            openDataPage.kaynakListedeMi(yeniKaynakAdi), "Güncellenen kaynak listede bulunamadı.");
    Assert.assertTrue(
            openDataPage.kaynakBilgileriDogruMu(yeniKaynakAdi, yeniAciklama),
            "Güncellenen kaynak bilgileri listede doğrulanamadı.");
    Assert.assertTrue(
            openDataPage.kaynakListedeYokMu(kaynakAdi), "Eski kaynak adı hâlâ listede görüntüleniyor.");

    ReportManager.info("KAYNAK DÜZENLEME BAŞARILI | " + yeniKaynakAdi);
  }

  /** Oluşturulan kaynağın adıyla arandığında sonuçlarda bulunduğunu doğrular. */
  @Test
  public void kaynakAramaPozitif() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_arama_kaynak");
    context
            .createFlow()
            .createSource(
                    kaynakAdi, TestDataConfig.kaynakTablosu(), "Otomasyon arama testi - " + kaynakAdi);

    ReportManager.step("Pozitif arama: " + kaynakAdi);
    openDataPage.kaynakArama(kaynakAdi);
    Assert.assertTrue(
            openDataPage.kaynakAramaSonuclariUygunMu(kaynakAdi),
            "Aranan kaynak listede bulunamadı: " + kaynakAdi);
    ekranGoruntusuEkle(context, "Kaynak Arama - Pozitif Sonuç", "kaynak_arama_pozitif");

    ReportManager.info("KAYNAK ARAMA (POZİTİF) BAŞARILI | " + kaynakAdi);
  }

  /**
   * Kaynak listesinin sayfalandığını doğrular: varsayılan sayfa boyunda kayıt aralığı ve satır
   * sayısı doğru gösterilir, ileri/geri düğmeleriyle sayfalar arasında geçilir, sayfa başına kayıt
   * sayısı değiştirilince liste ve aralık buna göre güncellenir. Test sonunda sayfa boyu eski
   * değerine alınır.
   */
  @Test
  public void kaynakListesiSayfalanir() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();
    openDataPage.kaynakListesiYuklenmeBekleme();

    int sayfaBoyu = openDataPage.sayfaBasinaKayitOkuma();
    int[] aralik = aralikCozme(openDataPage.sayfaAraligiOkuma());
    int toplam = aralik[2];
    ReportManager.info("Sayfa başına: " + sayfaBoyu + " | Aralık: " + openDataPage.sayfaAraligiOkuma());
    Assert.assertTrue(
            toplam > sayfaBoyu, "Ön koşul: sayfalama için " + sayfaBoyu + "'dan fazla kaynak gerekli.");

    SoftAssert soft = new SoftAssert();
    soft.assertEquals(aralik[0], 1, "İlk sayfa 1. kayıtla başlamıyor.");
    soft.assertEquals(aralik[1], sayfaBoyu, "İlk sayfadaki son kayıt sayfa boyuyla aynı değil.");
    soft.assertEquals(
            openDataPage.kaynakSatirSayisiOkuma(), sayfaBoyu, "İlk sayfadaki satır sayısı.");
    soft.assertFalse(openDataPage.oncekiSayfaVarMi(), "İlk sayfada Önceki düğmesi aktif.");

    ReportManager.step("Sonraki sayfaya geçiliyor.");
    openDataPage.kaynakSayfasiDegistirme(true);
    int[] ikinci = aralikCozme(openDataPage.sayfaAraligiOkuma());
    soft.assertEquals(ikinci[0], sayfaBoyu + 1, "İkinci sayfanın ilk kaydı.");
    soft.assertEquals(ikinci[1], Math.min(2 * sayfaBoyu, toplam), "İkinci sayfanın son kaydı.");
    soft.assertTrue(openDataPage.oncekiSayfaVarMi(), "İkinci sayfada Önceki düğmesi pasif.");

    ReportManager.step("Önceki sayfaya dönülüyor.");
    openDataPage.kaynakSayfasiDegistirme(false);
    soft.assertEquals(
            aralikCozme(openDataPage.sayfaAraligiOkuma())[0], 1, "Önceki sayfaya dönülemedi.");

    List<Integer> secenekler = openDataPage.sayfaBasinaSecenekleriOkuma();
    ReportManager.info("Sayfa başına seçenekleri: " + secenekler);
    int yeniBoy = secenekler.stream().filter(adet -> adet > sayfaBoyu).findFirst().orElseThrow(
            () -> new AssertionError("Sayfa boyundan büyük seçenek yok: " + secenekler));

    try {
      ReportManager.step("Sayfa başına kayıt sayısı seçiliyor: " + yeniBoy);
      openDataPage.sayfaBasinaKayitSecme(yeniBoy);
      int[] yeni = aralikCozme(openDataPage.sayfaAraligiOkuma());
      int beklenenSon = Math.min(yeniBoy, toplam);
      ReportManager.info("Yeni aralık: " + openDataPage.sayfaAraligiOkuma());
      soft.assertEquals(openDataPage.sayfaBasinaKayitOkuma(), yeniBoy, "Seçilen sayfa boyu.");
      soft.assertEquals(yeni[0], 1, "Sayfa boyu değişince liste ilk kayıttan başlamıyor.");
      soft.assertEquals(yeni[1], beklenenSon, "Yeni sayfa boyunda son kayıt.");
      soft.assertEquals(yeni[2], toplam, "Toplam kaynak sayısı değişti.");
      // Tablo yalnız görünen satırları çizer; sayfanın sonuna kaydırılıp son kaydın sırası okunur.
      soft.assertEquals(
              openDataPage.sayfadakiSonKayitSirasi(),
              beklenenSon,
              "Yeni sayfa boyunda tablonun son kaydı.");
    } finally {
      if (openDataPage.sayfaBasinaKayitOkuma() != sayfaBoyu) {
        openDataPage.sayfaBasinaKayitSecme(sayfaBoyu);
      }
    }
    soft.assertAll();

    ReportManager.pass("Kaynak listesi sayfalanıyor; sayfa başına kayıt sayısı değiştirilebiliyor.");
  }

  /** "1–10 of 240" biçimindeki aralığı [ilk, son, toplam] olarak döndürür. */
  private static int[] aralikCozme(String aralik) {
    Matcher m = Pattern.compile("(\\d+)\\D+(\\d+)\\D+(\\d+)").matcher(aralik);
    Assert.assertTrue(m.find(), "Kayıt aralığı okunamadı: " + aralik);
    return new int[] {
            Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))
    };
  }

  /** Olmayan bir adla arandığında "kaynak bulunamadı" mesajının çıktığını doğrular. */
  @Test
  public void kaynakAramaNegatif() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    // Kaynak oluşturmaya gerek yok: benzersiz ad hiçbir kaynakla eşleşmez.
    String olmayanKriter = TestDataUtil.dinamikAdOlusturma("otomasyon_bulunmayan");

    ReportManager.step("Negatif arama: " + olmayanKriter);
    openDataPage.kaynakArama(olmayanKriter);
    Assert.assertTrue(
            openDataPage.kaynakBulunamadiMesajiVarMi(), "Kaynak bulunamadı mesajı görüntülenemedi.");
    ekranGoruntusuEkle(context, "Kaynak Arama - Sonuç Bulunamadı", "kaynak_arama_negatif");

    ReportManager.info("KAYNAK ARAMA (NEGATİF) BAŞARILI | " + olmayanKriter);
  }

  // =====================================================================
  // Kaynak ekleme validasyonları
  // =====================================================================

  /** Ad ve Tablo boşken iki zorunlu alan hatasını doğrular. */
  @Test
  public void kaynakZorunluAlanKontrolu() {

    TestContext context = testHazirligi();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    ReportManager.step("Ad ve Tablo boş bırakılarak Kaynak Ekle seçiliyor.");
    context.openDataPage().kaynakEklemeEkraniniAcma();
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(), "Kaynak Ekle formu görüntülenemedi.");

    kaynakEkleModal.kaynakEkleme();

    Assert.assertTrue(
            kaynakEkleModal.kaynakAdiZorunluMesajiVarMi(),
            "Kaynak adı zorunlu alan mesajı görüntülenmedi.");
    Assert.assertTrue(
            kaynakEkleModal.tabloZorunluMesajiVarMi(), "Tablo zorunlu alan mesajı görüntülenmedi.");
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(),
            "Validasyon hatasına rağmen form kapandı.");

    ReportManager.info("TÜM ZORUNLU ALAN KONTROLÜ BAŞARILI");
  }

  /** Ad dolu, şema seçili ve Tablo boşken yalnızca Tablo validasyonunu doğrular. */
  @Test
  public void kaynakTabloZorunluKontrolu() {

    TestContext context = testHazirligi();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    ReportManager.step("Ad girilip şema seçilerek, tablo boş bırakılarak Kaynak Ekle seçiliyor.");
    context.openDataPage().kaynakEklemeEkraniniAcma();
    kaynakEkleModal.kaynakAdiGirme(TestDataUtil.dinamikAdOlusturma("otomasyon_zorunlu_tablo"));
    kaynakEkleModal.kaynakSemasiSecme(TestDataConfig.kaynakSemasi());
    kaynakEkleModal.kaynakEkleme();

    // Önce beklenen mesaj doğrulanır; ardından diğer mesajın olmadığı kontrol edilir.
    Assert.assertTrue(
            kaynakEkleModal.tabloZorunluMesajiVarMi(), "Tablo zorunlu alan mesajı görüntülenmedi.");
    Assert.assertTrue(
            kaynakEkleModal.kaynakAdiZorunluMesajiYokMu(),
            "Kaynak adı dolu olmasına rağmen zorunlu alan mesajı görüntülendi.");
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(),
            "Tablo alanı boş olmasına rağmen form kapandı.");

    ReportManager.info("TABLO ZORUNLU ALAN KONTROLÜ BAŞARILI");
  }

  /** Şema ve Tablo seçili, Ad boşken yalnızca Ad validasyonunu doğrular. */
  @Test
  public void kaynakAdiZorunluKontrolu() {

    TestContext context = testHazirligi();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    ReportManager.step("Yalnızca şema ve tablo seçilerek Kaynak Ekle seçiliyor.");
    context.openDataPage().kaynakEklemeEkraniniAcma();
    kaynakEkleModal.kaynakSemasiSecme(TestDataConfig.kaynakSemasi());
    kaynakEkleModal.kaynakTablosuSecme(TestDataConfig.kaynakTablosu());
    kaynakEkleModal.kaynakEkleme();

    Assert.assertTrue(
            kaynakEkleModal.kaynakAdiZorunluMesajiVarMi(),
            "Kaynak adı zorunlu alan mesajı görüntülenmedi.");
    Assert.assertTrue(
            kaynakEkleModal.tabloZorunluMesajiYokMu(),
            "Tablo seçili olmasına rağmen Tablo zorunlu alan mesajı görüntülendi.");
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(),
            "Kaynak adı boş olmasına rağmen form kapandı.");

    ReportManager.info("KAYNAK ADI ZORUNLU ALAN KONTROLÜ BAŞARILI");
  }

  /** Şema seçilmeden Tablo alanının pasif olduğunu, şema seçilince aktifleştiğini doğrular. */
  @Test
  public void kaynakTabloSemaSecilmedenPasif() {

    TestContext context = testHazirligi();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    ReportManager.step("Kaynak Ekle formu açılıyor.");
    context.openDataPage().kaynakEklemeEkraniniAcma();
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(), "Kaynak Ekle formu görüntülenemedi.");

    ReportManager.step("Şema seçilmeden Tablo alanının pasif olduğu kontrol ediliyor.");
    Assert.assertFalse(
            kaynakEkleModal.tabloAlaniAktifMi(), "Şema seçilmeden Tablo alanı aktif görünüyor.");

    ReportManager.step("Şema seçiliyor: " + TestDataConfig.kaynakSemasi());
    kaynakEkleModal.kaynakSemasiSecme(TestDataConfig.kaynakSemasi());
    Assert.assertTrue(
            kaynakEkleModal.tabloAlaniAktifMi(), "Şema seçildikten sonra Tablo alanı aktif olmadı.");

    ReportManager.info("ŞEMA SEÇİMİ OLMADAN TABLO PASİF KONTROLÜ BAŞARILI");
  }

  // =====================================================================
  // Hazır sorgu
  // =====================================================================

  /** Hazır SELECT sorgusuyla kaynak oluşturur ve sonucu doğrular. */
  @Test
  public void hazirSorguIleKaynakOlusturma() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_sorgu_kaynak");
    String aciklama = "Otomasyon hazır sorgu kaynak testi - " + kaynakAdi;

    String sema = TestDataConfig.kaynakSemasi();
    String tablo = TestDataConfig.kaynakTablosu();
    String kolon = TestDataConfig.maskelenecekKolon();

    // Ortamdan bağımsız olsun diye sorgu ayardaki şema ve tablodan üretilir.
    String sorgu = "SELECT * FROM " + sema + "." + tablo;

    ReportManager.step("Hazır Sorgu ile kaynak formu dolduruluyor: " + kaynakAdi);
    openDataPage.kaynakEklemeEkraniniAcma();
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(), "Kaynak Ekle formu görüntülenemedi.");

    kaynakEkleModal.hazirSorguyaGecme();

    kaynakEkleModal.kaynakAdiGirme(kaynakAdi);
    Assert.assertEquals(
            kaynakEkleModal.kaynakAdiAlma(),
            kaynakAdi,
            "Kaynak adı alanındaki değer beklenenle uyuşmuyor.");

    kaynakEkleModal.kaynakAciklamasiGirme(aciklama);
    Assert.assertEquals(
            kaynakEkleModal.kaynakAciklamasiAlma(),
            aciklama,
            "Kaynak açıklaması beklenenle uyuşmuyor.");

    ReportManager.step("SQL sorgusu giriliyor ve doğrulanıyor.");
    kaynakEkleModal.hazirSorguGirme(sorgu);
    kaynakEkleModal.hazirSorguDogrulama();

    Assert.assertTrue(
            kaynakEkleModal.hazirSorguKolonlariVarMi(List.of(kolon)),
            "Sorgu doğrulaması sonrasında beklenen kolon görüntülenemedi: " + kolon);
    Assert.assertTrue(
            kaynakEkleModal.veriOnizlemeGoruntulendiMi(),
            "Hazır sorgu sonrasında Veri Önizleme bölümü görüntülenemedi.");

    ReportManager.step("Hazır sorgu kaynağı oluşturuluyor.");
    kaynakEkleModal.kaynakEkleme();

    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuKapandiMi(),
            "Hazır sorgu kaynağı oluşturulduktan sonra form kapanmadı.");
    Assert.assertTrue(
            openDataPage.kaynakListedeMi(kaynakAdi),
            "Hazır sorguyla oluşturulan kaynak listede bulunamadı: " + kaynakAdi);
    Assert.assertTrue(
            openDataPage.kaynakBilgileriDogruMu(kaynakAdi, aciklama),
            "Hazır sorgu kaynağının ad/açıklama bilgileri uyuşmuyor.");

    ReportManager.info("HAZIR SORGU İLE KAYNAK OLUŞTURMA BAŞARILI | " + kaynakAdi);
  }

  /** SELECT dışındaki UPDATE sorgusunun sistem tarafından engellendiğini doğrular. */
  @Test
  public void hazirSorguGecersizDmlKomutlari() {

    TestContext context = testHazirligi();
    KaynakEkleModal kaynakEkleModal = context.kaynakEkleModal();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_update_kontrol");

    String sema = TestDataConfig.kaynakSemasi();
    String tablo = TestDataConfig.kaynakTablosu();
    String kolon = TestDataConfig.maskelenecekKolon();

    // WHERE 1 = 0: engellenmese bile hiçbir satırı değiştirmez.
    String sorgu =
            "UPDATE " + sema + "." + tablo + " SET " + kolon + " = " + kolon + " WHERE 1 = 0;";

    ReportManager.step("Hazır Sorgu alanına UPDATE sorgusu giriliyor: " + kaynakAdi);
    context.openDataPage().kaynakEklemeEkraniniAcma();
    Assert.assertTrue(
            kaynakEkleModal.kaynakEkleFormuGoruntulendiMi(), "Kaynak Ekle formu görüntülenemedi.");

    kaynakEkleModal.hazirSorguyaGecme();
    kaynakEkleModal.kaynakAdiGirme(kaynakAdi);
    kaynakEkleModal.kaynakAciklamasiGirme("Otomasyon UPDATE sorgu kontrolü - " + kaynakAdi);
    kaynakEkleModal.hazirSorguGirme(sorgu);
    kaynakEkleModal.hazirSorguDogrulama();

    ReportManager.step("UPDATE sorgusunun engellendiği doğrulanıyor.");
    Assert.assertTrue(
            kaynakEkleModal.kullaniciHatasiVarMi(), "Kullanıcı Kaynaklı Hata mesajı görüntülenmedi.");
    Assert.assertTrue(
            kaynakEkleModal.sadeceSelectHatasiVarMi(),
            "Yalnızca SELECT sorgularına izin verildiği mesajı görüntülenmedi.");
    Assert.assertTrue(
            kaynakEkleModal.readOnlyHataKoduVarMi(),
            "OPEN_DATA.SOURCE.QUERY_NOT_READ_ONLY hata kodu görüntülenmedi.");

    ReportManager.info("UPDATE SORGUSU ENGELLEME BAŞARILI");
  }

  // =====================================================================
  // Veri seti
  // =====================================================================

  /**
   * Bir alanı yayından kaldırıp başka bir alana Maskele kuralı uygulanan veri setini KVKK onay
   * sürecine gönderir; kaldırılan alanın önizlemede görünmediğini doğrular.
   */
  @Test
  public void veriSetiOnayaGonderme() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_onay_kaynak");
    String veriSetiAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_veri_seti");
    String veriSetiAciklamasi = "Otomasyon KVKK onay veri seti - " + veriSetiAdi;

    context
            .createFlow()
            .createSource(
                    kaynakAdi,
                    TestDataConfig.kaynakTablosu(),
                    "Otomasyon veri seti onay kaynağı - " + kaynakAdi);

    ReportManager.step("Kaynak veri seti için seçiliyor: " + kaynakAdi);
    openDataPage.kaynakSecme(kaynakAdi);
    Assert.assertTrue(openDataPage.kaynakSeciliMi(kaynakAdi), "Kaynak seçimi gerçekleştirilemedi.");

    ReportManager.step(TestDataConfig.maskelenecekKolon() + " alanına Maskele kuralı uygulanıyor.");
    openDataPage.veriSetiIleriGitme();
    openDataPage.kolonaMaskelemeKuraliUygulama(TestDataConfig.maskelenecekKolon());

    String kaldirilacakAlan =
            openDataPage.alanTanimlariniOkuma().stream()
                    .filter(KolonTanimi::dahil)
                    .map(KolonTanimi::ad)
                    .filter(ad -> !ad.equals(TestDataConfig.maskelenecekKolon()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Kaldırılacak seçili alan bulunamadı."));

    ReportManager.step(kaldirilacakAlan + " alanının seçimi kaldırılıyor.");
    openDataPage.alanSecimiKaldirma(kaldirilacakAlan);
    Assert.assertFalse(
            openDataPage.alanSeciliMi(kaldirilacakAlan),
            "Alanın seçimi kaldırılamadı: " + kaldirilacakAlan);
    Assert.assertEquals(
            openDataPage.kolonKuraliAlma(kaldirilacakAlan),
            HARIC_TUTULDU,
            "Seçimi kaldırılan alan Hariç tutuldu olarak görünmüyor: " + kaldirilacakAlan);
    ReportManager.step("Katalog bilgileri dolduruluyor: " + veriSetiAdi);
    openDataPage.veriSetiAdiGirme(veriSetiAdi);
    Assert.assertEquals(
            openDataPage.veriSetiAdiAlma(),
            veriSetiAdi,
            "Veri Seti Adı alanındaki değer beklenenle uyuşmuyor.");

    openDataPage.sorumluBirimSecme(TestDataConfig.sorumluBirim());
    openDataPage.kategoriSecme(TestDataConfig.kategori());
    openDataPage.kullanimLisansiSecme(TestDataConfig.kullanimLisansi());
    openDataPage.veriSetiAciklamasiGirme(veriSetiAciklamasi);
    Assert.assertEquals(
            openDataPage.veriSetiAciklamasiAlma(),
            veriSetiAciklamasi,
            "Veri seti açıklaması beklenenle uyuşmuyor.");

    openDataPage.veriSetiOnizleme();

    ReportManager.step("Önizlemede kaldırılan alanın olmadığı kontrol ediliyor.");
    List<String> basliklar = openDataPage.onizlemeBasliklariniOkuma();
    Assert.assertTrue(
            basliklar.contains(TestDataConfig.maskelenecekKolon()),
            "Önizleme başlıkları okunamadı ya da maskelenen kolon yok: " + basliklar);
    Assert.assertFalse(
            basliklar.contains(kaldirilacakAlan),
            "Kaldırılan alan önizlemede görünüyor: " + kaldirilacakAlan);

    ReportManager.step("Veri seti KVKK onayına gönderiliyor.");
    openDataPage.veriSetiOnayaGonderme();
    openDataPage.onayaGondermeyiOnaylama();

    Assert.assertTrue(
            openDataPage.kvkkOnayinaGonderildiMi(),
            "Veri setinin KVKK onayına gönderilme başarı mesajı görüntülenmedi.");

    ReportManager.info("VERİ SETİ KVKK ONAYINA GÖNDERİLDİ | " + veriSetiAdi);
  }

  /** Veri Seti Adı, Sorumlu Birim ve Kategori zorunlu alan validasyonlarını doğrular. */
  @Test
  public void veriSetiZorunluAlanKontrolleri() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_zorunlu_alan_kaynak");
    String veriSetiAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_zorunlu_veri_seti");

    SoftAssert softAssert = new SoftAssert();

    context
            .createFlow()
            .createSource(
                    kaynakAdi,
                    TestDataConfig.kaynakTablosu(),
                    "Otomasyon veri seti zorunlu alan testi - " + kaynakAdi);

    ReportManager.step("Kaynak seçiliyor ve katalog ekranına geçiliyor.");
    openDataPage.kaynakSecme(kaynakAdi);
    Assert.assertTrue(openDataPage.kaynakSeciliMi(kaynakAdi), "Kaynak seçilemedi.");
    openDataPage.veriSetiIleriGitme();

    ReportManager.step("Sorumlu Birim ve Kategori boşken Önizle seçiliyor.");
    openDataPage.veriSetiAdiGirme(veriSetiAdi);
    Assert.assertEquals(
            openDataPage.veriSetiAdiAlma(), veriSetiAdi, "Veri Seti Adı alanı doğru doldurulamadı.");
    openDataPage.veriSetiOnizleme();

    softAssert.assertTrue(
            openDataPage.sorumluBirimZorunluMesajiVarMi(),
            "Sorumlu Birim boşken zorunlu alan mesajı görüntülenmedi.");
    softAssert.assertTrue(
            openDataPage.kategoriZorunluMesajiVarMi(),
            "Kategori boşken zorunlu alan mesajı görüntülenmedi.");

    ReportManager.step(
            "Sorumlu Birim ve Kategori seçiliyor, Veri Seti Adı boşken Önizle seçiliyor.");
    openDataPage.sorumluBirimSecme(TestDataConfig.sorumluBirim());
    openDataPage.kategoriSecme(TestDataConfig.kategori());
    openDataPage.veriSetiAdiGirme("");
    Assert.assertEquals(openDataPage.veriSetiAdiAlma(), "", "Veri Seti Adı alanı boşaltılamadı.");
    openDataPage.veriSetiOnizleme();

    softAssert.assertTrue(
            openDataPage.veriSetiAdiZorunluMesajiVarMi(),
            "Veri Seti Adı boşken zorunlu alan mesajı görüntülenmedi.");

    softAssert.assertAll();

    ReportManager.info("VERİ SETİ ZORUNLU ALAN KONTROLLERİ BAŞARILI");
  }

  /**
   * Kaynak seçimi kaldırılınca İleri butonunun pasif olduğunu, kaynak yeniden seçilince
   * aktifleştiğini doğrular. Yeni oluşturulan kaynak otomatik seçili geldiği için önce seçim
   * kaldırılır.
   */
  @Test
  public void ileriKaynakSecilmedenPasif() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();
    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_ileri_kaynak");

    context
            .createFlow()
            .createSource(
                    kaynakAdi,
                    TestDataConfig.kaynakTablosu(),
                    "Otomasyon İleri butonu testi - " + kaynakAdi);

    ReportManager.step(
            "Yeni kaynağın seçili geldiği ve İleri butonunun aktif olduğu kontrol ediliyor.");
    Assert.assertTrue(
            openDataPage.kaynakSeciliMi(kaynakAdi), "Ön koşul: yeni kaynak otomatik seçili gelmedi.");
    Assert.assertTrue(
            openDataPage.ileriAktifOlduMu(), "Ön koşul: kaynak seçiliyken İleri butonu aktif değil.");

    ReportManager.step("Kaynak seçimi kaldırılıyor: " + kaynakAdi);
    openDataPage.kaynakSecimiKaldirma(kaynakAdi);
    Assert.assertFalse(openDataPage.kaynakSeciliMi(kaynakAdi), "Kaynak seçimi kaldırılamadı.");
    Assert.assertTrue(openDataPage.ileriPasifMi(), "Kaynak seçili değilken İleri butonu aktif.");

    ReportManager.step("Kaynak yeniden seçiliyor: " + kaynakAdi);
    openDataPage.kaynakSecme(kaynakAdi);
    Assert.assertTrue(
            openDataPage.ileriAktifOlduMu(), "Kaynak seçildiği halde İleri butonu aktif olmadı.");

    ReportManager.pass("İleri butonu kaynak seçili değilken pasif, seçilince aktif.");
  }

  /**
   * Katalog bilgileri girilen veri setinin Taslak Olarak Kaydet ile Veri Seti Yönetimi'ne Taslak
   * durumunda ve girilen bilgilerle kaydedildiğini doğrular.
   */
  @Test
  public void veriSetiTaslakKaydetme() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();
    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_taslak_kaynak");
    String veriSetiAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_taslak_veri_seti");
    String aciklama = "Otomasyon taslak veri seti - " + veriSetiAdi;

    context
            .createFlow()
            .createSource(
                    kaynakAdi, TestDataConfig.kaynakTablosu(), "Otomasyon taslak testi - " + kaynakAdi);

    ReportManager.step("Yeni kaynağın seçili geldiği kontrol ediliyor ve İleri'ye geçiliyor.");
    Assert.assertTrue(
            openDataPage.kaynakSeciliMi(kaynakAdi), "Ön koşul: yeni kaynak otomatik seçili gelmedi.");
    openDataPage.veriSetiIleriGitme();

    ReportManager.step("Katalog bilgileri girilip taslak olarak kaydediliyor.");
    openDataPage.veriSetiAdiGirme(veriSetiAdi);
    String sorumluBirim = openDataPage.sorumluBirimSecme(TestDataConfig.sorumluBirim());
    String kategori = openDataPage.kategoriSecme(TestDataConfig.kategori());
    openDataPage.veriSetiAciklamasiGirme(aciklama);
    openDataPage.taslakOlarakKaydetme();

    ReportManager.step("Veri Seti Yönetimi'nde taslak kontrol ediliyor: " + veriSetiAdi);
    OpenDataPublishPage publishPage = new OpenDataPublishPage(context.page());
    Assert.assertTrue(
            publishPage.durumaGectiMi(veriSetiAdi, TASLAK_DURUMU),
            "Veri seti Veri Seti Yönetimi'nde "
                    + TASLAK_DURUMU
                    + " durumunda görünmüyor: "
                    + veriSetiAdi);

    publishPage.goruntuleTiklama(veriSetiAdi);
    Assert.assertTrue(
            publishPage.detayEkraniAcikMi(veriSetiAdi), "Taslağın detay ekranı açılmadı.");
    Assert.assertTrue(
            publishPage.kaydedilenDegerlerGorunuyorMu(sorumluBirim, kategori, aciklama),
            "Taslakta girilen Sorumlu Birim, Kategori veya Açıklama görünmüyor.");

    ReportManager.pass("Veri seti girilen bilgilerle taslak olarak kaydedildi: " + veriSetiAdi);
  }

  /** Belirli bir kolona Maskele kuralı uygular ve önizlemedeki sonucu doğrular. */
  @Test
  public void veriSetiKolonMaskelemeKontrolu() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_maskeleme_kaynak");
    String veriSetiAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_maskeli_veri_seti");

    context
            .createFlow()
            .createSource(
                    kaynakAdi,
                    TestDataConfig.kaynakTablosu(),
                    "Otomasyon kolon maskeleme testi - " + kaynakAdi);

    ReportManager.step(
            "Kaynak seçiliyor ve "
                    + TestDataConfig.maskelenecekKolon()
                    + " kolonuna Maskele kuralı uygulanıyor.");
    openDataPage.kaynakSecme(kaynakAdi);
    Assert.assertTrue(
            openDataPage.kaynakSeciliMi(kaynakAdi), "Maskeleme testi için kaynak seçilemedi.");
    openDataPage.veriSetiIleriGitme();
    openDataPage.kolonaMaskelemeKuraliUygulama(TestDataConfig.maskelenecekKolon());

    ReportManager.step("Katalog bilgileri dolduruluyor ve önizlemeye geçiliyor.");
    openDataPage.veriSetiAdiGirme(veriSetiAdi);
    openDataPage.sorumluBirimSecme(TestDataConfig.sorumluBirim());
    openDataPage.kategoriSecme(TestDataConfig.kategori());
    openDataPage.veriSetiOnizleme();

    ReportManager.step("Önizlemede maskeleme doğrulanıyor.");
    Assert.assertTrue(
            openDataPage.onizlemeKolonuGoruntulendiMi(TestDataConfig.maskelenecekKolon()),
            "Maskelenen kolon önizlemede görüntülenmedi: " + TestDataConfig.maskelenecekKolon());
    Assert.assertTrue(
            openDataPage.maskelendiBilgisiVarMi(),
            "Maskeleme uygulanan kolonda Maskelendi bilgisi görüntülenmedi.");
    Assert.assertTrue(
            openDataPage.maskelenmisVeriGoruntulendiMi(),
            "Anonimleştirilmiş önizlemede maskelenmiş veri bulunamadı.");

    ReportManager.info("KOLON MASKELEME BAŞARILI | Kolon: " + TestDataConfig.maskelenecekKolon());
  }

  /**
   * Kişisel veri alanlarının otomatik tespit edildiğini ve anonimleştirme yetersizse önizlemede
   * uyarı ile önerilen işlemin sunulduğunu doğrular.
   */
  @Test
  public void kisiselVeriTespitVeOneri() {

    TestContext context = testHazirligi();
    OpenDataPage openDataPage = context.openDataPage();
    int isaretliAlanSayisi = BEKLENEN_KURAL_ONERILERI.size();

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_kisisel_veri_kaynak");
    context
            .createFlow()
            .createSource(
                    kaynakAdi,
                    KISISEL_VERI_SEMASI,
                    KISISEL_VERI_TABLOSU,
                    "Otomasyon kişisel veri tespiti - " + kaynakAdi);

    ReportManager.step("Kaynak seçiliyor ve Alan Seçimi adımına geçiliyor.");
    openDataPage.kaynakSecme(kaynakAdi);
    openDataPage.veriSetiIleriGitme();

    ReportManager.step("Otomatik tespit edilen kişisel veri alanları kontrol ediliyor.");
    SoftAssert tespit = new SoftAssert();
    tespit.assertEquals(
            Set.copyOf(openDataPage.gozdenGecirilecekAlanlariOkuma()),
            BEKLENEN_KURAL_ONERILERI.keySet(),
            "Gözden geçirilecek alanlar");
    tespit.assertEquals(
            openDataPage.isaretliAlanSayisiOkuma(), isaretliAlanSayisi, "İşaretli alan sayısı");
    BEKLENEN_KURAL_ONERILERI.forEach(
            (alan, kural) ->
                    tespit.assertEquals(openDataPage.alanOnerisiOkuma(alan), kural, alan + " önerisi"));
    tespit.assertAll();

    ReportManager.step(ELLE_MASKELENECEK_ALAN + " maskeleniyor; uyarıdan düşmesi bekleniyor.");
    openDataPage.kolonaMaskelemeKuraliUygulama(ELLE_MASKELENECEK_ALAN);
    Assert.assertTrue(
            openDataPage.uyariAlanSayisiBekleme(isaretliAlanSayisi - 1),
            "Maskeleme sonrası uyarı " + (isaretliAlanSayisi - 1) + " alana düşmedi.");
    Assert.assertFalse(
            openDataPage.gozdenGecirilecekAlanlariOkuma().contains(ELLE_MASKELENECEK_ALAN),
            "Maskelenen alan hâlâ uyarıda: " + ELLE_MASKELENECEK_ALAN);

    ReportManager.step("Katalog bilgileri dolduruluyor ve önizlemeye geçiliyor.");
    openDataPage.veriSetiAdiGirme(TestDataUtil.dinamikAdOlusturma("otomasyon_kisisel_veri_seti"));
    openDataPage.sorumluBirimSecme(TestDataConfig.sorumluBirim());
    openDataPage.kategoriSecme(TestDataConfig.kategori());
    openDataPage.veriSetiOnizleme();

    // Elle maskelenen dışındaki alanlar, önerilen kuralın butonuyla uyarıda beklenir.
    Map<String, String> beklenenIslemler = new LinkedHashMap<>();
    BEKLENEN_KURAL_ONERILERI.forEach(
            (alan, kural) -> {
              if (!alan.equals(ELLE_MASKELENECEK_ALAN)) {
                beklenenIslemler.put(alan, KURAL_BUTONU.get(kural));
              }
            });

    ReportManager.step("Önizlemedeki kişisel veri uyarısı ve önerilen işlemler kontrol ediliyor.");
    Assert.assertEquals(
            openDataPage.kisiselVeriOnerileriniOkuma(),
            beklenenIslemler,
            "Önizleme kişisel veri uyarısı");
    Assert.assertTrue(
            openDataPage.kolonMaskelendiMi(ELLE_MASKELENECEK_ALAN),
            ELLE_MASKELENECEK_ALAN + " önizlemede Maskelendi değil.");

    ReportManager.step(ONERISI_UYGULANACAK_ALAN + " için önerilen maskeleme uygulanıyor.");
    openDataPage.kisiselVeriOnerisiniUygulama(
            ONERISI_UYGULANACAK_ALAN, KURAL_BUTONU.get("Maskeleme"));

    SoftAssert oneri = new SoftAssert();
    Map<String, String> kalanlar = openDataPage.kisiselVeriOnerileriniOkuma();
    oneri.assertFalse(
            kalanlar.containsKey(ONERISI_UYGULANACAK_ALAN),
            ONERISI_UYGULANACAK_ALAN + " uyarıdan düşmedi.");
    oneri.assertEquals(kalanlar.size(), isaretliAlanSayisi - 2, "Kalan işaretli alan sayısı");
    oneri.assertTrue(
            openDataPage.kolonMaskelendiMi(ONERISI_UYGULANACAK_ALAN),
            ONERISI_UYGULANACAK_ALAN + " önizlemede Maskelendi olmadı.");
    oneri.assertAll();

    ReportManager.info("KİŞİSEL VERİ TESPİTİ VE ÖNERİ KONTROLÜ BAŞARILI");
  }

  // =====================================================================
  // Yardımcılar
  // =====================================================================

  /** Ara adımda ekran görüntüsü alıp rapora ekler; alınamazsa testi etkilemez. */
  private void ekranGoruntusuEkle(TestContext context, String baslik, String dosyaAdi) {
    Path screenshot = ScreenshotUtil.takeScreenshot(context.page(), dosyaAdi);
    if (screenshot != null) {
      ReportManager.attachScreenshot(baslik, screenshot);
    }
  }
}