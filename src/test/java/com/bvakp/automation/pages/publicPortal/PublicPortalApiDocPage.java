package com.bvakp.automation.pages.publicPortal;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;

/** Kamuya açık portalda API Dokümantasyonu sayfası (/api-docs). */
public class PublicPortalApiDocPage extends PublicPortalBasePage {

  private final Locator icerik;

  public PublicPortalApiDocPage(Page page) {
    super(page);
    this.icerik = page.locator("main.bvakp-apidoc");
  }

  /** Ana sayfayı açar ve üst menüdeki "API" bağlantısına tıklar. */
  public void menudenAcma() {
    adresAcma("/");
    page.getByRole(AriaRole.NAVIGATION, new Page.GetByRoleOptions().setName("Ana menü"))
        .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("API").setExact(true))
        .click();
  }

  /** "API Dokümantasyonu" başlığıyla /api-docs açıksa true döner. */
  public boolean sayfaAcikMi() {
    return gorunurMu(
            icerik.getByRole(
                AriaRole.HEADING,
                new Locator.GetByRoleOptions()
                    .setName("API Dokümantasyonu")
                    .setExact(true)
                    .setLevel(1)))
        && page.url().contains("/api-docs");
  }

  /** Bölüm başlıkları (Temel adres, Veri sorgulama, Çalışan örnekler...). */
  public List<String> bolumBasliklariniOkuma() {
    return icerik.locator("section.bvakp-panel > h2").allInnerTexts().stream()
        .map(String::trim)
        .toList();
  }

  /** "Temel adres" bölümündeki API adresi. */
  public String temelAdresOkuma() {
    return icerik.locator("#basics pre code").first().innerText().trim();
  }

  /** datastore_search parametre tablosundaki parametre adları. */
  public List<String> sorguParametreleriniOkuma() {
    return icerik.locator("#datastore-search tbody th code").allInnerTexts().stream()
        .map(String::trim)
        .toList();
  }

  /** "Çalışan örnekler" bölümündeki kod örnekleri (curl, Python, JavaScript). */
  public List<String> ornekleriOkuma() {
    return icerik.locator("#examples pre code").allInnerTexts();
  }
}
