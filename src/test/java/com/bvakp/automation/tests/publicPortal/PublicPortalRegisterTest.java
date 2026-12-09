package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.core.auth.PublicPortalRol;
import com.bvakp.automation.mail.MailpitClient;
import com.bvakp.automation.pages.publicPortal.PublicPortalLoginPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRegisterPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRegisterPage.KayitAlani;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import java.util.Map;
import java.util.UUID;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Kamuya açık portalın kayıt ekranı testleri: bağlantı, form alanları ve alan kuralları.
 *
 * <p>Hiçbir test hesap oluşturmaz. Formda kullanıcı adı olarak mevcut kullanıcının adı yazılır;
 * form bir şekilde sunucuya gitse bile "kullanıcı adı alınmış" nedeniyle hesap açılamaz. Boş ve
 * biçimi hatalı alan testlerinde robot doğrulaması yapılmaz; o da zorunlu olduğu için form
 * gönderilemez.
 */
public class PublicPortalRegisterTest extends BaseTest {

  private static final String SIFRE_IPUCU =
          "En az 12 karakter; büyük harf, küçük harf, rakam ve özel karakter içermeli.";

  private static final String SIFRE_KURAL_HATASI =
          "Şifre en az bir büyük harf, bir küçük harf, bir rakam ve bir özel karakter içermelidir.";
  private static final String FORM_HATA_MESAJI =
          "Hesabınızı oluşturmak için işaretli alanları düzeltin.";
  private static final String KULLANICI_ADI_ALINMIS = "Bu kullanıcı adı kullanılamıyor.";

  /** Onay kutusu için "işaretli" anlamında kullanılan değer; boş metin "işaretsiz" demektir. */
  private static final String ISARETLI = "işaretli";

  private static final Map<KayitAlani, String> ETIKETLER =
          Map.of(
                  KayitAlani.AD_SOYAD, "Ad Soyad (isteğe bağlı)",
                  KayitAlani.EPOSTA, "E-posta",
                  KayitAlani.KULLANICI_ADI, "Kullanıcı adı",
                  KayitAlani.SIFRE, "Şifre",
                  KayitAlani.SIFRE_TEKRAR, "Şifre (tekrar)",
                  KayitAlani.KVKK_ONAYI, "KVKK Aydınlatma Metni'ni okudum.",
                  KayitAlani.KOSUL_ONAYI, "Kullanım Koşulları'nı okudum ve kabul ediyorum.");

  /** Kurallara uyan şifre; her koşuda üretilir, hiçbir hesapta kullanılmaz. */
  private final String gecerliSifre = "Ot" + UUID.randomUUID().toString().substring(0, 8) + "9!x";

  /** Giriş ekranındaki "Kayıt olun" bağlantısının kayıt ekranını açtığını doğrular. */
  @Test
  public void kayitBaglantisiAcilir() {

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    PublicPortalRegisterPage registerPage = new PublicPortalRegisterPage(page());

    ReportManager.step("Giriş ekranı açılıyor.");
    loginPage.anaSayfaAcma();
    loginPage.girisEkraniniAcma();
    Assert.assertTrue(loginPage.girisEkraniAcikMi(), "Ön koşul: giriş ekranı açılmadı.");

    ReportManager.step("Kayıt olun bağlantısına tıklanıyor.");
    loginPage.kayitBaglantisiTiklama();

    Assert.assertTrue(registerPage.kayitEkraniAcikMi(), "Kayıt ekranı açılmadı.");

    ReportManager.pass("Giriş ekranından kayıt ekranına geçildi.");
  }

  /** Kayıt formundaki alanların, zorunluluklarının ve şifre kuralı açıklamasının doğru olduğunu. */
  @Test
  public void kayitAlanlariGoruntulenir() {

    PublicPortalRegisterPage registerPage = kayitEkraniniAcma();

    ReportManager.step("Form alanları ve zorunlulukları kontrol ediliyor.");
    for (KayitAlani alan : KayitAlani.values()) {
      Assert.assertEquals(
              registerPage.alanEtiketiOkuma(alan), ETIKETLER.get(alan), "Alan etiketi farklı: " + alan);
      Assert.assertEquals(
              registerPage.alanZorunluMu(alan),
              alan != KayitAlani.AD_SOYAD,
              "Alanın zorunluluğu farklı: " + alan);
    }

    Assert.assertEquals(registerPage.sifreIpucuOkuma(), SIFRE_IPUCU, "Şifre kuralı metni farklı.");
    Assert.assertTrue(registerPage.robotDogrulamasiVarMi(), "Robot doğrulaması görünmüyor.");
    Assert.assertTrue(registerPage.hesapOlusturGorunurMu(), "Hesap Oluştur düğmesi görünmüyor.");

    ReportManager.pass("Kayıt formunun alanları ve kuralları doğru.");
  }

  @DataProvider(name = "zorunluAlanlar")
  public Object[][] zorunluAlanlar() {
    return new Object[][] {
            {KayitAlani.EPOSTA},
            {KayitAlani.KULLANICI_ADI},
            {KayitAlani.SIFRE},
            {KayitAlani.SIFRE_TEKRAR},
            {KayitAlani.KVKK_ONAYI},
            {KayitAlani.KOSUL_ONAYI}
    };
  }

  /** Zorunlu alan boş bırakılınca formun gönderilmediğini ve imlecin o alana gittiğini doğrular. */
  @Test(dataProvider = "zorunluAlanlar")
  public void zorunluAlanBosGecilemez(KayitAlani bosAlan) {

    PublicPortalRegisterPage registerPage = formuDoldurma(Map.of(bosAlan, ""));

    ReportManager.step(bosAlan + " boş bırakılıp Hesap Oluştur'a tıklanıyor.");
    String uyari = tarayiciEngeliDogrulama(registerPage, bosAlan);

    ReportManager.pass(bosAlan + " boşken form gönderilmedi. Uyarı: " + uyari);
  }

  @DataProvider(name = "hataliBicimler")
  public Object[][] hataliBicimler() {
    return new Object[][] {
            {"@ işareti olmayan e-posta", KayitAlani.EPOSTA, "otomasyon_kayit"},
            {"büyük harfli kullanıcı adı", KayitAlani.KULLANICI_ADI, "Otomasyon_kayit"},
            {"boşluklu kullanıcı adı", KayitAlani.KULLANICI_ADI, "otomasyon kayit"},
            {"tek karakterli kullanıcı adı", KayitAlani.KULLANICI_ADI, "o"}
    };
  }

  /** Biçimi hatalı e-posta ve kullanıcı adıyla formun gönderilmediğini doğrular. */
  @Test(dataProvider = "hataliBicimler")
  public void hataliFormatKabulEdilmez(String aciklama, KayitAlani alan, String deger) {

    PublicPortalRegisterPage registerPage = formuDoldurma(Map.of(alan, deger));

    ReportManager.step("Hatalı değerle Hesap Oluştur'a tıklanıyor: " + aciklama);
    String uyari = tarayiciEngeliDogrulama(registerPage, alan);

    ReportManager.pass(aciklama + " kabul edilmedi. Uyarı: " + uyari);
  }

  @DataProvider(name = "zayifSifreler")
  public Object[][] zayifSifreler() {
    return new Object[][] {
            {"11 karakter", "Abcdef1!xyz"},
            {"büyük harf yok", "abcdefgh1!xyz"},
            {"küçük harf yok", "ABCDEFGH1!XYZ"},
            {"rakam yok", "Abcdefgh!xyzw"},
            {"özel karakter yok", "Abcdefgh1xyzw"}
    };
  }

  /**
   * Kurallara uymayan şifreyle hesap oluşturulamadığını doğrular. Uzunluğu tarayıcı denetler (uyarı
   * balonu); harf, rakam ve özel karakter kurallarını sunucu denetler (üstte genel uyarı, şifre
   * alanının altında kural metni).
   */
  @Test(dataProvider = "zayifSifreler")
  public void zayifSifreKabulEdilmez(String aciklama, String sifre) {

    PublicPortalRegisterPage registerPage =
            formuDoldurma(Map.of(KayitAlani.SIFRE, sifre, KayitAlani.SIFRE_TEKRAR, sifre));
    String hata;

    if (!registerPage.alanGecerliMi(KayitAlani.SIFRE)) {
      ReportManager.step("Tarayıcı şifreyi kabul etmiyor, Hesap Oluştur'a tıklanıyor: " + aciklama);
      hata = tarayiciEngeliDogrulama(registerPage, KayitAlani.SIFRE);
    } else {
      ReportManager.step("Robot doğrulaması yapılıp form gönderiliyor: " + aciklama);
      registerPage.robotDogrulamasiniYapma();
      registerPage.hesapOlusturTiklama();
      hata = registerPage.sunucuSifreHatasiOkuma();

      Assert.assertEquals(hata, SIFRE_KURAL_HATASI, "Şifre kuralı hatası farklı: " + aciklama);
      Assert.assertEquals(
              registerPage.ustHataMesajiOkuma(), FORM_HATA_MESAJI, "Formun üstündeki uyarı farklı.");
      Assert.assertTrue(registerPage.kayitEkraniAcikMi(), "Kayıt ekranından çıkıldı.");
    }

    ReportManager.pass("Zayıf şifre kabul edilmedi (" + aciklama + "). Hata: " + hata);
  }

  /**
   * Alınmış kullanıcı adıyla kayıt olunamadığını doğrular. Şifre de bilerek kurala uymuyor:
   * kullanıcı adı denetimi çalışmasa bile hesap oluşmaz.
   */
  @Test
  public void mevcutKullaniciAdiReddedilir() {

    String zayifSifre = "abcdefgh1!xyz";
    PublicPortalRegisterPage registerPage =
            formuDoldurma(Map.of(KayitAlani.SIFRE, zayifSifre, KayitAlani.SIFRE_TEKRAR, zayifSifre));

    ReportManager.step(
            "Alınmış kullanıcı adıyla form gönderiliyor: " + PublicPortalRol.TALEP.kullaniciAdi());
    registerPage.robotDogrulamasiniYapma();
    registerPage.hesapOlusturTiklama();
    String hata = registerPage.sunucuAlanHatasiOkuma(KayitAlani.KULLANICI_ADI);

    Assert.assertEquals(
            hata, KULLANICI_ADI_ALINMIS, "Alınmış kullanıcı adı için hata farklı ya da yok.");
    Assert.assertEquals(
            registerPage.ustHataMesajiOkuma(), FORM_HATA_MESAJI, "Formun üstündeki uyarı farklı.");
    Assert.assertTrue(registerPage.kayitEkraniAcikMi(), "Kayıt ekranından çıkıldı.");

    ReportManager.pass("Alınmış kullanıcı adı kabul edilmedi. Hata: " + hata);
  }

  /**
   * Başka bir hesabın e-postasıyla kayıt olunamadığını doğrular. E-posta dışındaki bütün alanlar
   * geçerlidir (yeni "otomasyon_kayit_" kullanıcı adı, kurallara uyan şifre); böylece yalnız
   * e-posta denetimi sınanır. Denetim çalışmazsa oluşan hesap etkinleştirilmemiş kalır.
   */
  @Test
  public void mevcutEpostaReddedilir() {

    ReportManager.step("Mevcut kullanıcının e-postası hesap menüsünden okunuyor.");
    String eposta = new PublicPortalLoginPage(page()).rolunEpostasiniOkuma(PublicPortalRol.TALEP);
    Assert.assertTrue(eposta.contains("@"), "Ön koşul: e-posta okunamadı.");

    String kullaniciAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_kayit");
    PublicPortalRegisterPage registerPage =
            formuDoldurma(
                    Map.of(
                            KayitAlani.EPOSTA, eposta,
                            KayitAlani.KULLANICI_ADI, kullaniciAdi));

    ReportManager.step("Alınmış e-postayla form gönderiliyor: " + eposta);
    registerPage.robotDogrulamasiniYapma();
    registerPage.hesapOlusturTiklama();
    String hata = registerPage.sunucuAlanHatasiOkuma(KayitAlani.EPOSTA);

    Assert.assertFalse(hata.isEmpty(), "Alınmış e-posta için hata gösterilmedi.");
    Assert.assertEquals(
            registerPage.ustHataMesajiOkuma(), FORM_HATA_MESAJI, "Formun üstündeki uyarı farklı.");
    Assert.assertTrue(registerPage.kayitEkraniAcikMi(), "Kayıt ekranından çıkıldı.");

    ReportManager.pass("Alınmış e-posta kabul edilmedi. Hata: " + hata);
  }

  /**
   * Geçerli bilgilerle kayıt olunup hesabın e-postayla etkinleştirildiğini doğrular: kayıttan sonra
   * "E-postanızı Kontrol Edin" ekranı açılır, kullanıcı otomatik giriş yapmaz ve hesap doğrulanana
   * kadar giriş yapılamaz. Mailpit'e gelen e-postadaki bağlantı açılınca giriş ekranına
   * yönlendirilir ve yeni hesapla giriş yapılır. Hesap "otomasyon_kayit_" ile başlar; şifre her
   * koşuda üretilir ve loga yazılmaz.
   */
  @Test
  public void gecerliBilgilerleKayitOlunur() {

    String kullaniciAdi = TestDataUtil.dinamikAdOlusturma("otomasyon_kayit");
    String eposta = kullaniciAdi + "@ornek.gov.tr";
    // Tam 12 karakter: büyük ve küçük harf, rakam, özel karakter.
    String sifre = "Ot" + UUID.randomUUID().toString().substring(0, 7) + "9!x";

    PublicPortalRegisterPage registerPage =
            formuDoldurma(
                    Map.of(
                            KayitAlani.KULLANICI_ADI, kullaniciAdi,
                            KayitAlani.EPOSTA, eposta,
                            KayitAlani.SIFRE, sifre,
                            KayitAlani.SIFRE_TEKRAR, sifre));

    ReportManager.step("Geçerli bilgilerle kayıt gönderiliyor: " + kullaniciAdi);
    registerPage.robotDogrulamasiniYapma();
    registerPage.hesapOlusturTiklama();

    PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
    Assert.assertTrue(
            registerPage.dogrulamaEkraniAcikMi(),
            "Doğrulama ekranı açılmadı, form geri döndü: " + registerPage.ustHataMesajiOkuma());
    String dogrulamaMetni = registerPage.dogrulamaMetniOkuma();
    ReportManager.info("Doğrulama ekranı: " + dogrulamaMetni);
    Assert.assertTrue(
            dogrulamaMetni.contains(eposta), "Doğrulama ekranında e-posta adresi yok: " + eposta);
    Assert.assertFalse(
            loginPage.girisYapildiMi(kullaniciAdi),
            "Kayıttan sonra e-posta onayı olmadan giriş yapıldı.");

    ReportManager.step("Etkinleştirilmemiş hesapla giriş deneniyor.");
    loginPage.anaSayfaAcma();
    loginPage.girisEkraniniAcma();
    loginPage.girisYapma(kullaniciAdi, sifre);
    ReportManager.info("Giriş sonucu: " + loginPage.girisHataMesajiAlma());
    Assert.assertFalse(
            loginPage.girisYapildiMi(kullaniciAdi), "Etkinleştirilmemiş hesapla giriş yapılabildi.");

    String baglanti = new MailpitClient(page().request()).dogrulamaBaglantisiBekleme(eposta);
    ReportManager.step("E-postadaki doğrulama bağlantısı açılıyor.");
    page().navigate(baglanti);
    Assert.assertTrue(
            loginPage.girisEkraniAcikMi() && loginPage.adresAlma().contains("/user/login"),
            "Doğrulamadan sonra giriş ekranına yönlendirilmedi: " + loginPage.adresAlma());

    ReportManager.step("Etkinleştirilen hesapla giriş yapılıyor: " + kullaniciAdi);
    loginPage.girisYapma(kullaniciAdi, sifre);
    Assert.assertTrue(
            loginPage.girisYapildiMi(kullaniciAdi),
            "Etkinleştirilen hesapla giriş yapılamadı: " + loginPage.girisHataMesajiAlma());

    ReportManager.pass("Kayıt alındı, hesap e-postayla etkinleştirildi ve giriş yapıldı.");
  }

  // =====================================================================
  // Yardımcılar
  // =====================================================================

  /** Kayıt ekranını doğrudan açar. */
  private PublicPortalRegisterPage kayitEkraniniAcma() {

    PublicPortalRegisterPage registerPage = new PublicPortalRegisterPage(page());

    ReportManager.step("Kayıt ekranı açılıyor.");
    registerPage.kayitEkraniniAcma();
    Assert.assertTrue(registerPage.kayitEkraniAcikMi(), "Ön koşul: kayıt ekranı açılmadı.");

    return registerPage;
  }

  /** Kayıt ekranını açar; verilenler dışındaki tüm alanları geçerli değerlerle doldurur. */
  private PublicPortalRegisterPage formuDoldurma(Map<KayitAlani, String> farkliDegerler) {

    PublicPortalRegisterPage registerPage = kayitEkraniniAcma();

    for (KayitAlani alan : KayitAlani.values()) {
      String deger = farkliDegerler.getOrDefault(alan, gecerliDeger(alan));
      if (alan.onayKutusuMu()) {
        registerPage.onayVerme(alan, !deger.isEmpty());
      } else {
        registerPage.alanDoldurma(alan, deger);
      }
    }
    return registerPage;
  }

  /** Alanın kurallara uyan değeri. */
  private String gecerliDeger(KayitAlani alan) {
    return switch (alan) {
      case AD_SOYAD -> "Otomasyon Kayıt";
      case EPOSTA -> "otomasyon_kayit@ornek.gov.tr";
      // Mevcut kullanıcının adı: form sunucuya gitse bile hesap oluşamaz.
      case KULLANICI_ADI -> PublicPortalRol.TALEP.kullaniciAdi();
      case SIFRE, SIFRE_TEKRAR -> gecerliSifre;
      case KVKK_ONAYI, KOSUL_ONAYI -> ISARETLI;
    };
  }

  /**
   * Hesap Oluştur'a tıklar; formun gönderilmediğini, imlecin hatalı alana gittiğini ve tarayıcı
   * uyarısı çıktığını doğrular. Uyarı metnini döner.
   */
  private String tarayiciEngeliDogrulama(PublicPortalRegisterPage registerPage, KayitAlani alan) {

    registerPage.hesapOlusturTiklama();

    Assert.assertEquals(registerPage.odaktakiAlanId(), alan.id(), "İmleç hatalı alana gitmedi.");
    Assert.assertFalse(registerPage.alanGecerliMi(alan), "Alan geçerli sayıldı: " + alan);
    String uyari = registerPage.tarayiciUyarisiOkuma(alan);
    Assert.assertFalse(uyari.isEmpty(), "Tarayıcı uyarısı çıkmadı: " + alan);
    Assert.assertTrue(registerPage.kayitEkraniAcikMi(), "Form gönderildi; kayıt ekranı kapandı.");

    return uyari;
  }
}