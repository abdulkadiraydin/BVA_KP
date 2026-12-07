package com.bvakp.automation.flows.avpFlows;

import com.bvakp.automation.core.config.TestDataConfig;
import com.bvakp.automation.model.GuncellemePlani;
import com.bvakp.automation.model.VeriSetiTanimi;
import com.bvakp.automation.model.YayinAyarlari;
import com.bvakp.automation.pages.openData.OpenDataPublishPage;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import java.util.List;
import org.testng.Assert;

/**
 * Yayınlanmış veriyle çalışan sayfaların (Güncelleme Takvimi, kamuya açık portal) testleri için ön
 * koşul hazırlar.
 *
 * <p>Yayın sürecinin kendisini test eden OpenDataPublishTest bu flow'u kullanmaz; adımları kendisi
 * yapar ve doğrular.
 */
public class OpenDataSetupFlow {

  private final OpenDataCreateFlow createFlow;
  private final OpenDataPublishPage publishPage;
  private final OpenDataPublishFlow publishFlow;

  public OpenDataSetupFlow(
      OpenDataCreateFlow createFlow,
      OpenDataPublishPage publishPage,
      OpenDataPublishFlow publishFlow) {
    this.createFlow = createFlow;
    this.publishPage = publishPage;
    this.publishFlow = publishFlow;
  }

  /**
   * Yayında bir veri seti hazırlar ve yalnızca adını döndürür. Ayrıntılı değerlere ihtiyacı olmayan
   * testler içindir (ör. Güncelleme Takvimi).
   */
  public String yayindaVeriSetiOlusturma(String adOnEki) {
    return yayindaVeriSetiTanimiOlusturma(adOnEki, null, null).ad();
  }

  /** Verilen periyodik güncelleme planıyla yayında bir veri seti hazırlar ve adını döndürür. */
  public String yayindaVeriSetiOlusturma(String adOnEki, GuncellemePlani plan) {
    return yayindaVeriSetiTanimiOlusturma(adOnEki, plan, null).ad();
  }

  /** Manuel güncelleme planıyla, bütün formatlar seçili olarak yayında bir veri seti hazırlar. */
  public VeriSetiTanimi yayindaVeriSetiTanimiOlusturma(String adOnEki) {
    return yayindaVeriSetiTanimiOlusturma(adOnEki, null, null);
  }

  /** Verilen güncelleme planıyla, bütün formatlar seçili olarak yayında bir veri seti hazırlar. */
  public VeriSetiTanimi yayindaVeriSetiTanimiOlusturma(String adOnEki, GuncellemePlani plan) {
    return yayindaVeriSetiTanimiOlusturma(adOnEki, plan, null);
  }

  /**
   * Kaynak ve veri seti oluşturur, KVKK onayından geçirir, yayınlar ve portala aktarılmasını
   * bekler. Her adımda ekrandaki değerleri toplar.
   *
   * @param adOnEki veri seti adının ön eki; "otomasyon_" ile başlamalıdır
   * @param plan periyodik güncelleme planı; null ise Manuel
   * @param haricFormat yayınlarken işareti kaldırılacak format (ör. "TSV"); null ise hepsi seçili
   * @return kamuya açık portalda karşılaştırılacak beklenen değerler
   */
  public VeriSetiTanimi yayindaVeriSetiTanimiOlusturma(
      String adOnEki, GuncellemePlani plan, String haricFormat) {

    String kaynakAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_kaynak");
    String veriSetiAdi = TestDataUtil.dinamikAdOlusturma(adOnEki);

    ReportManager.step("Ön koşul: yayında veri seti hazırlanıyor | " + veriSetiAdi);

    createFlow.createSource(
        kaynakAdi, TestDataConfig.kaynakTablosu(), "Otomasyon kaynağı - " + kaynakAdi);

    VeriSetiTanimi tanim =
        createFlow.createDataSetForApproval(
            kaynakAdi,
            veriSetiAdi,
            TestDataConfig.sorumluBirim(),
            TestDataConfig.kategori(),
            TestDataConfig.kullanimLisansi(),
            "Otomasyon veri seti - " + veriSetiAdi,
            List.of(TestDataConfig.maskelenecekKolon()),
            plan);
    Assert.assertTrue(
        publishPage.durumaGectiMi(veriSetiAdi, "KVKK Onayında"),
        "Ön koşul: veri seti KVKK Onayında olmadı.");

    publishFlow.kvkkOnayiVerme(veriSetiAdi);
    Assert.assertTrue(
        publishPage.durumaGectiMi(veriSetiAdi, "Yayın Onayında"),
        "Ön koşul: veri seti Yayın Onayında olmadı.");

    YayinAyarlari yayinAyarlari = publishFlow.veriSetiYayinlama(veriSetiAdi, haricFormat);
    Assert.assertTrue(
        publishPage.durumaGectiMi(veriSetiAdi, "Yayında"), "Ön koşul: veri seti Yayında olmadı.");
    Assert.assertTrue(
        publishPage.portalDurumunaGectiMi(veriSetiAdi, "Aktarıldı"),
        "Ön koşul: veri seti portala aktarılmadı.");

    ReportManager.info(
        "Ön koşul hazır: yayında ve portala aktarıldı | "
            + veriSetiAdi
            + " | Maskelenen: "
            + tanim.maskelenenKolonlar()
            + " | Formatlar: "
            + yayinAyarlari.formatlar());

    return tanim.yayinAyarlariIle(yayinAyarlari);
  }
}
