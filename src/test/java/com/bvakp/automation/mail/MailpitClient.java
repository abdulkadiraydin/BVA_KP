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
 * <p>Doğrulama bağlantısı hesabı etkinleştiren anahtarı içerdiği için loga yazılmaz.
 */
public class MailpitClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern DOGRULAMA_BAGLANTISI =
            Pattern.compile("https?://\\S+/user/verify/\\S+");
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
        ReportManager.step("Mailpit'te doğrulama e-postası bekleniyor: " + eposta);
        String baglanti =
                Awaitility.await("Doğrulama e-postası: " + eposta)
                        .atMost(EPOSTA_BEKLEME)
                        .pollInterval(Duration.ofSeconds(2))
                        .ignoreExceptions()
                        .until(
                                () -> sonMesajMetni(eposta).flatMap(MailpitClient::baglantiBulma),
                                Optional::isPresent)
                        .orElseThrow();
        ReportManager.info("Doğrulama e-postası geldi; bağlantı alındı (anahtar loglanmaz).");
        return baglanti;
    }

    /** Adrese gelen en son e-postanın düz metni; e-posta yoksa boş. */
    private Optional<String> sonMesajMetni(String eposta) {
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
        JsonNode mesaj = jsonOkuma(istek.get(kokAdres + "/api/v1/message/" + id));
        return Optional.of(mesaj.path("Text").asText());
    }

    private static Optional<String> baglantiBulma(String metin) {
        Matcher m = DOGRULAMA_BAGLANTISI.matcher(metin);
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