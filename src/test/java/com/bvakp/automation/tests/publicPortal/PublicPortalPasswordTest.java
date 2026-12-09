package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.mail.MailpitClient;
import com.bvakp.automation.pages.publicPortal.PublicPortalAccountPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalLoginPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalPasswordResetPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRegisterPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalRegisterPage.KayitAlani;
import com.bvakp.automation.reporting.ReportManager;
import com.bvakp.automation.utils.TestDataUtil;
import java.util.UUID;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

/**
 * Şifre testleri: Profil Ayarları'ndan şifre değiştirme ve Şifremi Unuttum ile şifre sıfırlama.
 *
 * <p>Ortak rol kullanıcılarının şifresi değişirse diğer testler bozulur. Bu yüzden şifreyi
 * değiştiren her test kendi geçici "otomasyon_sifre_" kullanıcısını kayıt olup e-postayla
 * etkinleştirir. Şifreler her koşuda üretilir; şifreler ve e-postadaki bağlantılar loga yazılmaz.
 */
public class PublicPortalPasswordTest extends BaseTest {

    private static final String PROFIL_GUNCELLENDI = "Profil güncellendi";
    private static final String SIFIRLAMA_BILGISI =
            "Girdiğiniz bilgiyle kayıtlı bir hesap varsa şifre sıfırlama bağlantısı e-posta adresinize"
                    + " gönderildi.";
    private static final String SIFIRLAMA_KONUSU = "Açık Veri Portalı: Şifrenizi sıfırlayın";
    private static final String SIFRE_YENILENDI = "Şifreniz yenilendi.";
    private static final String HESAP_ALANI_ETIKETI = "E-posta veya kullanıcı adı";
    private static final String HESAP_ZORUNLU = "E-posta adresi veya kullanıcı adı zorunludur.";

    /** Kurallara uymayan şifreler: açıklama, şifre. */
    private static final String[][] ZAYIF_SIFRELER = {
            {"11 karakter", "Aa12345678!"},
            {"büyük harf yok", "abcdefgh1!xyz"},
            {"küçük harf yok", "ABCDEFGH1!XYZ"},
            {"rakam yok", "Abcdefgh!xyzw"},
            {"özel karakter yok", "Abcdefgh1xyzw"}
    };

    /** Testin kendi oluşturduğu kullanıcı. */
    private record GeciciKullanici(String ad, String eposta, String sifre) {}

    // =====================================================================
    // Profil Ayarları'ndan şifre değiştirme
    // =====================================================================

    /**
     * Mevcut şifre ve kurallara uygun yeni şifreyle şifrenin değiştirildiğini doğrular: başarı
     * mesajı çıkar, yeni şifreyle giriş yapılır, eski şifreyle giriş yapılamaz.
     */
    @Test
    public void sifreDegistirilir() {

        GeciciKullanici kullanici = geciciKullaniciOlusturma();
        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
        PublicPortalAccountPage hesapPage = new PublicPortalAccountPage(page());
        String yeniSifre = sifreUretme();

        profilAyarlariniAcma(hesapPage, kullanici.ad());
        ReportManager.step("Mevcut şifre ve kurallara uygun yeni şifreyle şifre değiştiriliyor.");
        hesapPage.sifreDegistirmeDenemesi(kullanici.sifre(), yeniSifre);

        String mesaj = hesapPage.basariMesajiOkuma();
        ReportManager.info("Kaydetmeden sonraki mesaj: " + mesaj);
        if (mesaj.isEmpty()) {
            Assert.fail(
                    "Şifre değişikliğinden sonra başarı mesajı çıkmadı: " + hesapPage.sifreHatasiOkuma());
        }
        Assert.assertEquals(mesaj, PROFIL_GUNCELLENDI, "Başarı mesajı farklı.");

        yeniSifreGecerliMi(loginPage, kullanici, yeniSifre);

        ReportManager.pass("Şifre değişti; yeni şifreyle giriş yapıldı, eski şifre geçersiz.");
    }

    /**
     * Şifre değiştirirken kurallara uymayan yeni şifrenin kabul edilmediğini ve mevcut şifrenin
     * geçerli kaldığını doğrular. Uzunluğu tarayıcı, diğer kuralları sunucu denetleyebilir; ikisi de
     * kabul edilir.
     */
    @Test
    public void zayifYeniSifreReddedilir() {

        GeciciKullanici kullanici = geciciKullaniciOlusturma();
        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
        PublicPortalAccountPage hesapPage = new PublicPortalAccountPage(page());
        SoftAssert soft = new SoftAssert();

        for (String[] satir : ZAYIF_SIFRELER) {
            String aciklama = satir[0];
            profilAyarlariniAcma(hesapPage, kullanici.ad());

            ReportManager.step("Kurala uymayan yeni şifre deneniyor: " + aciklama);
            hesapPage.sifreDegistirmeDenemesi(kullanici.sifre(), satir[1]);
            String uyari = hesapPage.yeniSifreTarayiciUyarisi();
            if (uyari.isEmpty()) {
                uyari = hesapPage.sifreHatasiOkuma();
            }
            ReportManager.info(aciklama + " | Uyarı: " + uyari);
            soft.assertFalse(uyari.isEmpty(), aciklama + ": kurala uymayan şifre için uyarı çıkmadı.");
        }

        oturumuKapatma(loginPage, kullanici.ad());

        ReportManager.step("Mevcut şifreyle giriş yapılıyor; şifre değişmemiş olmalı.");
        girisDenemesi(loginPage, kullanici.ad(), kullanici.sifre());
        soft.assertTrue(
                loginPage.girisYapildiMi(kullanici.ad()),
                "Mevcut şifre geçersiz oldu; zayıf şifrelerden biri kabul edilmiş: "
                        + loginPage.girisHataMesajiAlma());
        soft.assertAll();

        ReportManager.pass("Kurallara uymayan yeni şifreler kabul edilmedi; mevcut şifre geçerli.");
    }

    // =====================================================================
    // Şifremi Unuttum
    // =====================================================================

    /**
     * Giriş ekranındaki "Şifremi unuttum" bağlantısının Şifremi Unuttum ekranını açtığını, ekranda
     * alanın, butonun ve geri dönüş bağlantısının bulunduğunu ve "Giriş ekranına dönün" ile giriş
     * ekranına dönüldüğünü doğrular. Oturum açılmaz.
     */
    @Test
    public void sifremiUnuttumEkraniAcilir() {

        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
        PublicPortalPasswordResetPage sifirlamaPage = new PublicPortalPasswordResetPage(page());

        ReportManager.step("Giriş ekranından Şifremi unuttum bağlantısına tıklanıyor.");
        loginPage.anaSayfaAcma();
        loginPage.girisEkraniniAcma();
        Assert.assertTrue(loginPage.girisEkraniAcikMi(), "Ön koşul: giriş ekranı açılmadı.");
        sifirlamaPage.girisEkranindanAcma();

        Assert.assertTrue(
                sifirlamaPage.ekranAcikMi(),
                "Şifremi Unuttum ekranı ya da alanları görünmüyor: " + loginPage.adresAlma());
        Assert.assertEquals(
                sifirlamaPage.hesapAlaniEtiketiOkuma(), HESAP_ALANI_ETIKETI, "Alan etiketi farklı.");

        ReportManager.step("Giriş ekranına dönün bağlantısına tıklanıyor.");
        sifirlamaPage.girisEkraninaDonme();
        Assert.assertTrue(
                loginPage.girisEkraniAcikMi(), "Giriş ekranına dönülmedi: " + loginPage.adresAlma());

        ReportManager.pass("Şifremi Unuttum ekranı açıldı ve giriş ekranına dönüldü.");
    }

    /** E-posta / kullanıcı adı alanı boşken sıfırlama isteğinin işleme alınmadığını doğrular. */
    @Test
    public void bosAlanlaSifirlamaYapilamaz() {

        PublicPortalPasswordResetPage sifirlamaPage = new PublicPortalPasswordResetPage(page());

        ReportManager.step("Alan boşken Sıfırlama Bağlantısı Gönder'e tıklanıyor.");
        sifirlamaPage.ekraniAcma();
        sifirlamaPage.sifirlamaIstegiGonderme("");

        String hata = sifirlamaPage.ustHataMesajiOkuma();
        ReportManager.info("Boş alan uyarısı: " + hata);

        Assert.assertEquals(hata, HESAP_ZORUNLU, "Boş alan için hata mesajı farklı ya da yok.");
        Assert.assertTrue(sifirlamaPage.ekranAcikMi(), "Şifremi Unuttum ekranından çıkıldı.");
        Assert.assertFalse(
                sifirlamaPage.basariMesajiVarMi(), "Boş alanla sıfırlama isteği kabul edildi.");

        ReportManager.pass("Boş alanla sıfırlama isteği işleme alınmadı. Uyarı: " + hata);
    }

    /**
     * Kayıtlı e-postayla şifre sıfırlamanın baştan sona çalıştığını doğrular: bilgilendirme çıkar,
     * e-posta gelir, bağlantıyla yeni şifre belirlenir, yeni şifreyle giriş yapılır, eski şifreyle
     * yapılamaz. Ek olarak kullanılmış bağlantının ikinci kez çalışmadığına bakılır.
     */
    @Test
    public void sifreSifirlanir() {

        GeciciKullanici kullanici = geciciKullaniciOlusturma();
        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
        PublicPortalPasswordResetPage sifirlamaPage = new PublicPortalPasswordResetPage(page());
        MailpitClient mailpit = new MailpitClient(page().request());
        String yeniSifre = sifreUretme();
        oturumuKapatma(loginPage, kullanici.ad());

        ReportManager.step("Kayıtlı e-postayla sıfırlama isteniyor: " + kullanici.eposta());
        sifirlamaPage.ekraniAcma();
        sifirlamaPage.sifirlamaIstegiGonderme(kullanici.eposta());
        Assert.assertEquals(
                sifirlamaPage.basariMesajiOkuma(), SIFIRLAMA_BILGISI, "Bilgilendirme mesajı farklı.");

        String baglanti = mailpit.sifirlamaBaglantisiBekleme(kullanici.eposta());
        String konu = mailpit.sonKonuOkuma(kullanici.eposta()).orElse("");
        ReportManager.info("Sıfırlama e-postasının konusu: " + konu);
        Assert.assertEquals(konu, SIFIRLAMA_KONUSU, "Sıfırlama e-postasının konusu farklı.");

        ReportManager.step("E-postadaki bağlantıyla yeni şifre belirleniyor.");
        sifirlamaPage.baglantiAcma(baglanti);
        Assert.assertTrue(sifirlamaPage.yeniSifreEkraniAcikMi(), "Yeni şifre ekranı açılmadı.");
        sifirlamaPage.yeniSifreBelirleme(yeniSifre);
        Assert.assertEquals(
                sifirlamaPage.basariMesajiOkuma(), SIFRE_YENILENDI, "Şifre yenilendi mesajı farklı.");

        yeniSifreGecerliMi(loginPage, kullanici, yeniSifre);

        ReportManager.step("Kullanılmış sıfırlama bağlantısı tekrar açılıyor.");
        oturumuKapatma(loginPage, kullanici.ad());
        sifirlamaPage.baglantiAcma(baglanti);
        SoftAssert soft = new SoftAssert();
        soft.assertFalse(
                sifirlamaPage.yeniSifreEkraniAcikMi(),
                "Kullanılmış sıfırlama bağlantısıyla yeni şifre ekranı yine açıldı.");
        ReportManager.info("Kullanılmış bağlantı sonucu: " + sifirlamaPage.hataMesajlariOkuma());
        soft.assertAll();

        ReportManager.pass("Şifre e-postadaki bağlantıyla sıfırlandı; yeni şifre geçerli.");
    }

    /** Kayıtlı kullanıcı adıyla sıfırlama istenince hesabın e-postasına bağlantı geldiğini doğrular. */
    @Test
    public void kullaniciAdiylaBaglantiGelir() {

        GeciciKullanici kullanici = geciciKullaniciOlusturma();
        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
        PublicPortalPasswordResetPage sifirlamaPage = new PublicPortalPasswordResetPage(page());
        oturumuKapatma(loginPage, kullanici.ad());

        ReportManager.step("Kullanıcı adıyla sıfırlama isteniyor: " + kullanici.ad());
        sifirlamaPage.ekraniAcma();
        sifirlamaPage.sifirlamaIstegiGonderme(kullanici.ad());
        Assert.assertEquals(
                sifirlamaPage.basariMesajiOkuma(), SIFIRLAMA_BILGISI, "Bilgilendirme mesajı farklı.");

        String baglanti =
                new MailpitClient(page().request()).sifirlamaBaglantisiBekleme(kullanici.eposta());
        Assert.assertFalse(baglanti.isEmpty(), "Sıfırlama bağlantısı gelmedi.");

        ReportManager.pass("Kullanıcı adıyla istenen sıfırlama bağlantısı hesabın e-postasına geldi.");
    }

    // =====================================================================
    // Yardımcılar
    // =====================================================================

    /**
     * Geçici kullanıcıyı kayıt eder, Mailpit'teki bağlantıyla etkinleştirir ve giriş yapar. Doğrulama
     * bağlantısı ve şifre loga yazılmaz.
     */
    private GeciciKullanici geciciKullaniciOlusturma() {

        String ad = TestDataUtil.dinamikAdOlusturma("otomasyon_sifre");
        String eposta = ad + "@ornek.gov.tr";
        String sifre = sifreUretme();
        PublicPortalRegisterPage kayitPage = new PublicPortalRegisterPage(page());
        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());

        ReportManager.step("Geçici kullanıcı kaydı yapılıyor: " + ad);
        kayitPage.kayitEkraniniAcma();
        kayitPage.alanDoldurma(KayitAlani.AD_SOYAD, "Otomasyon Şifre");
        kayitPage.alanDoldurma(KayitAlani.EPOSTA, eposta);
        kayitPage.alanDoldurma(KayitAlani.KULLANICI_ADI, ad);
        kayitPage.alanDoldurma(KayitAlani.SIFRE, sifre);
        kayitPage.alanDoldurma(KayitAlani.SIFRE_TEKRAR, sifre);
        kayitPage.onayVerme(KayitAlani.KVKK_ONAYI, true);
        kayitPage.onayVerme(KayitAlani.KOSUL_ONAYI, true);
        kayitPage.robotDogrulamasiniYapma();
        kayitPage.hesapOlusturTiklama();
        Assert.assertTrue(
                kayitPage.dogrulamaEkraniAcikMi(),
                "Ön koşul: geçici kullanıcı kaydı alınmadı: " + kayitPage.ustHataMesajiOkuma());

        page().navigate(new MailpitClient(page().request()).dogrulamaBaglantisiBekleme(eposta));
        Assert.assertTrue(
                loginPage.girisEkraniAcikMi(), "Ön koşul: doğrulamadan sonra giriş ekranı açılmadı.");

        loginPage.girisYapma(ad, sifre);
        Assert.assertTrue(
                loginPage.girisYapildiMi(ad),
                "Ön koşul: geçici kullanıcıyla giriş yapılamadı: " + loginPage.girisHataMesajiAlma());
        return new GeciciKullanici(ad, eposta, sifre);
    }


    /** Kurallara uyan 12 karakterli şifre: büyük ve küçük harf, rakam, özel karakter. */
    private static String sifreUretme() {
        return "Ot" + UUID.randomUUID().toString().substring(0, 7) + "9!x";
    }

    /** Oturumu kapatıp yeni şifreyle giriş yapıldığını, eski şifreyle yapılamadığını doğrular. */
    private void yeniSifreGecerliMi(
            PublicPortalLoginPage loginPage, GeciciKullanici kullanici, String yeniSifre) {

        oturumuKapatma(loginPage, kullanici.ad());

        ReportManager.step("Yeni şifreyle giriş yapılıyor.");
        girisDenemesi(loginPage, kullanici.ad(), yeniSifre);
        Assert.assertTrue(
                loginPage.girisYapildiMi(kullanici.ad()),
                "Yeni şifreyle giriş yapılamadı: " + loginPage.girisHataMesajiAlma());

        oturumuKapatma(loginPage, kullanici.ad());

        ReportManager.step("Eski şifreyle giriş deneniyor.");
        girisDenemesi(loginPage, kullanici.ad(), kullanici.sifre());
        Assert.assertFalse(loginPage.girisYapildiMi(kullanici.ad()), "Eski şifreyle giriş yapılabildi.");
        String hata = loginPage.girisHataMesajiAlma();
        ReportManager.info("Eski şifreyle giriş hatası: " + hata);
        Assert.assertFalse(hata.isEmpty(), "Eski şifreyle girişte hata mesajı gösterilmedi.");
    }

    private void profilAyarlariniAcma(PublicPortalAccountPage hesapPage, String kullanici) {
        hesapPage.hesabimAcma(kullanici);
        hesapPage.sekmeAcma("Profil Ayarları");
        Assert.assertTrue(hesapPage.profilAyarlariAcikMi(), "Ön koşul: Profil Ayarları açılmadı.");
    }

    /** Oturum hâlâ açıksa çıkış yapar. */
    private void oturumuKapatma(PublicPortalLoginPage loginPage, String kullanici) {
        loginPage.anaSayfaAcma();
        if (loginPage.girisYapildiMi(kullanici)) {
            ReportManager.step("Çıkış yapılıyor.");
            loginPage.cikisYapma();
            Assert.assertTrue(loginPage.cikisYapildiMi(), "Ön koşul: çıkış yapılamadı.");
        } else {
            ReportManager.info("Oturum zaten kapalı.");
        }
    }

    private void girisDenemesi(PublicPortalLoginPage loginPage, String kullanici, String sifre) {
        loginPage.anaSayfaAcma();
        loginPage.girisEkraniniAcma();
        loginPage.girisYapma(kullanici, sifre);
    }
}