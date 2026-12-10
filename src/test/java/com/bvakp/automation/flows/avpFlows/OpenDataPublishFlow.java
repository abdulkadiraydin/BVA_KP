package com.bvakp.automation.flows.avpFlows;

import com.bvakp.automation.core.auth.AvpOturum;
import com.bvakp.automation.core.auth.PortalRol;
import com.bvakp.automation.core.config.TestDataConfig;
import com.bvakp.automation.model.YayinAyarlari;
import com.bvakp.automation.pages.openData.OpenDataPage;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.reporting.ReportManager;
import org.testng.Assert;

/**
 * Var olan bir veri seti üzerinde Veri Seti Yönetimi'ndeki tek bir iş adımını yapar: KVKK onay/red,
 * yayınlama/yayın reddi, düzenleme, arşivleme, silme, görüntüleme, arama, güncelleme.
 *
 * <p>Her metot işlemi yapar ve işlemin bildirimini bekler; sonrasında oluşan statü değişikliğini
 * doğrulamak testin işidir.
 *
 * <p>Her işlem kendi rolünün kullanıcısıyla yapılır (bkz. {@link PortalRol}). Bütün roller aynı
 * kullanıcıysa kullanıcı değişmez.
 */
public class OpenDataPublishFlow {

  private static final String YAYIN_ACIKLAMASI =
          "Otomasyon testi kapsamında yayınlama işlemi gerçekleştirilmiştir.";

  private final OpenDataPublishPage publishPage;

  public OpenDataPublishFlow(OpenDataPublishPage publishPage) {
    this.publishPage = publishPage;
  }

  /**
   * Gerekirse kullanıcıyı rolün kullanıcısına değiştirir ve Veri Seti Yönetimi sekmesini açar.
   * Kullanıcı değişirse sayfa Gösterge Panosu'na döndüğü için önce Açık Veri Portalı'na gidilir.
   */
  private void rolIleVeriSetiYonetiminiAcma(PortalRol rol) {
    if (AvpOturum.rolIleGirisYapma(publishPage.getPage(), rol)) {
      new OpenDataPage(publishPage.getPage()).acikVeriPortalinaGitme();
    }
    publishPage.veriSetiYonetimiSekmesineGecme();
  }

  // =====================================================================
  // KVKK ve yayın onay süreçleri
  // =====================================================================

  /** Veri setine açıklamalı KVKK onayı verir ve bildirimi bekler. */
  public void kvkkOnayiVerme(String veriSetiAdi) {
    kvkkOnayi(veriSetiAdi, "Otomasyon testi kapsamında KVKK onayı verilmiştir.");
  }

  /** Açıklama alanını boş bırakarak KVKK onayı verir ve bildirimi bekler. */
  public void aciklamasizKvkkOnayiVerme(String veriSetiAdi) {
    kvkkOnayi(veriSetiAdi, null);
  }

  /** KVKK onay penceresini açar; açıklama null ise alanın boş geldiğini doğrulayıp boş bırakır. */
  private void kvkkOnayi(String veriSetiAdi, String aciklama) {

    ReportManager.step(
            "KVKK onayı veriliyor" + (aciklama == null ? " (açıklamasız): " : ": ") + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.KVKK);
    publishPage.kvkkOnaylaTiklama(veriSetiAdi);
    if (aciklama == null) {
      Assert.assertEquals(
              publishPage.popupAciklamaAlma(), "", "Ön koşul: KVKK onay açıklaması boş gelmedi.");
    } else {
      publishPage.popupAciklamaGirme(aciklama);
    }
    publishPage.popupOnaylaTiklama();
    publishPage.bildirimBekleme("Veri seti yayın onay kuyruğuna gönderildi");
  }

  /** Veri setinin KVKK onayını reddeder ve bildirimi bekler. */
  public void kvkkReddetme(String veriSetiAdi) {

    ReportManager.step("KVKK reddediliyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.KVKK);
    publishPage.kvkkReddetTiklama(veriSetiAdi);
    publishPage.popupAciklamaGirme("Otomasyon testi kapsamında KVKK reddi verilmiştir.");
    publishPage.popupReddetTiklama();
    publishPage.bildirimBekleme("Veri seti düzenlenmek üzere geri gönderildi");
  }

  /** Veri setinin yayınını reddeder ve bildirimi bekler. */
  public void yayiniReddetme(String veriSetiAdi) {

    ReportManager.step("Yayın reddediliyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.yayiniReddetTiklama(veriSetiAdi);
    publishPage.popupAciklamaGirme("Otomasyon testi kapsamında yayın reddedilmiştir.");
    publishPage.popupReddetTiklama();
    publishPage.bildirimBekleme("Veri seti düzenlenmek üzere geri gönderildi");
  }

  /** KVKK rolüyle veri setinin KVKK Reddet penceresini açar; işlemi tamamlamaz. */
  public void kvkkRedPenceresiniAcma(String veriSetiAdi) {

    ReportManager.step("KVKK Reddet penceresi açılıyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.KVKK);
    publishPage.kvkkReddetTiklama(veriSetiAdi);
  }

  /** Yayın rolüyle veri setinin Yayınla penceresini açar; işlemi tamamlamaz. */
  public void yayinlaPenceresiniAcma(String veriSetiAdi) {

    ReportManager.step("Yayınla penceresi açılıyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.yayinlaTiklama(veriSetiAdi);
  }

  /** Yayın rolüyle veri setinin Yayını Reddet penceresini açar; işlemi tamamlamaz. */
  public void yayinRedPenceresiniAcma(String veriSetiAdi) {

    ReportManager.step("Yayını Reddet penceresi açılıyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.yayiniReddetTiklama(veriSetiAdi);
  }

  // =====================================================================
  // Düzenleme
  // =====================================================================

  /**
   * KVKK reddi sonrası "Düzenleme Bekliyor" durumundaki veri setini düzenleyip tekrar onaya
   * gönderir.
   */
  public void kvkkRedSonrasiDuzenleme(String veriSetiAdi) {
    veriSetiniDuzenleVeOnayaGonder(
            veriSetiAdi, "Güncellenmiş test veri seti açıklaması", PortalRol.HAZIRLAYAN);
  }

  /**
   * Yayın reddi sonrası "Düzenleme Bekliyor" durumundaki veri setini düzenleyip tekrar onaya
   * gönderir.
   */
  public void yayinRedSonrasiDuzenleme(String veriSetiAdi) {
    veriSetiniDuzenleVeOnayaGonder(
            veriSetiAdi,
            "Yayın reddi sonrası güncellenmiş test veri seti açıklaması",
            PortalRol.HAZIRLAYAN);
  }

  /**
   * Sorumlu birim, kategori ve açıklamayı verilen rolün kullanıcısıyla değiştirir, kaydeder,
   * değerleri doğrular, değişikliği onaya gönderir ve listeye geri döner.
   */
  private void veriSetiniDuzenleVeOnayaGonder(
          String veriSetiAdi, String yeniAciklama, PortalRol rol) {

    ReportManager.step("Veri seti düzenleniyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(rol);
    publishPage.duzenleTiklama(veriSetiAdi);

    String yeniSorumluBirim =
            publishPage.farkliSecenekSecme("Sorumlu Birim", TestDataConfig.duzenlemeSorumluBirim());
    String yeniKategori =
            publishPage.farkliSecenekSecme("Kategori", TestDataConfig.duzenlemeKategori());
    publishPage.duzenlemeAciklamasiGirme(yeniAciklama);

    publishPage.duzenlemeKaydetTiklama();
    publishPage.bildirimBekleme("Veri seti güncellendi");

    Assert.assertTrue(
            publishPage.kaydedilenDegerlerGorunuyorMu(yeniSorumluBirim, yeniKategori, yeniAciklama),
            "Ön koşul: düzenlenen değerler (sorumlu birim, kategori, açıklama) ekranda görünmedi.");

    ReportManager.step("Değişiklikler onaya gönderiliyor: " + veriSetiAdi);

    publishPage.onayaGonderTiklama();
    publishPage.popupOnayaGonderTiklama();
    publishPage.bildirimBekleme("Veri seti onay kuyruğuna gönderildi.");

    publishPage.geriDonTiklama();
    Assert.assertTrue(
            publishPage.veriSetiYonetimiAcikMi(), "Ön koşul: Veri Seti Yönetimi ekranına dönülemedi.");
  }
  /**
   * Revize sonrası "Düzenleme Bekliyor" durumundaki veri setini hazırlayan rolüyle düzenleyip tekrar
   * onaya gönderir.
   */
  public void revizeSonrasiDuzenleme(String veriSetiAdi) {
    veriSetiniDuzenleVeOnayaGonder(
            veriSetiAdi, "Revize sonrası güncellenmiş test veri seti açıklaması", PortalRol.HAZIRLAYAN);
  }
  // =====================================================================
  // Revize
  // =====================================================================

  /** Yayın rolüyle yayındaki veri setinin Revize Talebi ekranını açar; talebi göndermez. */
  public void revizeEkraniniAcma(String veriSetiAdi) {

    ReportManager.step("Revize Talebi ekranı açılıyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.revizeEtTiklama(veriSetiAdi);
  }

  /**
   * Açık Revize Talebi ekranında gerekçeyi yazıp revize talep eder ve Veri Seti Yönetimi'ne
   * döner.
   */
  public void revizeTalepEtme(String gerekce) {

    ReportManager.step("Revize talep ediliyor. Gerekçe: " + gerekce);

    publishPage.revizeGerekcesiGirme(gerekce);
    publishPage.revizeTalepEtTiklama();
    if (publishPage.revizeOnayPenceresiVarMi()) {
      ReportManager.info("Ayrı onay penceresi açıldı; onaylanıyor.");
      publishPage.popupRevizeTalepEtTiklama();
    }
    publishPage.revizeEkraniKapanmaBekleme();

    new OpenDataPage(publishPage.getPage()).acikVeriPortalinaGitme();
    publishPage.veriSetiYonetimiSekmesineGecme();
  }
  // =====================================================================
  // Arşivleme ve silme
  // =====================================================================

  /** Yayındaki veri setini yayın rolüyle arşivler ve bildirimi bekler. */
  public void veriSetiArsivleme(String veriSetiAdi) {
    veriSetiArsivleme(veriSetiAdi, PortalRol.YAYIN);
  }

  /** Yayındaki veri setini verilen rolün kullanıcısıyla arşivler ve bildirimi bekler. */
  public void veriSetiArsivleme(String veriSetiAdi, PortalRol rol) {

    ReportManager.step("Veri seti arşivleniyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(rol);
    publishPage.arsivleTiklama(veriSetiAdi);
    publishPage.popupArsivleTiklama();
    publishPage.bildirimBekleme("Veri seti arşivlendi");
  }

  /** Arşivlenmiş veri setini yayın rolüyle yeniden yayınlar ve pencerenin kapanmasını bekler. */
  public void yenidenYayinlama(String veriSetiAdi) {

    ReportManager.step("Veri seti yeniden yayınlanıyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.yenidenYayinlaTiklama(veriSetiAdi);
    publishPage.popupAciklamaGirme(YAYIN_ACIKLAMASI);
    publishPage.popupYenidenYayinlaTiklama();
    publishPage.popupKapanmaBekleme();
  }

  /** Veri setini verilen rolün kullanıcısıyla siler ve bildirimi bekler. */
  public void veriSetiSilme(String veriSetiAdi, PortalRol rol) {

    ReportManager.step("Veri seti siliniyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(rol);
    publishPage.silTiklama(veriSetiAdi);
    publishPage.popupSilTiklama();
    publishPage.bildirimBekleme("Veri seti silindi");
  }
  /** Veri setini verilen rolün kullanıcısıyla gerekçe yazarak iptal eder ve bildirimi bekler. */
  public void veriSetiIptalEtme(String veriSetiAdi, PortalRol rol, String gerekce) {

    ReportManager.step("Veri seti iptal ediliyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(rol);
    publishPage.iptalEtTiklama(veriSetiAdi);
    publishPage.popupAciklamaGirme(gerekce);
    if (!gerekce.equals(publishPage.popupAciklamaAlma())) {
      throw new IllegalStateException("İptal gerekçesi alana yazılamadı: " + veriSetiAdi);
    }
    publishPage.popupIptalEtTiklama();
    publishPage.bildirimBekleme("Veri seti iptal edildi");
  }
  /** Veri setinin detayını açıp oluşturan kullanıcının adını okur ve listeye geri döner. */
  public String olusturanOkuma(String veriSetiAdi, PortalRol rol) {
    rolIleVeriSetiYonetiminiAcma(rol);
    publishPage.goruntuleTiklama(veriSetiAdi);
    if (!publishPage.detayEkraniAcikMi(veriSetiAdi)) {
      throw new IllegalStateException("Detay ekranı açılmadı: " + veriSetiAdi);
    }
    String olusturan = publishPage.olusturanOkuma();
    publishPage.geriDonTiklama();
    return olusturan;
  }

  /** Verilen rolle girildiğinde veri setinin satırında İptal Et butonu varsa true döner. */
  public boolean iptalEdilebilirMi(String veriSetiAdi, PortalRol rol, int timeoutMs) {
    rolIleVeriSetiYonetiminiAcma(rol);
    return publishPage.islemButonuVarMi(veriSetiAdi, "İptal Et", timeoutMs);
  }

  // =====================================================================
  // Görüntüleme, arama, güncelleme
  // =====================================================================

  /** Veri setinin detay ekranını açar. */
  public void veriSetiDetayiAcma(String veriSetiAdi) {

    ReportManager.step("Veri seti detayı açılıyor: " + veriSetiAdi);

    publishPage.veriSetiYonetimiSekmesineGecme();
    publishPage.goruntuleTiklama(veriSetiAdi);
  }

  /** Veri Seti Yönetimi listesinde veri setini arar. */
  public void veriSetiAramaYapma(String veriSetiAdi) {

    ReportManager.step("Veri seti aranıyor: " + veriSetiAdi);

    publishPage.veriSetiYonetimiSekmesineGecme();
    publishPage.veriSetiArama(veriSetiAdi);
  }

  /** Veri setinin manuel güncellemesini başlatır ve bildirimi bekler. */
  public void manuelGuncellemeBaslatma(String veriSetiAdi) {

    ReportManager.step("Veri seti manuel güncelleniyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.guncelleTiklama(veriSetiAdi);
    publishPage.popupGuncelleTiklama();
    publishPage.bildirimBekleme("Güncelleme başlatıldı");
  }

  /**
   * Veri setini yayınlar; yayınla butonuna basmadan önce penceredeki ayarları (formatlar, Data API,
   * KVKK notu) okuyup döndürür.
   */
  public YayinAyarlari veriSetiYayinlama(String veriSetiAdi) {
    return veriSetiYayinlama(veriSetiAdi, null);
  }

  /**
   * Veri setini yayınlar; haricFormat verilmişse önce o formatın işaretini kaldırır. Ayarlar işaret
   * kaldırıldıktan sonra okunur, böylece dönen formatlar portalda beklenen formatlardır.
   */
  public YayinAyarlari veriSetiYayinlama(String veriSetiAdi, String haricFormat) {

    ReportManager.step("Veri seti yayınlanıyor: " + veriSetiAdi);

    rolIleVeriSetiYonetiminiAcma(PortalRol.YAYIN);
    publishPage.yayinlaTiklama(veriSetiAdi);
    publishPage.popupAciklamaGirme(YAYIN_ACIKLAMASI);

    if (haricFormat != null) {
      ReportManager.info("Yayından çıkarılan format: " + haricFormat);
      publishPage.yayinFormatiKaldirma(haricFormat);
    }

    YayinAyarlari ayarlar = publishPage.yayinAyarlariniOkuma(YAYIN_ACIKLAMASI);
    if (haricFormat != null) {
      Assert.assertFalse(
              ayarlar.formatlar().contains(haricFormat),
              "Ön koşul: " + haricFormat + " formatının işareti kaldırılamadı.");
    }

    publishPage.popupYayinlaTiklama();
    publishPage.bildirimBekleme("Veri seti yayınlandı");

    return ayarlar;
  }
}