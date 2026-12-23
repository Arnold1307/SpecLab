package de.acme.speclab.settings.application;

import de.acme.speclab.shared.SecretCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SettingsConfig {

    @Bean
    SecretCipher secretCipher(@Value("${speclab.secret-key:}") String masterKey) {
        return new SecretCipher(masterKey);
    }
}
