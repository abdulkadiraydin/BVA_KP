package com.bvakp.automation.mail;

import com.bvakp.automation.core.config.ConfigManager;
import com.bvakp.automation.reporting.ReportManager;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.options.RequestOptions;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.awaitility.Awaitility;

/**
 * Test ortamındaki Mailpit gelen kutusunu API'si üzerinden okur. Portalın gönderdiği e-postalar
 * (ör. hesap doğrulama) buraya düşer; adres "mailpit.url" ayarından alınır.
 *
 * <p>Doğrulama ve şifre sıfırlama bağlantıları hesaba erişim sağlayan anahtar içerdiği için loga
 * yazılmaz.
 */
public class MailpitClient {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final Pattern DOGRULAMA_BAGLANTISI =
          Pattern.compile("https?://\\S+/user/verify/\\S+");
  private static final Pattern SIFIRLAMA_BAGLANTISI =
          Pattern.compile("https?://\\S+/user/reset/\\S+");
  private static final Duration EPOSTA_BEKLEME = Duration.ofSeconds(60);

  private final APIRequestContext istek;
  private final String kokAdres;

  /** Verilen istek bağlamıyla Mailpit'e bağlanır (ör. page().request()). */
  public MailpitClient(APIRequestContext istek) {
    this.istek = istek;
    this.kokAdres = ConfigManager.get("mailpit.url").replaceAll("/+$", "");
  }

  /**
   * Adrese gelen en son e-postadaki hesap doğrulama bağlantısını döndürür. E-posta gelene kadar en
   * fazla 60 saniye bekler.
   */
  public String dogrulamaBaglantisiBekleme(String eposta) {
    return baglantiBekleme(eposta, DOGRULAMA_BAGLANTISI, "Doğrulama");
  }

  /**
   * Adrese gelen en son e-postadaki şifre sıfırlama bağlantısını döndürür. E-posta gelene kadar en
   * fazla 60 saniye bekler.
   */
  public String sifirlamaBaglantisiBekleme(String eposta) {
    return baglantiBekleme(eposta, SIFIRLAMA_BAGLANTISI, "Şifre sıfırlama");
  }

  /**
   * Adrese gelen en son e-postanın konusu; adrese hiç e-posta gelmemişse boş. Beklemez, o anki
   * durumu okur.
   */
  public Optional<String> sonKonuOkuma(String eposta) {
    return sonMesaj(eposta).map(mesaj -> mesaj.path("Subject").asText());
  }

  /** Adrese gelen en son e-postada kalıba uyan bağlantı gelene kadar bekler ve döndürür. */
  private String baglantiBekleme(String eposta, Pattern kalip, String tur) {
    ReportManager.step("Mailpit'te " + tur.toLowerCase() + " e-postası bekleniyor: " + eposta);
    String baglanti =
            Awaitility.await(tur + " e-postası: " + eposta)
                    .atMost(EPOSTA_BEKLEME)
                    .pollInterval(Duration.ofSeconds(2))
                    .ignoreExceptions()
                    .until(
                            () -> sonMesajMetni(eposta).flatMap(metin -> baglantiBulma(metin, kalip)),
                            Optional::isPresent)
                    .orElseThrow();
    ReportManager.info(tur + " e-postası geldi; bağlantı alındı (anahtar loglanmaz).");
    return baglanti;
  }

  /** Adrese gelen en son e-postanın düz metni; e-posta yoksa boş. */
  private Optional<String> sonMesajMetni(String eposta) {
    return sonMesaj(eposta).map(mesaj -> mesaj.path("Text").asText());
  }

  /** Adrese gelen en son e-postanın tamamı (konu, metin…); e-posta yoksa boş. */
  private Optional<JsonNode> sonMesaj(String eposta) {
    JsonNode arama =
            jsonOkuma(
                    istek.get(
                            kokAdres + "/api/v1/search",
                            RequestOptions.create()
                                    .setQueryParam("query", "to:\"" + eposta + "\"")
                                    .setQueryParam("limit", 1)));
    JsonNode mesajlar = arama.path("messages");
    if (mesajlar.isEmpty()) {
      return Optional.empty();
    }
    String id = mesajlar.get(0).path("ID").asText();
    return Optional.of(jsonOkuma(istek.get(kokAdres + "/api/v1/message/" + id)));
  }

  private static Optional<String> baglantiBulma(String metin, Pattern kalip) {
    Matcher m = kalip.matcher(metin);
    return m.find() ? Optional.of(m.group()) : Optional.empty();
  }

  private static JsonNode jsonOkuma(APIResponse yanit) {
    if (!yanit.ok()) {
      throw new IllegalStateException(
              "Mailpit yanıtı başarısız: " + yanit.status() + " " + yanit.url());
    }
    try {
      return MAPPER.readTree(yanit.text());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}