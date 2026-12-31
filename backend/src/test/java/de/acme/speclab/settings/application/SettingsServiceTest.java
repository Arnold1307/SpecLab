package de.acme.speclab.settings.application;

import de.acme.speclab.shared.SecretCipher;
import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = "speclab.secret-key=" + SettingsServiceTest.KEY)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SettingsServiceTest {

    static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Autowired SettingsService settings;
    @Autowired JdbcClient db;

    @Test
    void secretIsStoredEncryptedAndNeverShownInClearText() {
        settings.put("ai.api-key", "sk-very-secret-123", true);

        String raw = db.sql("SELECT value FROM app_settings WHERE key = 'ai.api-key'").query(String.class).single();
        assertThat(raw).doesNotContain("sk-very-secret-123");
        assertThat(settings.value("ai.api-key")).contains("sk-very-secret-123");
        assertThat(settings.view("ai.api-key").maskedValue()).isEqualTo("gesetzt");
        assertThat(settings.view("ai.api-key").toString()).doesNotContain("sk-very-secret-123");
    }

    @Test
    void plainSettingIsShownAsItIs() {
        settings.put("ai.model", "qwen3.8-max", false);

        assertThat(settings.view("ai.model").maskedValue()).isEqualTo("qwen3.8-max");
    }

    @Test
    void blankValueClearsTheOverride() {
        settings.put("jira.project-key", "PROJ", false);

        settings.put("jira.project-key", "  ", false);

        assertThat(settings.value("jira.project-key")).isEqualTo(Optional.empty());
        assertThat(settings.view("jira.project-key").present()).isFalse();
    }

    @Test
    void secretWithoutMasterKeyIsRefusedWithAReadableMessage() {
        SettingsService noKey = new SettingsService(db, new SecretCipher(""));

        assertThatThrownBy(() -> noKey.put("jira.api-token", "token", true))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("SPECLAB_SECRET_KEY");
    }
}
