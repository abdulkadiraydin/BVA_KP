package com.bvakp.automation.core.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.SameSiteAttribute;
import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AVP oturumunu (çerezler ve tarayıcı depolaması) kullanıcı başına ayrı dosyada saklar.
 *
 * <p>Dosya adı oturumun sahibini gösterir (ör. target/auth/avp-auth-test.steward.json). Test
 * başlarken yalnız o testin rolünün kullanıcısına ait dosya yüklenir; böylece başka kullanıcının
 * oturumuyla açılıp kullanıcı değiştirmek gerekmez. Dosya yoksa ya da oturumun süresi dolmuşsa
 * test giriş yapar ve oturumu kendi kullanıcısının dosyasına kaydeder.
 */
public final class AvpAuthStateManager {

  private static final Path KLASOR = Paths.get("target", "auth");
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private AvpAuthStateManager() {}

  /** Kullanıcının oturum dosyasının yolu. */
  public static Path dosyaYolu(String kullaniciAdi) {
    return KLASOR.resolve("avp-auth-" + kullaniciAdi.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
  }

  /** Kullanıcının kayıtlı oturum dosyası varsa true döner. */
  public static boolean authStateVarMi(String kullaniciAdi) {
    return Files.exists(dosyaYolu(kullaniciAdi));
  }

  /**
   * Başarılı girişten sonra tarayıcı oturumunu kullanıcının dosyasına kaydeder. Önce geçici dosyaya
   * yazılıp sonra taşınır; paralel testler yarım dosya görmez.
   */
  public static void authStateKaydetme(BrowserContext context, String kullaniciAdi) {

    Path hedef = dosyaYolu(kullaniciAdi);
    Path gecici = null;

    try {
      Files.createDirectories(KLASOR);
      gecici = Files.createTempFile(KLASOR, "avp-auth-", ".tmp");
      context.storageState(new BrowserContext.StorageStateOptions().setPath(gecici));

      try {
        Files.move(
                gecici, hedef, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(gecici, hedef, StandardCopyOption.REPLACE_EXISTING);
      }

    } catch (IOException e) {
      try {
        if (gecici != null) {
          Files.deleteIfExists(gecici);
        }
      } catch (IOException silmeHatasi) {
        e.addSuppressed(silmeHatasi);
      }
      throw new RuntimeException("AVP oturum dosyası kaydedilemedi: " + hedef, e);
    }
  }

  /**
   * Kullanıcının kayıtlı çerezlerini tarayıcı bağlamına ekler. Portal açılmadan önce çağrılır.
   *
   * @return dosya vardı ve çerezler eklendiyse true
   */
  public static boolean cerezleriYukleme(BrowserContext context, String kullaniciAdi) {
    JsonNode durum = dosyaOkuma(kullaniciAdi);
    if (durum == null) {
      return false;
    }
    List<Cookie> cerezler = new ArrayList<>();
    for (JsonNode c : durum.path("cookies")) {
      Cookie cerez =
              new Cookie(c.path("name").asText(), c.path("value").asText())
                      .setDomain(c.path("domain").asText())
                      .setPath(c.path("path").asText("/"))
                      .setExpires(c.path("expires").asDouble(-1))
                      .setHttpOnly(c.path("httpOnly").asBoolean())
                      .setSecure(c.path("secure").asBoolean());
      if (c.hasNonNull("sameSite")) {
        cerez.setSameSite(
                SameSiteAttribute.valueOf(c.path("sameSite").asText().toUpperCase(Locale.ROOT)));
      }
      cerezler.add(cerez);
    }
    if (!cerezler.isEmpty()) {
      context.addCookies(cerezler);
    }
    return true;
  }

  /**
   * Kullanıcının kayıtlı tarayıcı depolamasını (localStorage) açık sayfanın adresine yazar. Portal
   * açıldıktan sonra çağrılır; bir şey yazıldıysa sayfanın yenilenmesi gerekir.
   *
   * @return yazılan kayıt varsa true
   */
  public static boolean yerelDepolamayiYukleme(Page page, String kullaniciAdi) {
    JsonNode durum = dosyaOkuma(kullaniciAdi);
    if (durum == null) {
      return false;
    }
    String kaynak = (String) page.evaluate("() => location.origin");
    Map<String, String> kayitlar = new LinkedHashMap<>();
    for (JsonNode origin : durum.path("origins")) {
      if (kaynak.equals(origin.path("origin").asText())) {
        for (JsonNode kayit : origin.path("localStorage")) {
          kayitlar.put(kayit.path("name").asText(), kayit.path("value").asText());
        }
      }
    }
    if (kayitlar.isEmpty()) {
      return false;
    }
    page.evaluate(
            "kayitlar => Object.entries(kayitlar).forEach(([k, v]) => localStorage.setItem(k, v))",
            kayitlar);
    return true;
  }

  /** Kullanıcının oturum dosyası; yoksa ya da okunamıyorsa null. */
  private static JsonNode dosyaOkuma(String kullaniciAdi) {
    Path dosya = dosyaYolu(kullaniciAdi);
    if (!Files.exists(dosya)) {
      return null;
    }
    try {
      return MAPPER.readTree(dosya.toFile());
    } catch (IOException e) {
      // Bozuk dosya: yok sayılır, test giriş yapıp yeniden yazar.
      return null;
    }
  }
}