package de.acme.speclab.settings.application;

import de.acme.speclab.shared.SecretCipher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Connection settings stored in app_settings. A stored value overrides the environment default; a blank value
 * removes the override. Secret values are encrypted and never returned in clear text by {@link #view}.
 */
@Service
public class SettingsService {

    /** What the API may show: presence and a masked value, never a secret in clear text. */
    public record SettingView(String key, boolean present, boolean secret, String maskedValue) {}

    private final JdbcClient db;
    private final SecretCipher cipher;

    SettingsService(JdbcClient db, SecretCipher cipher) {
        this.db = db;
        this.cipher = cipher;
    }

    /** Current value, decrypted for secrets. Empty when no override is stored. */
    public Optional<String> value(String key) {
        return db.sql("SELECT value, secret FROM app_settings WHERE key = :k").param("k", key)
            .query((rs, n) -> rs.getBoolean(2) ? cipher.decrypt(rs.getString(1)) : rs.getString(1))
            .optional();
    }

    public SettingView view(String key) {
        return db.sql("SELECT secret FROM app_settings WHERE key = :k").param("k", key)
            .query((rs, n) -> rs.getBoolean(1)).optional()
            .map(secret -> secret
                ? new SettingView(key, true, true, "gesetzt")
                : new SettingView(key, true, false, value(key).orElse("")))
            .orElseGet(() -> new SettingView(key, false, false, null));
    }

    /** Stores the value, or removes the override when the value is blank. */
    public void put(String key, String value, boolean secret) {
        if (value == null || value.isBlank()) {
            db.sql("DELETE FROM app_settings WHERE key = :k").param("k", key).update();
            return;
        }
        String stored = secret ? cipher.encrypt(value) : value;
        db.sql("INSERT INTO app_settings (key, value, secret, updated_at) VALUES (:k, :v, :s, now()) "
                + "ON CONFLICT (key) DO UPDATE SET value = :v, secret = :s, updated_at = now()")
            .param("k", key).param("v", stored).param("s", secret).update();
    }
}
