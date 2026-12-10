package com.bvakp.automation.core.auth;

import com.bvakp.automation.core.config.ConfigManager;

/**
 * Açık Veri sürecindeki kullanıcı rolleri. Her test, işlemi yapan rolün kullanıcısıyla çalışır.
 *
 * <p>Rolün kullanıcısı ortam dosyasındaki username.&lt;rol&gt; anahtarından okunur ve zorunludur;
 * ortak bir varsayılan kullanıcı yoktur. Parolası BVAKP_PASSWORD_&lt;ROL&gt; ortam değişkeninden
 * okunur; tanımlı değilse BVAKP_PASSWORD kullanılır.
 */
public enum PortalRol {
  /** Kaynak ve veri seti oluşturur, KVKK onayına gönderir, reddedilen veri setini düzenler. */
  HAZIRLAYAN("hazirlayan"),
  /** KVKK onayı verir veya reddeder. */
  KVKK("kvkk"),
  /** Yayınlar, yayını reddeder, arşivler, siler, manuel güncelleme başlatır. */
  YAYIN("yayin"),
  /** Koşu sonu temizliği: eski otomasyon veri setlerini arşivler/siler, kaynakları siler. */
  TEMIZLIK("temizlik"),
  /** Sisteme girebilen ama Açık Veri Yönetimi yetkisi olmayan kullanıcı. */
  YETKISIZ("yetkisiz");

  private final String anahtar;

  PortalRol(String anahtar) {
    this.anahtar = anahtar;
  }

  /** Rolün kullanıcı adı (username.&lt;rol&gt;); tanımlı değilse hata verir. */
  public String kullaniciAdi() {
    return ConfigManager.get("username." + anahtar);
  }

  /** Rolün parolası; BVAKP_PASSWORD_&lt;ROL&gt; yoksa BVAKP_PASSWORD. */
  public String parola() {
    String rolParolasi = ConfigManager.getOrDefault("password." + anahtar, null);
    return rolParolasi != null ? rolParolasi : ConfigManager.get("password");
  }
}
