package com.bvakp.automation.tests.publicPortal;

import com.bvakp.automation.base.BaseTest;
import com.bvakp.automation.core.auth.PublicPortalRol;
import com.bvakp.automation.pages.publicPortal.PublicPortalLoginPage;
import com.bvakp.automation.pages.publicPortal.PublicPortalProfilePage;
import com.bvakp.automation.reporting.ReportManager;
import java.util.List;
import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Kamuya açık portalda Hesabım > Profil Ayarları testleri.
 *
 * <p>Testler talep rolünün kullanıcısıyla (kayıtlı oturumla) çalışır ve profilde kalıcı değişiklik
 * yapmaz. Şifre değiştirme yalnız yanlış mevcut şifreyle denenir.
 */
public class PublicPortalProfileTest extends BaseTest {

    private static final String HATALI_MEVCUT_SIFRE = "HataliSifre123!";

    /** Hesabım sekmesinden açılan Profil Ayarları formunu açar. */
    private PublicPortalProfilePage profilAyarlariniAcma() {

        PublicPortalLoginPage loginPage = new PublicPortalLoginPage(page());
        PublicPortalProfilePage profilePage = new PublicPortalProfilePage(page());
        String kullanici = PublicPortalRol.TALEP.kullaniciAdi();

        loginPage.rolIleGirisYapma(PublicPortalRol.TALEP);
        Assert.assertTrue(loginPage.girisYapildiMi(kullanici), "Ön koşul: giriş yapılamadı.");

        ReportManager.step("Hesabım açılıp Profil Ayarları sekmesine geçiliyor.");
        profilePage.hesabimAcma(kullanici);
        profilePage.profilAyarlariSekmesiAcma();

        return profilePage;
    }

    /** Profil Ayarları'nın açıldığını, bölümlerin ve kullanıcının bilgilerinin geldiğini doğrular. */
    @Test
    public void profilAyarlariAcilir() {

        PublicPortalProfilePage profilePage = profilAyarlariniAcma();

        Assert.assertTrue(profilePage.profilAyarlariAcikMi(), "Profil Ayarları açılmadı.");
        Assert.assertEquals(
                profilePage.panelBasliklariniOkuma(),
                List.of("Profil bilgileri", "Şifre"),
                "Profil Ayarları bölümleri farklı.");
        Assert.assertEquals(
                profilePage.kullaniciAdiOkuma(),
                PublicPortalRol.TALEP.kullaniciAdi(),
                "Kullanıcı adı alanında oturumdaki kullanıcı yok.");
        Assert.assertTrue(
                profilePage.epostaOkuma().contains("@"), "E-posta alanı dolu gelmedi.");
        Assert.assertTrue(profilePage.sifreAlanlariBosMu(), "Şifre alanları boş gelmedi.");

        ReportManager.pass("Profil Ayarları kullanıcının bilgileriyle açıldı.");
    }

    /**
     * Yanlış mevcut şifreyle şifre değiştirilemediğini doğrular. Yeni şifre alanlarına kullanıcının
     * kendi şifresi yazılır: sistem yanlış mevcut şifreyi kabul etse bile şifre değişmez.
     */
    @Test
    public void yanlisSifreIleDegismez() {

        PublicPortalProfilePage profilePage = profilAyarlariniAcma();
        Assert.assertTrue(profilePage.profilAyarlariAcikMi(), "Ön koşul: Profil Ayarları açılmadı.");

        ReportManager.step("Yanlış mevcut şifreyle şifre değiştirme deneniyor.");
        profilePage.sifreDegistirmeDenemesi(HATALI_MEVCUT_SIFRE, PublicPortalRol.TALEP.parola());
        String hata = profilePage.sifreHatasiOkuma();

        Assert.assertFalse(hata.isEmpty(), "Yanlış mevcut şifre için hata gösterilmedi.");
        Assert.assertTrue(profilePage.profilAyarlariAcikMi(), "Profil Ayarları'ndan çıkıldı.");

        ReportManager.pass("Yanlış mevcut şifreyle şifre değiştirilemedi. Hata: " + hata);
    }
}