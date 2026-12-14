package com.bvakp.automation.pages.openData;

import com.bvakp.automation.model.KolonTanimi;
import com.bvakp.automation.pages.BasePage;
import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Açık Veri Portalı (kapalı portal) kaynak listesi ve veri seti oluşturma ekranı. */
public class OpenDataPage extends BasePage {

  /** Portal geçişinde tek oturum açma (SAML) yönlendirmelerinin bitmesi için üst sınır. */
  private static final double PORTAL_GECIS_TIMEOUT_MS = 30_000;

  private static final String KAYNAK_BULUNAMADI_MESAJI =
          "Henüz kaynak eklenmemiş. \"Kaynak Ekle\" ile başlayın.";

  public OpenDataPage(Page page) {

    super(page);
  }

  // =========================
  // Kaynak Oluşturma
  // =========================

  /** Sol menüden Açık Veri Portalı ekranına geçer. */
  public void acikVeriPortalinaGitme() {

    page.getByRole(
                    AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Açık Veri Yönetimi").setExact(true))
            .click();
  }

  /**
   * Kaynak seçim ekranında "Kaynak Tablo / Sorgu / Dosya" bölümü görünüyorsa true döner. Başlık
   * kaynak türleri eklendikçe uzadığı için başı eşlenir.
   */
  public boolean kaynakTabloSorguGoruntulendiMi() {
    return gorunurMu(page.getByText(Pattern.compile("^Kaynak Tablo / Sorgu")).first());
  }

  /**
   * Sağ üstteki "Açık Veri Portalı" butonuna tıklar ve açılan yeni sekmeyi döndürür. Tek oturum
   * açma (SAML) yönlendirmeleri bitip portal adresine dönülene kadar beklenir.
   */
  public Page portalaGecisYapma() {
    Locator buton =
            page.getByRole(
                    AriaRole.LINK,
                    new Page.GetByRoleOptions()
                            .setName("Açık Veri Portalı (yeni sekmede açılır)")
                            .setExact(true));
    URI hedef = URI.create(buton.getAttribute("href"));
    String portalKoku = hedef.getScheme() + "://" + hedef.getAuthority();

    Page portal = page.waitForPopup(buton::click);
    portal.waitForURL(
            adres -> adres.startsWith(portalKoku) && !adres.contains("saml2"),
            new Page.WaitForURLOptions().setTimeout(PORTAL_GECIS_TIMEOUT_MS));
    return portal;
  }

  /** Kaynak Ekle ekranını açar. */
  public void kaynakEklemeEkraniniAcma() {

    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Kaynak Ekle")).click();
  }

  /** Kaynak listede görünüyorsa true döner. */
  public boolean kaynakListedeMi(String kaynakAdi) {
    return gorunurMu(kaynakSatiri(kaynakAdi));
  }

  /**
   * Kaynak satırında oluşturulan ad ve açıklamanın birlikte görüntülendiğini kontrol eder.
   *
   * @param kaynakAdi kaynak adı
   * @param kaynakAciklamasi kaynak açıklaması
   * @return bilgiler doğruysa true
   */
  public boolean kaynakBilgileriDogruMu(String kaynakAdi, String kaynakAciklamasi) {

    Locator satir = kaynakSatiri(kaynakAdi);
    if (!gorunurMu(satir)) {
      return false;
    }

    String satirMetni = satir.innerText();
    return satirMetni.contains(kaynakAdi) && satirMetni.contains(kaynakAciklamasi);
  }

  /**
   * Belirtilen kaynak satırındaki Sil butonuna tıklar.
   *
   * <p>Güvenlik amacıyla yalnızca otomasyon tarafından oluşturulan kaynakların silinmesine izin
   * verilir.
   *
   * @param kaynakAdi silinecek kaynak adı
   */
  public void kaynakSilmeButonunaTiklama(String kaynakAdi) {

    if (!kaynakAdi.startsWith("otomasyon_")) {

      throw new IllegalArgumentException(
              "Otomasyon tarafından oluşturulmayan kaynak silinemez: " + kaynakAdi);
    }

    kaynakSatiri(kaynakAdi)
            .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Sil").setExact(true))
            .click();
  }

  /** Kaynağın satırındaki Görüntüle butonuna tıklar. */
  public void kaynakGoruntulemeyeTiklama(String kaynakAdi) {

    kaynakSatiri(kaynakAdi).getByLabel("Görüntüle").click();
  }

  /** Genel Bilgi sekmesine geçer. */
  public void genelBilgiSekmesineTiklama() {

    page.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Genel Bilgi").setExact(true))
            .click();
  }

  /**
   * Kaynak listede görünmüyorsa true döner (silinme veya ad değişikliği sonrası). Kayıt zaten yoksa
   * beklemeden döner.
   */
  public boolean kaynakListedeYokMu(String kaynakAdi) {
    return gorunmuyorMu(kaynakSatiri(kaynakAdi));
  }

  /** Kaynak detayında Kaynak Bilgileri ve Kayıt Bilgileri başlıkları görünüyorsa true döner. */
  public boolean genelBilgiSayfasiAcikMi() {
    Locator kaynakBilgileri =
            page.getByRole(
                    AriaRole.HEADING,
                    new Page.GetByRoleOptions().setName("Kaynak Bilgileri").setExact(true));
    Locator kayitBilgileri =
            page.getByRole(
                    AriaRole.HEADING,
                    new Page.GetByRoleOptions().setName("Kayıt Bilgileri").setExact(true));

    return gorunurMu(kaynakBilgileri) && gorunurMu(kayitBilgileri);
  }

  /** Önizleme sekmesine geçer. */
  public void onizlemeSekmesineTiklama() {

    page.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Önizleme").setExact(true))
            .click();
  }

  /** Önizleme sekmesinin açıklama metni ve en az bir veri hücresi görünüyorsa true döner. */
  public boolean onizlemeSayfasiGoruntulendiMi() {

    Locator aciklama =
            page.getByText(
                    "Kaynaktan gelen ham veridir; anonimleştirme kuralları henüz uygulanmamıştır.",
                    new Page.GetByTextOptions().setExact(true));

    return gorunurMu(aciklama) && gorunurMu(page.locator("td").first());
  }

  /**
   * Belirtilen kaynak satırındaki Düzenle butonuna tıklar.
   *
   * @param kaynakAdi düzenlenecek kaynak adı
   */
  public void kaynakDuzenlemeButonunaTiklama(String kaynakAdi) {

    kaynakSatiri(kaynakAdi).getByLabel("Düzenle").click();
  }

  /**
   * Kaynak ara alanına verilen kriteri yazar ve arama işlemini başlatır.
   *
   * @param aramaKriteri aranacak kaynak değeri
   */
  public void kaynakArama(String aramaKriteri) {

    Locator kaynakAramaAlani = page.getByPlaceholder("Kaynak ara");

    kaynakAramaAlani.fill(aramaKriteri);

    kaynakAramaAlani.press("Enter");
  }

  /**
   * Kaynak araması sonrasında arama kriterini içeren en az bir görünür kaynak kaydının yüklenmesini
   * bekler ve sonucu doğrular.
   *
   * @param aramaKriteri aranacak kaynak kriteri
   * @return kriteri içeren görünür kaynak varsa true
   */
  public boolean kaynakAramaSonuclariUygunMu(String aramaKriteri) {

    Locator eslesenKaynaklar =
            page.getByText(aramaKriteri, new Page.GetByTextOptions().setExact(false));

    try {

      /*
       * Arama sonrasında tablo asenkron yüklendiği için
       * ilk eşleşen kaydın görünür olması beklenir.
       */
      eslesenKaynaklar
              .first()
              .waitFor(
                      new Locator.WaitForOptions()
                              .setState(WaitForSelectorState.VISIBLE)
                              .setTimeout(15000));

    } catch (PlaywrightException e) {

      ReportManager.info(
              "Arama kriterini içeren görünür kaynak yüklenemedi" + " | Kriter: " + aramaKriteri);

      return false;
    }

    int gorunenKayitSayisi = 0;

    for (int i = 0; i < eslesenKaynaklar.count(); i++) {

      Locator kaynak = eslesenKaynaklar.nth(i);

      if (!kaynak.isVisible()) {
        continue;
      }

      String kaynakMetni = kaynak.innerText().trim();

      if (kaynakMetni.toLowerCase().contains(aramaKriteri.trim().toLowerCase())) {

        gorunenKayitSayisi++;

        ReportManager.info("Arama kriteriyle eşleşen kaynak bulundu" + " | Kaynak: " + kaynakMetni);
      }
    }

    ReportManager.info("Arama kriteriyle eşleşen görünür kaynak sayısı: " + gorunenKayitSayisi);

    return gorunenKayitSayisi > 0;
  }

  /** "Henüz kaynak eklenmemiş" mesajı görünüyorsa true döner. */
  public boolean kaynakBulunamadiMesajiVarMi() {
    return gorunurMu(kaynakBulunamadiMesaji(), 10_000);
  }

  /** "Henüz kaynak eklenmemiş" mesajı. */
  private Locator kaynakBulunamadiMesaji() {
    return page.getByText(KAYNAK_BULUNAMADI_MESAJI, new Page.GetByTextOptions().setExact(true));
  }

  /**
   * Kaynak ara alanına ön eki yazar ve bütün sonuç sayfalarını gezerek adı ön ekle (büyük/küçük
   * harf duyarlı) başlayan kaynakların adlarını döndürür. Hiç sonuç yoksa boş liste döner.
   */
  public List<String> kaynakAdlariniListeleme(String onEk) {

    kaynakArama(onEk);

    Locator satirlar = page.locator("[role='grid'] [role='row'][data-id]");
    Locator adlar = satirlar.locator("[data-field='name'] p");
    Locator bosListe = kaynakBulunamadiMesaji();

    // Arama sonucu gelene kadar eski (filtresiz) satırlar görünebilir; ad kontrolüyle beklenir.
    page.waitForCondition(
            () ->
                    bosListe.isVisible()
                            || (satirlar.count() > 0
                            && adlar.allInnerTexts().stream().allMatch(ad -> ad.contains(onEk))),
            new Page.WaitForConditionOptions().setTimeout(15_000));

    Set<String> kaynaklar = new LinkedHashSet<>();

    while (true) {
      for (String ad : adlar.allInnerTexts()) {
        if (ad.trim().startsWith(onEk)) {
          kaynaklar.add(ad.trim());
        }
      }

      Locator sonrakiSayfa = sayfaDugmesi(false);
      if (sonrakiSayfa.count() == 0 || !sonrakiSayfa.isEnabled()) {
        break;
      }
      sayfaDegistirme(sonrakiSayfa);
    }

    ReportManager.info("Ön ekle başlayan kaynak sayısı: " + kaynaklar.size());
    return new ArrayList<>(kaynaklar);
  }

  /**
   * Kaynağı arar, siler ve listeden kalktıysa true döner. Uygulama silmeye izin vermezse (ör.
   * kaynağa bağlı veri seti varsa) kayıt listede kalır ve false döner.
   */
  public boolean kaynakSilme(String kaynakAdi) {

    kaynakArama(kaynakAdi);
    if (!gorunurMu(kaynakSatiri(kaynakAdi))) {
      ReportManager.warn("Silinecek kaynak listede bulunamadı: " + kaynakAdi);
      return false;
    }

    kaynakSilmeButonunaTiklama(kaynakAdi);
    page.getByRole(AriaRole.DIALOG)
            .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Sil").setExact(true))
            .click();

    return kaynakListedeYokMu(kaynakAdi);
  }

  /** Verilen kaynak kaydını Veri Seti Oluşturma ekranında seçer. */
  public void kaynakSecme(String kaynakAdi) {

    kaynakSatiri(kaynakAdi).getByLabel("Seçim").check();
  }

  /** Kaynak kaydının seçili olduğunu kontrol eder. */
  public boolean kaynakSeciliMi(String kaynakAdi) {

    return kaynakSatiri(kaynakAdi).getByLabel("Seçim").isChecked();
  }

  /** Verilen kaynağın seçimini kaldırır. */
  public void kaynakSecimiKaldirma(String kaynakAdi) {

    kaynakSatiri(kaynakAdi).getByLabel("Seçim").uncheck();
  }

  /** Veri Seti Oluşturma ekranındaki İleri butonu. */
  private Locator ileriButonu() {
    return page.getByRole(
            AriaRole.BUTTON, new Page.GetByRoleOptions().setName("İleri").setExact(true));
  }

  /** Veri Seti Oluşturma ekranında sonraki adıma geçer. */
  public void veriSetiIleriGitme() {
    ileriButonu().click();
  }

  /** İleri butonu görünür ve pasifse true döner. */
  public boolean ileriPasifMi() {
    return gorunurMu(ileriButonu()) && ileriButonu().isDisabled();
  }

  /** İleri butonu 10 sn içinde aktif olursa true döner. */
  public boolean ileriAktifOlduMu() {
    try {
      page.waitForCondition(
              () -> ileriButonu().isEnabled(), new Page.WaitForConditionOptions().setTimeout(10_000));
      return true;
    } catch (PlaywrightException e) {
      return false;
    }
  }

  /** Taslak Olarak Kaydet butonuna tıklar. */
  public void taslakOlarakKaydetme() {
    page.getByRole(
                    AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Taslak Olarak Kaydet").setExact(true))
            .click();
  }

  /** Veri seti adını girer. */
  public void veriSetiAdiGirme(String veriSetiAdi) {

    page.getByLabel("Veri Seti Adı *").fill(veriSetiAdi);
  }

  /** Veri seti adı alanındaki değeri döndürür. */
  public String veriSetiAdiAlma() {

    return page.getByLabel("Veri Seti Adı *").inputValue();
  }

  /** Sorumlu Birim seçer; değer boşsa ilk seçeneği seçer. Seçilen metni döndürür. */
  public String sorumluBirimSecme(String sorumluBirim) {
    return listedenSecme("Sorumlu Birim", sorumluBirim);
  }

  /** Veri seti kategorisini seçer; değer boşsa ilk seçeneği seçer. Seçilen metni döndürür. */
  public String kategoriSecme(String kategori) {
    return listedenSecme("Kategori", kategori);
  }

  /** Kullanım lisansını seçer; değer boşsa ilk seçeneği seçer. Seçilen metni döndürür. */
  public String kullanimLisansiSecme(String lisans) {
    return listedenSecme("Kullanım Lisansı", lisans);
  }

  /**
   * Açılır listeden verilen metni içeren seçeneği seçer; değer boşsa ilk seçilebilir seçeneği
   * seçer. Ortamlar arasında liste içerikleri farklı olduğu için seçilen gerçek metin döndürülür.
   */
  private String listedenSecme(String alanAdi, String deger) {
    page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName(alanAdi)).click();

    Locator secenekler =
            page.locator("[role='listbox'] [role='option']:not([aria-disabled='true'])");
    Locator secenek =
            (deger == null || deger.isBlank())
                    ? secenekler.first()
                    : secenekler.filter(new Locator.FilterOptions().setHasText(deger)).first();

    String secilen = secenek.innerText().trim();
    secenek.click();
    return secilen;
  }

  /** Veri seti açıklamasını girer. */
  public void veriSetiAciklamasiGirme(String aciklama) {

    page.getByLabel("Açıklama").fill(aciklama);
  }

  /** Veri seti açıklamasını döndürür. */
  public String veriSetiAciklamasiAlma() {

    return page.getByLabel("Açıklama").inputValue();
  }

  /** Veri seti önizleme ekranına geçer. */
  public void veriSetiOnizleme() {

    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Önizle").setExact(true))
            .click();
  }

  /** Veri setini onaya gönderir. */
  public void veriSetiOnayaGonderme() {

    page.getByRole(
                    AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Onaya Gönder").setExact(true))
            .click();
  }

  /** Onaya gönderme işlemindeki ikinci onay butonuna tıklar. */
  public void onayaGondermeyiOnaylama() {

    page.getByRole(
                    AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Onaya Gönder").setExact(true))
            .click();
  }

  /** "Veri seti oluşturuldu ve KVKK..." bildirimi görünüyorsa true döner. */
  public boolean kvkkOnayinaGonderildiMi() {
    return gorunurMu(
            page.getByText(
                    "Veri seti oluşturuldu ve KVKK", new Page.GetByTextOptions().setExact(false)));
  }

  /** Veri seti adı zorunlu alan mesajı görünüyorsa true döner. */
  public boolean veriSetiAdiZorunluMesajiVarMi() {
    return gorunurMu(
            page.getByText("Veri seti adı zorunludur.", new Page.GetByTextOptions().setExact(true)),
            10_000);
  }

  /** Sorumlu birim zorunlu alan mesajı görünüyorsa true döner. */
  public boolean sorumluBirimZorunluMesajiVarMi() {
    return gorunurMu(
            page.getByText("Sorumlu birim zorunludur.", new Page.GetByTextOptions().setExact(true)),
            10_000);
  }

  /** Kategori zorunlu alan mesajı görünüyorsa true döner. */
  public boolean kategoriZorunluMesajiVarMi() {
    return gorunurMu(
            page.getByText("Kategori zorunludur.", new Page.GetByTextOptions().setExact(true)), 10_000);
  }

  /** Kolonun Anonimleştirme Kuralı olarak "Maskele" seçer. */
  public void kolonaMaskelemeKuraliUygulama(String kolonAdi) {

    Locator kolonSatiri = page.locator("[role='row'][data-id='" + kolonAdi + "']");
    kolonSayfasinaGitme(kolonSatiri);

    kolonSatiri.locator("[data-field='__rule'] [role='combobox']").click();

    page.locator("li[role='option'][data-value='MASK']").click();
  }

  /** Alan Seçimi'nde kolonun onay kutusunu kaldırır; kolon yayından hariç tutulur. */
  public void alanSecimiKaldirma(String kolonAdi) {
    Locator kolonSatiri = page.locator("[role='row'][data-id='" + kolonAdi + "']");
    kolonSayfasinaGitme(kolonSatiri);
    kolonSatiri.locator("[data-field='__included'] input[type='checkbox']").uncheck();
  }

  /** Kolon yayına dahilse (onay kutusu işaretliyse) true döner; satır o anki sayfada olmalıdır. */
  public boolean alanSeciliMi(String kolonAdi) {
    return page.locator(
                    "[role='row'][data-id='"
                            + kolonAdi
                            + "'] [data-field='__included'] input[type='checkbox']")
            .isChecked();
  }

  /**
   * Kolonun Anonimleştirme Kuralı hücresindeki metni döndürür (ör. "Kural Yok", "Hariç tutuldu");
   * satır o anki sayfada olmalıdır.
   */
  public String kolonKuraliAlma(String kolonAdi) {
    return page.locator("[role='row'][data-id='" + kolonAdi + "'] [data-field='__rule']")
            .innerText()
            .trim();
  }

  /** Önizleme ve KVKK Kontrolü ekranındaki tablonun kolon başlıkları. */
  public List<String> onizlemeBasliklariniOkuma() {
    Locator tablo = page.locator("table:has(thead)");
    tablo.locator("tbody tr").first().waitFor();
    return tablo.locator("thead th p").allInnerTexts().stream().map(String::trim).toList();
  }

  /** Kolon tablosunu baştan başlayarak, verilen satır görünene kadar sayfa sayfa gezer. */
  private void kolonSayfasinaGitme(Locator kolonSatiri) {
    page.locator("[role='grid'] [role='row'][data-id]").first().waitFor();

    // Birinci sayfaya döner.
    while (sayfaDugmesi(true).isEnabled() && kolonSatiri.count() == 0) {
      sayfaDegistirme(sayfaDugmesi(true));
    }
    // Satır bulunana ya da son sayfaya gelinene kadar ilerler.
    while (kolonSatiri.count() == 0 && sayfaDugmesi(false).isEnabled()) {
      sayfaDegistirme(sayfaDugmesi(false));
    }
  }

  /** Kolon tablosunun önceki (true) ya da sonraki (false) sayfa düğmesi. */
  private Locator sayfaDugmesi(boolean onceki) {
    Locator dugmeler =
            page.locator(".MuiDataGrid-footerContainer .MuiTablePagination-actions button");
    return onceki ? dugmeler.first() : dugmeler.last();
  }

  /** Düğmeye basar ve tablonun ilk satırı değişene kadar bekler. */
  private void sayfaDegistirme(Locator dugme) {
    String ilkSatir =
            page.locator("[role='grid'] [role='row'][data-id]").first().getAttribute("data-id");
    dugme.click();
    page.locator("[role='grid'] [role='row'][data-id='" + ilkSatir + "']")
            .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
  }

  // =========================
  // Kaynak listesi sayfalama
  // =========================

  /**
   * Kaynak listesinin sunucudan yüklenmesini bekler: ilk satır ya da "Henüz kaynak eklenmemiş"
   * mesajı görünene kadar. Liste yüklenmeden alt bilgi "0–0 of 0" gösterir.
   */
  public void kaynakListesiYuklenmeBekleme() {
    page.locator("[role='grid'] [role='row'][data-id]")
            .first()
            .or(kaynakBulunamadiMesaji())
            .waitFor();
  }

  /** Kaynak listesinin alt bilgisindeki kayıt aralığı (ör. "1–10 of 240"). */
  public String sayfaAraligiOkuma() {
    return page.locator(".MuiDataGrid-footerContainer .MuiTablePagination-displayedRows")
            .innerText()
            .trim();
  }

  /** "Sayfa başına satır" alanında seçili değer. */
  public int sayfaBasinaKayitOkuma() {
    return Integer.parseInt(sayfaBasinaSecimi().innerText().trim());
  }

  /** "Sayfa başına satır" listesindeki seçenekler (ör. [10, 25, 50]); liste kapatılır. */
  public List<Integer> sayfaBasinaSecenekleriOkuma() {
    sayfaBasinaSecimi().click();
    Locator secenekler = page.locator("li[role='option'].MuiTablePagination-menuItem");
    secenekler.first().waitFor();
    List<Integer> degerler =
            secenekler.all().stream()
                    .map(secenek -> Integer.parseInt(secenek.getAttribute("data-value")))
                    .toList();
    page.keyboard().press("Escape");
    secenekler.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
    return degerler;
  }

  /** Sayfa başına kayıt sayısını seçer ve kayıt aralığının değişmesini bekler. */
  public void sayfaBasinaKayitSecme(int adet) {
    String onceki = sayfaAraligiOkuma();
    sayfaBasinaSecimi().click();
    page.locator("li[role='option'].MuiTablePagination-menuItem[data-value='" + adet + "']")
            .click();
    page.waitForCondition(() -> !sayfaAraligiOkuma().equals(onceki));
  }

  /**
   * Sayfadaki son kaydın sıra numarası (ör. 25 kayıtlık ilk sayfada 25). Tablo yalnız görünen
   * satırları çizer ve sayfa boyu değişince satırları aralık yazısından sonra çizer. Bu yüzden
   * son satır beklenen sıraya gelene kadar (en fazla 10 sn) tablonun sonuna kaydırılır; gelmezse
   * okunan değer döner ve karşılaştırmayı test yapar.
   */
  public int sayfadakiSonKayitSirasi(int beklenen) {
    Locator kaydirma = page.locator(".MuiDataGrid-virtualScroller").first();
    try {
      page.waitForCondition(
              () -> {
                kaydirma.evaluate("e => { e.scrollTop = e.scrollHeight; }");
                return enBuyukSatirSirasi() == beklenen;
              },
              new Page.WaitForConditionOptions().setTimeout(10_000));
    } catch (PlaywrightException e) {
      // Beklenen satıra ulaşılamadı; gerçek değer döner, test karşılaştırır.
    }
    return enBuyukSatirSirasi();
  }

  /** Çizilmiş satırların en büyük sıra numarası (aria-rowindex'ten başlık satırı düşülür). */
  private int enBuyukSatirSirasi() {
    Object enBuyuk =
            page.locator("[role='grid'] [role='row'][data-id]")
                    .evaluateAll(
                            "satirlar => Math.max(0, ...satirlar.map(s => Number(s.getAttribute('aria-rowindex'))))");
    return ((Number) enBuyuk).intValue() - 1;
  }

  /**
   * Kaynak listesinde şu an gösterilen satır sayısı. Tablo satırları aralık yazısından sonra
   * çizebildiği için satır sayısı aralıktaki kayıt sayısına (ör. "1–10 of 320" için 10) gelene
   * kadar en fazla 10 sn beklenir; gelmezse okunan değer döner ve karşılaştırmayı test yapar.
   */
  public int kaynakSatirSayisiOkuma() {
    Locator satirlar = page.locator("[role='grid'] [role='row'][data-id]");
    Matcher aralik = Pattern.compile("(\\d+)\\D+(\\d+)").matcher(sayfaAraligiOkuma());
    if (aralik.find()) {
      int beklenen = Integer.parseInt(aralik.group(2)) - Integer.parseInt(aralik.group(1)) + 1;
      try {
        page.waitForCondition(
                () -> satirlar.count() == beklenen,
                new Page.WaitForConditionOptions().setTimeout(10_000));
      } catch (PlaywrightException e) {
        // Satır sayısı aralığa ulaşmadı; gerçek değer döner, test karşılaştırır.
      }
    }
    return satirlar.count();
  }

  /** Önceki sayfa düğmesi tıklanabiliyorsa true döner. */
  public boolean oncekiSayfaVarMi() {
    return sayfaDugmesi(true).isEnabled();
  }

  /** Sonraki (true) ya da önceki (false) sayfaya geçer; ilk satır değişene kadar bekler. */
  public void kaynakSayfasiDegistirme(boolean sonraki) {
    sayfaDegistirme(sayfaDugmesi(!sonraki));
  }

  /** Kaynak listesinin "Sayfa başına satır" seçim alanı. */
  private Locator sayfaBasinaSecimi() {
    return page.locator(".MuiDataGrid-footerContainer .MuiTablePagination-select[role='combobox']");
  }

  /** Önizlemede verilen kolon adı görünüyorsa true döner. */
  public boolean onizlemeKolonuGoruntulendiMi(String kolonAdi) {
    return gorunurMu(page.getByText(kolonAdi, new Page.GetByTextOptions().setExact(true)));
  }

  /** Önizlemede "Maskelendi" etiketi görünüyorsa true döner. */
  public boolean maskelendiBilgisiVarMi() {
    return gorunurMu(page.getByText("Maskelendi", new Page.GetByTextOptions().setExact(true)));
  }

  /**
   * Anonimleştirilmiş önizleme tablosunda yıldız karakterleriyle maskelenmiş veri bulunup
   * bulunmadığını kontrol eder.
   */
  public boolean maskelenmisVeriGoruntulendiMi() {

    Locator hucreler = page.getByRole(AriaRole.CELL);

    int hucreSayisi = hucreler.count();

    for (int i = 0; i < hucreSayisi; i++) {

      Locator hucre = hucreler.nth(i);

      if (!hucre.isVisible()) {
        continue;
      }

      String hucreMetni = hucre.innerText().trim();

      /*
       * Maskelenmiş değerlerde en az
       * dört yıldız bulunması beklenir.
       */
      if (hucreMetni.contains("****")) {

        ReportManager.info("Maskelenmiş veri bulundu" + " | Değer: " + hucreMetni);

        return true;
      }
    }

    return false;
  }

  /**
   * Kaynak adı birebir eşleşen satır. Beklemez: tıklama ve okuma metotları kendileri bekler,
   * görünürlük kontrolleri gorunurMu / gorunmuyorMu ile yapılır.
   */
  private Locator kaynakSatiri(String kaynakAdi) {

    Locator kaynakAdiLocator =
            page.getByText(kaynakAdi, new Page.GetByTextOptions().setExact(true));

    return page.getByRole(AriaRole.ROW)
            .filter(new Locator.FilterOptions().setHas(kaynakAdiLocator));
  }

  /**
   * "Alan Seçimi ve Anonimleştirme" ekranındaki kolon tablosunu okur: kolon adı, veri tipi,
   * anonimleştirme kuralı ve yayına dahil olup olmadığı.
   *
   * <p>Kurallar uygulandıktan sonra çağrılmalıdır; okunan değerler kamuya açık portaldaki veri
   * sözlüğü, API alanları ve maskeleme kontrolleri için beklenen değerdir.
   */
  public List<KolonTanimi> alanTanimlariniOkuma() {

    Locator satirlar = page.locator("[role='grid'] [role='row'][data-id]");
    satirlar.first().waitFor();

    Map<String, KolonTanimi> kolonlar = new LinkedHashMap<>();

    while (true) {
      for (Locator satir : satirlar.all()) {
        String ad = satir.getAttribute("data-id");
        if (!kolonlar.containsKey(ad)) {
          Locator kuralHucresi = satir.locator("[data-field='__rule']");
          kolonlar.put(
                  ad,
                  new KolonTanimi(
                          ad,
                          satir.locator("[data-field='dataType']").innerText().trim(),
                          kuralHucresi.locator("input[aria-hidden='true']").inputValue(),
                          kuralHucresi.locator("[role='combobox']").innerText().trim(),
                          satir.locator("[data-field='__included'] input[type='checkbox']").isChecked()));
        }
      }

      if (!sayfaDugmesi(false).isEnabled()) {
        break;
      }
      sayfaDegistirme(sayfaDugmesi(false));
    }

    ReportManager.info("Okunan kolon sayısı: " + kolonlar.size());
    return new ArrayList<>(kolonlar.values());
  }

  /**
   * "Önizleme ve KVKK Kontrolü" ekranındaki anonimleştirilmiş önizleme tablosunu (ilk 10 kayıt)
   * kolon adı → değer eşlemesi olarak okur.
   */
  public List<Map<String, String>> onizlemeKayitlariniOkuma() {

    Locator tablo = page.locator("table:has(thead)");
    tablo.locator("tbody tr").first().waitFor();

    List<String> basliklar =
            tablo.locator("thead th p").allInnerTexts().stream().map(String::trim).toList();

    Locator satirlar = tablo.locator("tbody tr");
    List<Map<String, String>> kayitlar = new ArrayList<>();

    for (int i = 0; i < satirlar.count(); i++) {
      List<String> hucreler = satirlar.nth(i).locator("td").allInnerTexts();

      Map<String, String> kayit = new LinkedHashMap<>();
      for (int j = 0; j < basliklar.size() && j < hucreler.size(); j++) {
        kayit.put(basliklar.get(j), hucreler.get(j).trim());
      }
      kayitlar.add(kayit);
    }

    return kayitlar;
  }

  /** Yetki hatası uyarısının metni (SECURITY.ACCESS_DENIED); uyarı yoksa boş metin. */
  public String yetkiHatasiOkuma() {
    Locator uyari =
            page.getByRole(AriaRole.ALERT)
                    .filter(new Locator.FilterOptions().setHasText("SECURITY.ACCESS_DENIED"));
    return gorunurMu(uyari) ? uyari.innerText().trim() : "";
  }

  // =====================================================================
  // Güncelleme Takvimi (Yayın Şekli)
  // =====================================================================

  private Locator siklikAlani() {
    return page.getByLabel("Sıklık");
  }

  private Locator aralikAlani() {
    return page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Aralık"));
  }

  private Locator takvimBaslangiciAlani() {
    return page.getByLabel("Takvim Başlangıcı");
  }

  /** Yayın Şekli'ni seçer (ör. "Manuel", "Periyodik"). Seçilen metni döndürür. */
  public String yayinSekliSecme(String yayinSekli) {
    return listedenSecme("Yayın Şekli", yayinSekli);
  }

  /** Takvim Başlangıcı, Sıklık ve Aralık alanları görünüyorsa true döner. */
  public boolean periyodikAlanlarGorunurMu() {
    return gorunurMu(takvimBaslangiciAlani())
            && gorunurMu(siklikAlani())
            && gorunurMu(aralikAlani());
  }

  /** Sıklık ve Aralık alanları görünmüyorsa true döner. */
  public boolean periyodikAlanlarGizliMi() {
    return gorunmuyorMu(siklikAlani()) && gorunmuyorMu(aralikAlani());
  }

  /** Sıklık alanı zorunlu işaretliyse true döner. */
  public boolean siklikZorunluMu() {
    return (Boolean) siklikAlani().evaluate("e => e.required");
  }

  /** Aralık alanı zorunlu işaretliyse true döner. */
  public boolean aralikZorunluMu() {
    return "true".equals(aralikAlani().getAttribute("aria-required"));
  }

  /** Takvim Başlangıcı alanındaki tarihi döndürür (ör. "08.12.2026"). */
  public String takvimBaslangiciAlma() {
    return takvimBaslangiciAlani().inputValue();
  }

  /** Sıklık değerini girer. */
  public void siklikGirme(String siklik) {
    siklikAlani().fill(siklik);
  }

  /** Sıklık alanındaki değeri döndürür. */
  public String siklikAlma() {
    return siklikAlani().inputValue();
  }

  /** Aralık listesinden adı tam eşleşen seçeneği seçer. */
  public void aralikSecme(String aralik) {
    aralikAlani().click();
    page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(aralik).setExact(true))
            .click();
  }

  /** Aralık alanında görünen değeri döndürür. */
  public String aralikAlma() {
    return aralikAlani().innerText().trim();
  }

  // =====================================================================
  // Kişisel veri tespiti (Alan Seçimi ve Önizleme adımları)
  // =====================================================================

  /** Alan Seçimi'ndeki "N alanı gözden geçirin" uyarısı. */
  private Locator gozdenGecirUyarisi() {
    return page.getByRole(AriaRole.ALERT)
            .filter(new Locator.FilterOptions().setHasText("alanı gözden geçirin"));
  }

  /** Uyarıda listelenen alanlar; uyarı yoksa boş liste. */
  public List<String> gozdenGecirilecekAlanlariOkuma() {
    if (!gorunurMu(gozdenGecirUyarisi())) {
      return List.of();
    }
    return gozdenGecirUyarisi().locator("li").allInnerTexts().stream().map(String::trim).toList();
  }

  /**
   * Uyarı "N alanı gözden geçirin" olana kadar bekler. Kural seçilince uyarı kendiliğinden
   * güncellenir; hemen okunursa eski sayı gelebilir.
   */
  public boolean uyariAlanSayisiBekleme(int sayi) {
    return gorunurMu(
            gozdenGecirUyarisi()
                    .filter(new Locator.FilterOptions().setHasText(sayi + " alanı gözden geçirin")));
  }

  /** "İşaretli alanlar (N)" sekmesindeki N. */
  public int isaretliAlanSayisiOkuma() {
    Locator sekme =
            page.getByRole(
                    AriaRole.TAB,
                    new Page.GetByRoleOptions().setName(Pattern.compile("^İşaretli alanlar \\(\\d+\\)$")));
    Matcher sayi = Pattern.compile("\\((\\d+)\\)").matcher(sekme.innerText());
    return sayi.find() ? Integer.parseInt(sayi.group(1)) : 0;
  }

  /** Alan satırındaki öneri ("Öneri: Maskeleme" → "Maskeleme"); öneri yoksa boş metin. */
  public String alanOnerisiOkuma(String alan) {
    Locator satir =
            page.getByRole(AriaRole.ROW)
                    .filter(
                            new Locator.FilterOptions()
                                    .setHas(
                                            page.getByPlaceholder(
                                                    alan, new Page.GetByPlaceholderOptions().setExact(true))));
    Locator oneri = satir.getByText(Pattern.compile("^Öneri: "));
    return gorunurMu(oneri) ? oneri.innerText().replace("Öneri:", "").trim() : "";
  }

  /** Önizleme'deki "Kişisel veri içerebilecek alanlar var" tablosu. */
  private Locator kisiselVeriTablosu() {
    return page.getByRole(
            AriaRole.TABLE,
            new Page.GetByRoleOptions().setName("Kişisel veri içerebilecek alanlar var"));
  }

  /** Önizleme uyarısındaki alanlar ve önerilen işlemleri (alan → "Alanı maskele" gibi). */
  public Map<String, String> kisiselVeriOnerileriniOkuma() {
    Map<String, String> oneriler = new LinkedHashMap<>();
    if (!gorunurMu(kisiselVeriTablosu())) {
      return oneriler;
    }
    for (Locator satir : kisiselVeriTablosu().locator("tbody tr").all()) {
      oneriler.put(
              satir.locator("td").nth(0).innerText().trim(),
              satir.locator("td").nth(2).innerText().trim());
    }
    return oneriler;
  }

  /**
   * Önizleme uyarısındaki önerilen işlemi uygular (ör. "yolcu_adi: Alanı maskele"). Sayfa
   * yenilendiği için buton kalkana kadar beklenir.
   */
  public void kisiselVeriOnerisiniUygulama(String alan, String islem) {
    Locator buton =
            page.getByRole(
                    AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName(alan + ": " + islem).setExact(true));
    buton.click();
    buton.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
  }

  /** Önizleme tablosunda kolon başlığında "Maskelendi" etiketi varsa true. */
  public boolean kolonMaskelendiMi(String kolon) {
    Locator baslik =
            page.getByRole(AriaRole.COLUMNHEADER)
                    .filter(
                            new Locator.FilterOptions()
                                    .setHas(page.getByText(kolon, new Page.GetByTextOptions().setExact(true))));
    return gorunurMu(baslik.getByText("Maskelendi", new Locator.GetByTextOptions().setExact(true)));
  }
}