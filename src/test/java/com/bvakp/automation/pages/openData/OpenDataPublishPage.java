package com.bvakp.automation.pages.openData;

import com.bvakp.automation.model.YayinAyarlari;
import com.bvakp.automation.pages.BasePage;
import com.bvakp.automation.reporting.ReportManager;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Açık Veri Portalı "Veri Seti Yönetimi" sekmesi: veri seti listesi, satır işlemleri (KVKK
 * onay/red, yayınla, arşivle, sil, güncelle, düzenle) ve onay popup'ları.
 *
 * <p>Statü, portal aktarımı ve versiyon gibi asenkron değişiklikler, liste belirli aralıklarla
 * yenilenerek beklenir (bkz. {@link #listedeBekle}). Bekleme metotları true/false döner; doğrulama
 * testte yapılır.
 */
public class OpenDataPublishPage extends BasePage {

  private static final int SATIR_TIMEOUT_MS = 10_000;
  private static final int ARAMA_SONUCU_TIMEOUT_MS = 10_000;
  private static final int POPUP_TIMEOUT_MS = 10_000;
  private static final int STATU_TIMEOUT_MS = 120_000;
  private static final int STATU_YENILEME_ARALIGI_MS = 3_000;
  private static final int PORTAL_AKTARIM_TIMEOUT_MS = 180_000;
  private static final int PORTAL_YENILEME_ARALIGI_MS = 5_000;
  private static final int VERSIYON_TIMEOUT_MS = 120_000;
  private static final int VERSIYON_YENILEME_ARALIGI_MS = 3_000;
  private static final int SILINME_TIMEOUT_MS = 60_000;
  private static final int SILINME_YENILEME_ARALIGI_MS = 3_000;

  private static final String KAYIT_BULUNAMADI = "Kayıt bulunamadı";
  private static final String DATA_API_ETIKETI = "Data API";
  private static final String KVKK_NOTU_ETIKETI = "Portaldaki KVKK Notu";
  private static final String PLANLANDI = "Planlandı";
  private static final String YENIDEN_YAYINLA = "Yeniden Yayınla";
  private static final String REVIZE_TALEP_ET = "Revize Talep Et";
  private static final String REVIZE_ISTENDI = "Yayındaki veri seti için revize istendi";

  private final Locator veriSetiYonetimiSekmesi;
  private final Locator aramaAlani;
  private final Locator kayitBulunamadiMesaji;

  /** Satır işlemlerinden sonra açılan onay popup'ı. */
  private final Locator popup;

  private final Locator popupAciklamaInput;
  private final Locator revizeGerekcesiInput;

  public OpenDataPublishPage(Page page) {

    super(page);

    this.veriSetiYonetimiSekmesi =
            page.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Veri Seti Yönetimi"));
    this.aramaAlani = page.getByPlaceholder("Veri seti ara");
    this.kayitBulunamadiMesaji = page.getByText(KAYIT_BULUNAMADI);

    this.popup = page.getByRole(AriaRole.DIALOG);
    this.popupAciklamaInput = popup.locator("textarea[name='text']");
    this.revizeGerekcesiInput = popup.locator("textarea:not([aria-hidden='true'])").first();
  }

  // =====================================================================
  // Liste ve arama
  // =====================================================================

  /** Veri Seti Yönetimi sekmesine geçer. */
  public void veriSetiYonetimiSekmesineGecme() {
    veriSetiYonetimiSekmesi.click();
  }

  /** Veri seti adının tam eşleştiği satır. */
  public Locator veriSetiSatiri(String veriSetiAdi) {
    return page.locator("[role='row']")
            .filter(
                    new Locator.FilterOptions()
                            .setHas(
                                    page.locator("[role='gridcell'][data-field='name']")
                                            .getByText(veriSetiAdi, new Locator.GetByTextOptions().setExact(true))));
  }

  /**
   * Arama alanına veri seti adını yazar ve sonucun (eşleşen satır veya "Kayıt bulunamadı")
   * gelmesini bekler.
   */
  public void veriSetiArama(String veriSetiAdi) {

    aramaAlani.fill(veriSetiAdi);

    try {
      veriSetiSatiri(veriSetiAdi)
              .or(kayitBulunamadiMesaji)
              .first()
              .waitFor(new Locator.WaitForOptions().setTimeout(ARAMA_SONUCU_TIMEOUT_MS));
    } catch (PlaywrightException e) {
      // Sonuç gelmediyse çağıran metot kendi kontrolünde anlamlı hatayı verir.
    }
  }

  /** Listede okunan bir veri setinin adı ve statüsü (ör. "Yayında"). */
  public record VeriSetiSatiri(String ad, String durum) {}

  /**
   * Arama alanına ön eki yazar ve bütün sonuç sayfalarını gezerek adı ön ekle (büyük/küçük harf
   * duyarlı) başlayan veri setlerini statüleriyle döndürür. Hiç sonuç yoksa boş liste döner.
   */
  public List<VeriSetiSatiri> veriSetleriniListeleme(String onEk) {

    aramaAlani.fill(onEk);

    Locator satirlar = page.locator("[role='row'][data-id]");

    // Arama sonucu gelene kadar eski (filtresiz) satırlar görünebilir; ad kontrolüyle beklenir.
    page.waitForCondition(
            () ->
                    kayitBulunamadiMesaji.isVisible()
                            || (satirlar.count() > 0
                            && satirlar.locator("[data-field='name'] p").allInnerTexts().stream()
                            .allMatch(ad -> ad.contains(onEk))),
            new Page.WaitForConditionOptions().setTimeout(ARAMA_SONUCU_TIMEOUT_MS));

    Map<String, VeriSetiSatiri> veriSetleri = new LinkedHashMap<>();

    while (true) {
      for (Locator satir : satirlar.all()) {
        String ad = satir.locator("[data-field='name'] p").first().innerText().trim();
        if (ad.startsWith(onEk)) {
          String durum = durumEtiketi(satir.locator("[data-field='state']")).trim();
          veriSetleri.putIfAbsent(ad, new VeriSetiSatiri(ad, durum));
        }
      }

      Locator sonrakiSayfa =
              page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Go to next page"));
      if (sonrakiSayfa.count() == 0 || !sonrakiSayfa.isEnabled()) {
        break;
      }

      String ilkSatir = satirlar.first().getAttribute("data-id");
      sonrakiSayfa.click();
      page.locator("[role='row'][data-id='" + ilkSatir + "']")
              .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
    }

    ReportManager.info("Ön ekle başlayan veri seti sayısı: " + veriSetleri.size());
    return new ArrayList<>(veriSetleri.values());
  }

  /** Arama alanı veri seti adını içeriyor ve tabloda tam eşleşen satır varsa true. */
  public boolean aramaSonucuEslesiyorMu(String veriSetiAdi) {

    String aramaDegeri = aramaAlani.inputValue().trim();

    if (!veriSetiAdi.equals(aramaDegeri)) {
      ReportManager.warn(
              "Arama alanı eşleşmiyor. Beklenen: " + veriSetiAdi + " | Gerçek: " + aramaDegeri);
      return false;
    }

    return gorunurMu(veriSetiSatiri(veriSetiAdi), SATIR_TIMEOUT_MS);
  }

  /**
   * Satırdaki butona tıklar ve onay penceresinin açılmasını bekler. Tablo arama sonrası yeniden
   * çizilirken yapılan tıklama boşa gidebildiği için pencere açılmazsa bir kez daha tıklanır.
   */
  private void satirButonunaTiklaVePencereyiBekle(String veriSetiAdi, String butonAdi) {
    for (int deneme = 1; deneme <= 2; deneme++) {
      satirButonunaTikla(veriSetiAdi, butonAdi);
      if (gorunurMu(popup, POPUP_TIMEOUT_MS)) {
        return;
      }
      ReportManager.warn("'" + butonAdi + "' penceresi açılmadı, tekrar deneniyor: " + veriSetiAdi);
    }
    throw new IllegalStateException("'" + butonAdi + "' penceresi açılmadı: " + veriSetiAdi);
  }

  // =====================================================================
  // Satır işlemleri
  // =====================================================================

  /** Veri setinin satırındaki Görüntüle butonuna tıklar. */
  public void goruntuleTiklama(String veriSetiAdi) {
    satirButonunaTikla(veriSetiAdi, "Görüntüle");
  }

  /** Veri setinin satırındaki KVKK Onayla butonuna tıklar. */
  public void kvkkOnaylaTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "KVKK Onayla");
  }

  /** Veri setinin satırındaki KVKK Reddet butonuna tıklar. */
  public void kvkkReddetTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "KVKK Reddet");
  }

  /** Veri setinin satırındaki Yayınla butonuna tıklar. */
  public void yayinlaTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "Yayınla");
  }

  /** Veri setinin satırındaki Yayını Reddet butonuna tıklar. */
  public void yayiniReddetTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "Yayını Reddet");
  }

  /** Veri setinin satırındaki Arşivle butonuna tıklar. */
  public void arsivleTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "Arşivle");
  }

  /** Veri setinin satırındaki Sil butonuna tıklar. */
  public void silTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "Sil");
  }

  /** Veri setinin satırındaki Güncelle butonuna tıklar. */
  public void guncelleTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "Güncelle");
  }

  /** Veri setinin satırındaki Düzenle butonuna tıklar. */
  public void duzenleTiklama(String veriSetiAdi) {
    satirButonunaTikla(veriSetiAdi, "Düzenle");
  }
  /** Veri setinin satırındaki Yeniden Yayınla butonuna tıklar. */
  public void yenidenYayinlaTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, YENIDEN_YAYINLA);
  }
  /** Veri setinin satırındaki Revize Et butonuna tıklar ve Revize Talebi ekranını bekler. */
  public void revizeEtTiklama(String veriSetiAdi) {
    satirButonunaTikla(veriSetiAdi, "Revize Et");
    revizeGerekcesiInput.waitFor();
  }

  /** Veri setini arar, satırın görünmesini bekler ve satırdaki butona tıklar. */
  private void satirButonunaTikla(String veriSetiAdi, String butonAdi) {

    veriSetiArama(veriSetiAdi);

    Locator satir = veriSetiSatiri(veriSetiAdi);
    if (!gorunurMu(satir, SATIR_TIMEOUT_MS)) {
      throw new IllegalStateException(
              "Veri seti listede bulunamadı: "
                      + veriSetiAdi
                      + " ('"
                      + butonAdi
                      + "' işlemi yapılamadı)");
    }

    satir.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(butonAdi)).click();
  }

  // =====================================================================
  // Onay popup'ları
  // =====================================================================

  /** Açık onay penceresindeki açıklama (ret nedeni) alanını doldurur. */
  public void popupAciklamaGirme(String aciklama) {
    popupAciklamaInput.fill(aciklama);
  }

  /** Açık onay penceresindeki açıklama (ret nedeni) alanının değeri. */
  public String popupAciklamaAlma() {
    return popupAciklamaInput.inputValue();
  }

  /** KVKK onay penceresinde Onayla'ya tıklar. */
  public void popupOnaylaTiklama() {
    popupButonunaTikla("Onayla");
  }

  /** KVKK red ve yayın red pencerelerinde Reddet'e tıklar. */
  public void popupReddetTiklama() {
    popupButonunaTikla("Reddet");
  }

  /** Yayınla penceresinde Yayınla'ya tıklar. */
  public void popupYayinlaTiklama() {
    popupButonunaTikla("Yayınla");
  }

  /** Arşivle penceresinde Arşivle'ye tıklar. */
  public void popupArsivleTiklama() {
    popupButonunaTikla("Arşivle");
  }

  /** Sil penceresinde Sil'e tıklar. */
  public void popupSilTiklama() {
    popupButonunaTikla("Sil");
  }

  /** Güncelle penceresinde Güncelle'ye tıklar. */
  public void popupGuncelleTiklama() {
    popupButonunaTikla("Güncelle");
  }

  /** Düzenleme sonrası çıkan pencerede Onaya Gönder'e tıklar. */
  public void popupOnayaGonderTiklama() {
    popupButonunaTikla("Onaya Gönder");
  }

  /** Açık pencereyi İptal ile kapatır. */
  public void popupIptalTiklama() {
    popupButonunaTikla("İptal");
  }

  /** Yeniden Yayınla penceresinde Yeniden Yayınla'ya tıklar. */
  public void popupYenidenYayinlaTiklama() {
    popupButonunaTikla(YENIDEN_YAYINLA);
  }

  /** Ret penceresinde "Ret nedeni zorunludur." uyarısı görünüyorsa true döner. */
  public boolean retNedeniZorunluMesajiVarMi() {
    return gorunurMu(
            popup.getByText("Ret nedeni zorunludur.", new Locator.GetByTextOptions().setExact(true)),
            POPUP_TIMEOUT_MS);
  }
  /** Revize Talep Et onay penceresinde Revize Talep Et'e tıklar. */
  public void popupRevizeTalepEtTiklama() {
    popupButonunaTikla(REVIZE_TALEP_ET);
  }

  /**
   * Onay penceresi açık kaldıysa true döner. İşlem tamamlansaydı pencere kapanacağı için istek ve
   * kapanma animasyonu kadar kısa süre beklenir.
   */
  public boolean popupAcikKaldiMi() {
    page.waitForTimeout(2_000);
    return popup.isVisible();
  }

  /** Yayınla penceresinde verilen formatın (ör. "TSV") işaretini kaldırır. */
  public void yayinFormatiKaldirma(String format) {
    popup
            .locator("label")
            .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^" + format + "$")))
            .locator("input[type='checkbox']")
            .uncheck();
  }

  /** Popup içindeki butona tıklar; arka plandaki aynı adlı satır butonlarıyla karışmaz. */
  private void popupButonunaTikla(String butonAdi) {
    popup
            .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(butonAdi).setExact(true))
            .click();
  }

  // =====================================================================
  // Düzenleme ekranı
  // =====================================================================

  /**
   * Düzenleme ekranındaki açılır listede mevcut değerden farklı bir seçenek seçer ve seçilen metni
   * döndürür. Tercih edilen değer verilmiş ve mevcut değerden farklıysa o seçilir; değilse mevcut
   * değeri içermeyen ilk seçenek seçilir.
   */
  public String farkliSecenekSecme(String alanAdi, String tercih) {
    Locator kutu = page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName(alanAdi));
    String mevcut = kutu.innerText().trim();
    kutu.click();

    Locator secenekler = page.locator("li[role='option']:not([aria-disabled='true'])");
    Locator secenek;
    if (tercih != null && !tercih.isBlank() && !tercih.equals(mevcut)) {
      secenek = secenekler.filter(new Locator.FilterOptions().setHasText(tercih)).first();
    } else if (mevcut.isEmpty()) {
      secenek = secenekler.first();
    } else {
      secenek = secenekler.filter(new Locator.FilterOptions().setHasNotText(mevcut)).first();
    }

    String secilen = secenek.innerText().trim();
    secenek.click();
    return secilen;
  }

  /** Düzenleme ekranındaki açıklamayı doldurur. */
  public void duzenlemeAciklamasiGirme(String aciklama) {
    page.locator("textarea[name='description']").fill(aciklama);
  }

  /** Düzenleme ekranında Kaydet'e tıklar. */
  public void duzenlemeKaydetTiklama() {
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Kaydet")).click();
  }

  /** Düzenleme ekranındaki "Onaya Gönder" butonu (onay popup'ını açar). */
  public void onayaGonderTiklama() {
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Onaya Gönder"))
            .first()
            .click();
  }

  /** Detay ekranında Geri Dön'e tıklar. */
  public void geriDonTiklama() {
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Geri Dön")).click();
  }

  // =====================================================================
  // Ekran kontrolleri
  // =====================================================================

  /** Veri seti detay ekranı ("Genel Bilgi" sekmesi ve veri seti adı) açıldıysa true döner. */
  public boolean detayEkraniAcikMi(String veriSetiAdi) {
    Locator genelBilgi =
            page.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName("Genel Bilgi"));
    Locator baslik = page.getByText(veriSetiAdi, new Page.GetByTextOptions().setExact(true));
    return gorunurMu(genelBilgi) && gorunurMu(baslik);
  }
  /** Detay ekranındaki "Oluşturan" bilgisinden kullanıcı adını döndürür (ör. "test.steward"). */
  public String olusturanOkuma() {
    Locator deger =
            page.locator("span.MuiTypography-caption")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^Oluşturan$")))
                    .first()
                    .locator("xpath=following-sibling::*[1]");
    deger.waitFor();
    return deger.innerText().split("·")[0].trim();
  }

  /** Detay ekranında etiketi verilen alan (ör. "Kategori") görünüyorsa true döner. */
  public boolean detayAlaniGorunurMu(String etiket) {
    return gorunurMu(
            page.locator("span")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^" + etiket + "$")))
                    .first());
  }

  /** Veri Seti Yönetimi başlığı görünüyorsa true döner. */
  public boolean veriSetiYonetimiAcikMi() {
    return gorunurMu(
            page.getByRole(
                    AriaRole.HEADING, new Page.GetByRoleOptions().setName("Veri Seti Yönetimi")));
  }

  /** Veri seti detayında adı verilen sekmeye geçer (ör. "İşlem Geçmişi"). */
  public void detaySekmesineGecme(String sekmeAdi) {
    page.getByRole(AriaRole.TAB, new Page.GetByRoleOptions().setName(sekmeAdi)).click();
  }

  /** İşlem Geçmişi'ndeki tek bir durum değişikliği. */
  public record IslemKaydi(String oncekiDurum, String yeniDurum, String tarih, String kullanici) {}

  /** İşlem Geçmişi sekmesindeki kayıtları ekrandaki sırayla (eskiden yeniye) okur. */
  public List<IslemKaydi> islemGecmisiniOkuma() {

    Locator kullaniciSatirlari = page.getByText("İşlemi yapan:");
    kullaniciSatirlari.first().waitFor();

    List<IslemKaydi> kayitlar = new ArrayList<>();
    for (Locator kullaniciSatiri : kullaniciSatirlari.all()) {
      Locator kayit = kullaniciSatiri.locator("xpath=..");
      List<String> durumlar =
              kayit.locator(".MuiChip-label").allInnerTexts().stream().map(String::trim).toList();
      String tarih =
              kayit
                      .locator("p")
                      .filter(
                              new Locator.FilterOptions()
                                      .setHasText(Pattern.compile("^\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}$")))
                      .first()
                      .innerText()
                      .trim();
      String kullanici = kullaniciSatiri.locator("strong").innerText().trim();

      kayitlar.add(
              new IslemKaydi(
                      durumlar.isEmpty() ? "" : durumlar.get(0),
                      durumlar.size() < 2 ? "" : durumlar.get(1),
                      tarih,
                      kullanici));
    }

    ReportManager.info("İşlem geçmişi: " + kayitlar);
    return kayitlar;
  }

  /** Versiyon Geçmişi tablosundaki tek bir versiyon (durum hariç; arşivlemeyle değişebilir). */
  public record VersiyonKaydi(
          String versiyon, String olusmaNedeni, String yayinTarihi, String kayitSayisi) {}

  /** Versiyonlar sekmesindeki Versiyon Geçmişi tablosunu ekrandaki sırayla okur. */
  public List<VersiyonKaydi> versiyonGecmisiniOkuma() {

    Locator satirlar =
            page.locator("table")
                    .filter(new Locator.FilterOptions().setHasText("Oluşma Nedeni"))
                    .locator("tbody tr");
    satirlar.first().waitFor();

    List<VersiyonKaydi> versiyonlar = new ArrayList<>();
    for (Locator satir : satirlar.all()) {
      List<String> hucreler =
              satir.locator("td").allInnerTexts().stream().map(String::trim).toList();
      versiyonlar.add(
              new VersiyonKaydi(hucreler.get(0), hucreler.get(2), hucreler.get(3), hucreler.get(4)));
    }

    ReportManager.info("Versiyon geçmişi: " + versiyonlar);
    return versiyonlar;
  }

  // =====================================================================
  // Asenkron değişiklikleri bekleme (liste yenilenerek)
  // =====================================================================

  public boolean durumaGectiMi(String veriSetiAdi, String beklenenDurum) {
    return listedeBekle(
            veriSetiAdi,
            "state",
            OpenDataPublishPage::durumEtiketi,
            beklenenDurum::equals,
            "Statü: " + beklenenDurum,
            STATU_TIMEOUT_MS,
            STATU_YENILEME_ARALIGI_MS);
  }
  /** Durum hücresindeki ilk etiket; "Planlandı" gibi ek etiketler sayılmaz. */
  private static String durumEtiketi(Locator hucre) {
    return (String)
            hucre
                    .locator(".MuiChip-label")
                    .evaluateAll("els => els.length ? els[0].innerText : ''");
  }

  /**
   * Listede veri setinin yanında "Planlandı" etiketi verilen tarihle görünürse true döner
   * (etiketin açıklaması: "dd.MM.yyyy HH:mm tarihinde yayınlanacak").
   */
  public boolean yayinPlanlandiMi(String veriSetiAdi, String tarihSaat) {
    String beklenen = tarihSaat + " tarihinde yayınlanacak";
    return listedeBekle(
            veriSetiAdi,
            "state",
            hucre ->
                    (String)
                            hucre
                                    .locator("[aria-label$='tarihinde yayınlanacak']")
                                    .evaluateAll(
                                            "els => els.map(e => e.getAttribute('aria-label') + ' | ' + e.innerText)"
                                                    + ".join(', ')"),
            deger -> deger.contains(beklenen) && deger.contains(PLANLANDI),
            PLANLANDI + ": " + tarihSaat,
            STATU_TIMEOUT_MS,
            STATU_YENILEME_ARALIGI_MS);
  }

  /** Açık olan pencerenin kapanmasını bekler. */
  public void popupKapanmaBekleme() {
    popup.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
  }

  /** Veri setinin portal aktarım durumu beklenen değere ulaşırsa true döner (ör. "Aktarıldı"). */
  public boolean portalDurumunaGectiMi(String veriSetiAdi, String beklenenDurum) {
    return listedeBekle(
            veriSetiAdi,
            "ckanSyncStatus",
            Locator::innerText,
            beklenenDurum::equals,
            "Portal aktarımı: " + beklenenDurum,
            PORTAL_AKTARIM_TIMEOUT_MS,
            PORTAL_YENILEME_ARALIGI_MS);
  }

  /** Veri setinin versiyonu beklenen numaraya ulaşırsa true döner. */
  public boolean versiyonaGectiMi(String veriSetiAdi, int beklenenVersiyon) {
    return listedeBekle(
            veriSetiAdi,
            "currentVersionNo",
            hucre -> hucre.getAttribute("title"),
            versiyon ->
                    versiyon != null
                            && String.valueOf(beklenenVersiyon).equals(versiyon.replace("v", "").trim()),
            "Versiyon: v" + beklenenVersiyon,
            VERSIYON_TIMEOUT_MS,
            VERSIYON_YENILEME_ARALIGI_MS);
  }

  /** Veri setini arar ve listedeki güncel versiyon numarasını döndürür. */
  public String guncelVersiyonAlma(String veriSetiAdi) {

    veriSetiArama(veriSetiAdi);

    Locator versiyonHucresi =
            veriSetiSatiri(veriSetiAdi).locator("[role='gridcell'][data-field='currentVersionNo']");
    String versiyon = versiyonHucresi.getAttribute("title");

    ReportManager.info("Veri seti versiyonu okundu: " + versiyon);
    return versiyon;
  }

  /**
   * Veri setinin satırında Sil butonu süre içinde görünürse true döner; liste yenilenerek beklenir.
   * Arşivleme gibi işlemlerden sonra statü değişip Sil butonu gelene kadar beklemek için
   * kullanılır.
   */
  public boolean silinebilirMi(String veriSetiAdi, int timeoutMs) {
    return listedeBekle(
            veriSetiAdi,
            "actions",
            hucre -> silButonuVarMi(hucre) ? "Sil var" : "Sil yok",
            "Sil var"::equals,
            "Sil butonu",
            timeoutMs,
            STATU_YENILEME_ARALIGI_MS);
  }
  /** Veri setinin satırında adı verilen işlem butonu süre içinde görünürse true döner. */
  public boolean islemButonuVarMi(String veriSetiAdi, String butonAdi, int timeoutMs) {
    return listedeBekle(
            veriSetiAdi,
            "actions",
            hucre ->
                    hucre.getByRole(
                                    AriaRole.BUTTON,
                                    new Locator.GetByRoleOptions().setName(butonAdi).setExact(true))
                            .count()
                            > 0
                            ? "var"
                            : "yok",
            "var"::equals,
            butonAdi + " butonu",
            timeoutMs,
            STATU_YENILEME_ARALIGI_MS);
  }

  /** Veri setinin satırındaki İptal Et butonuna tıklar. */
  public void iptalEtTiklama(String veriSetiAdi) {
    satirButonunaTiklaVePencereyiBekle(veriSetiAdi, "İptal Et");
  }


  /** Açık penceredeki "İptal Et" butonuna tıklar. */
  public void popupIptalEtTiklama() {
    popupButonunaTikla("İptal Et");
  }

  /** İşlemler hücresinde Sil butonu varsa true döner. */
  private static boolean silButonuVarMi(Locator islemlerHucresi) {
    Locator silButonu =
            islemlerHucresi.getByRole(
                    AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Sil").setExact(true));
    return silButonu.count() > 0;
  }

  /** Silinen veri seti listeden kalkarsa ("Kayıt bulunamadı") true; süre dolarsa false döner. */
  public boolean listedenKalktiMi(String veriSetiAdi) {

    ReportManager.info("Veri setinin listeden kalkması bekleniyor: " + veriSetiAdi);

    long bitis = System.currentTimeMillis() + SILINME_TIMEOUT_MS;

    while (System.currentTimeMillis() < bitis) {
      listeyiYenileVeAra(veriSetiAdi);

      if (gorunurMu(kayitBulunamadiMesaji, 3_000)) {
        ReportManager.info("Veri seti listeden kalktı: " + veriSetiAdi);
        return true;
      }

      page.waitForTimeout(SILINME_YENILEME_ARALIGI_MS);
    }

    ReportManager.warn(
            "Veri seti " + SILINME_TIMEOUT_MS / 1000 + " sn içinde listeden kalkmadı: " + veriSetiAdi);
    return false;
  }

  /**
   * Listeyi belirli aralıklarla yenileyip veri setinin bir sütununu okur; değer koşulu sağlayınca
   * true döner. Süre dolarsa son görülen değeri loga yazar ve false döner.
   *
   * <p>Aralık bilinçlidir: bekleme olmadan yenilemek sunucuyu gereksiz yere yorar ve paralel koşuda
   * diğer testleri yavaşlatır.
   */
  private boolean listedeBekle(
          String veriSetiAdi,
          String sutun,
          Function<Locator, String> degerOku,
          Predicate<String> kosul,
          String beklenenAciklama,
          int timeoutMs,
          int yenilemeAraligiMs) {

    ReportManager.info("Bekleniyor | " + veriSetiAdi + " | " + beklenenAciklama);

    long bitis = System.currentTimeMillis() + timeoutMs;
    String sonDeger = "veri seti listede bulunamadı";

    while (System.currentTimeMillis() < bitis) {

      listeyiYenileVeAra(veriSetiAdi);

      Locator hucre =
              veriSetiSatiri(veriSetiAdi).locator("[role='gridcell'][data-field='" + sutun + "']");

      if (hucre.count() > 0) {
        String deger = degerOku.apply(hucre.first());
        sonDeger = deger == null ? "boş" : deger.trim();

        if (kosul.test(sonDeger)) {
          ReportManager.info("Doğrulandı | " + veriSetiAdi + " | " + beklenenAciklama);
          return true;
        }
      }

      page.waitForTimeout(yenilemeAraligiMs);
    }

    ReportManager.warn(
            "Beklenen değere "
                    + timeoutMs / 1000
                    + " sn içinde ulaşılamadı | "
                    + veriSetiAdi
                    + " | Beklenen: "
                    + beklenenAciklama
                    + " | Son görülen: "
                    + sonDeger);
    return false;
  }

  /** Sayfayı yenileyip sekmeye döner ve veri setini tekrar arar. */
  private void listeyiYenileVeAra(String veriSetiAdi) {
    page.reload();
    veriSetiYonetimiSekmesineGecme();
    veriSetiArama(veriSetiAdi);
  }

  /**
   * Yayınla penceresinde "Belirtilen tarihte yayınla" seçeneğini işaretler ve "Yayın Tarihi ve
   * Saati" alanına tarihi yazar (biçim: GG.AA.YYYY SS:dd). Alan bölümlü olduğu için rakamlar
   * sırayla yazılır; ayraçları alan kendisi koyar.
   */
  public void yayinTarihiSecme(String tarihSaat) {
    popup
            .locator("label")
            .filter(new Locator.FilterOptions().setHasText("Belirtilen tarihte yayınla"))
            .click();
    Locator alan = yayinTarihiAlani();
    alan.waitFor();
    alan.click();
    page.keyboard().press("Home");
    alan.pressSequentially(tarihSaat.replaceAll("\\D", ""));
  }

  /** Yayınla penceresindeki "Yayın Tarihi ve Saati" alanının değeri. */
  public String yayinTarihiOkuma() {
    return yayinTarihiAlani().inputValue().trim();
  }

  /** Yayınla penceresinde "Belirtilen tarihte yayınla" seçiliyse true döner. */
  public boolean zamanliYayinSeciliMi() {
    return popup.locator("input[name='publishTiming'][value='scheduled']").isChecked();
  }

  private Locator yayinTarihiAlani() {
    return popup.getByLabel("Yayın Tarihi ve Saati");
  }
  /** Yayınla penceresindeki "Portaldaki KVKK Notu" alanı (KVKK onaycısı yazar, salt okunur). */
  private Locator kvkkNotuAlani() {
    return popup.getByLabel(KVKK_NOTU_ETIKETI, new Locator.GetByLabelOptions().setExact(true));
  }

  /** Yayınla penceresinde KVKK notu değiştirilebiliyorsa true döner. */
  public boolean kvkkNotuDuzenlenebilirMi() {
    return kvkkNotuAlani().isEditable();
  }

  /**
   * "Veri Setini Yayınla" penceresindeki ayarları okur: işaretli formatlar, Data API, yayın
   * zamanlaması ve portaldaki KVKK notu.
   *
   * <p>Yayınla butonuna basılmadan önce çağrılmalıdır; okunan değerler kamuya açık portalda
   * beklenen formatlar ve KVKK notu olarak kullanılır.
   *
   * @param yayinAciklamasi pencereye girilen açıklama (portaldaki değişiklik geçmişinde görünür)
   */
  public YayinAyarlari yayinAyarlariniOkuma(String yayinAciklamasi) {

    Locator onayKutulari =
            popup
                    .locator("label")
                    .filter(new Locator.FilterOptions().setHas(page.locator("input[type='checkbox']")));
    onayKutulari.first().waitFor();

    List<String> formatlar = new ArrayList<>();
    boolean dataApiAcik = false;

    for (int i = 0; i < onayKutulari.count(); i++) {
      Locator etiket = onayKutulari.nth(i);
      String ad = etiket.innerText().trim();
      boolean isaretli = etiket.locator("input[type='checkbox']").isChecked();

      if (ad.startsWith(DATA_API_ETIKETI)) {
        dataApiAcik = isaretli;
      } else if (isaretli) {
        formatlar.add(ad);
      }
    }

    String zamanlama =
            popup.locator("input[name='publishTiming'][value='scheduled']").isChecked()
                    ? "scheduled"
                    : "now";

    String kvkkNotu = kvkkNotuAlani().inputValue().trim();

    return new YayinAyarlari(formatlar, dataApiAcik, zamanlama, kvkkNotu, yayinAciklamasi);
  }

  /**
   * Düzenlemeden sonra kaydedilen değerler detay ekranında görünüyorsa true döner. Kaydet'ten sonra
   * form kapanıp detay ekranına dönülür; geçiş bitmeden okunursa form alanları kaybolur, bu yüzden
   * önce formun kapanması beklenir.
   */
  public boolean kaydedilenDegerlerGorunuyorMu(
          String sorumluBirim, String kategori, String aciklama) {
    page.locator("textarea[name='description']")
            .waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
    return gorunurMu(metin(aciklama))
            && gorunurMu(metin(sorumluBirim))
            && gorunurMu(metin(kategori));
  }

  /** Ekranda birebir bu metni taşıyan ilk öge. */
  private Locator metin(String deger) {
    return page.getByText(deger, new Page.GetByTextOptions().setExact(true)).first();
  }
  // =====================================================================
  // Revize talebi
  // =====================================================================

  /** Revize Talebi ekranında gerekçeyi yazar. */
  public void revizeGerekcesiGirme(String gerekce) {
    revizeGerekcesiInput.fill(gerekce);
  }

  /** Revize Talep Et penceresinde "Revize Talep Et" butonuna tıklar. */
  public void revizeTalepEtTiklama() {
    popup.getByRole(
                    AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(REVIZE_TALEP_ET).setExact(true))
            .first()
            .click();
  }

  /** Revize Talep Et penceresi ve gerekçe alanı hâlâ açıksa true döner (talep gönderilmemiştir). */
  public boolean revizeEkraniAcikKaldiMi() {
    page.waitForTimeout(2_000);
    return revizeGerekcesiInput.isVisible();
  }
  /**
   * Gerekçe girilip gönderildikten sonra ayrıca bir onay penceresi (gerekçe alanı olmayan) açıldıysa
   * true döner. Kısa süre beklenir.
   */
  public boolean revizeOnayPenceresiVarMi() {
    Locator onay =
            popup.filter(new Locator.FilterOptions().setHasNot(page.locator("textarea")));
    return gorunurMu(onay.first(), 3_000);
  }

  /** Revize talebi gönderildikten sonra Revize Talebi ekranının kapanmasını bekler. */
  public void revizeEkraniKapanmaBekleme() {
    revizeGerekcesiInput.waitFor(
            new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
  }

  /** Detay ekranındaki "revize istendi" uyarısının metni (gerekçe ve işlemi yapan dahil). */
  public String revizeUyarisiOkuma() {
    Locator uyari =
            page.getByRole(AriaRole.ALERT)
                    .filter(new Locator.FilterOptions().setHasText(REVIZE_ISTENDI))
                    .first();
    uyari.waitFor();
    return uyari.innerText().trim();
  }
}