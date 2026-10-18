package de.acme.speclab.settings.application;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretCipherTest {

    private static String newKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    @Test
    void roundTripReturnsTheOriginalSecret() {
        SecretCipher cipher = new SecretCipher(newKey());

        String encrypted = cipher.encrypt("sk-secret-value");

        assertThat(cipher.decrypt(encrypted)).isEqualTo("sk-secret-value");
    }

    @Test
    void ciphertextDoesNotContainThePlaintextAndDiffersPerWrite() {
        SecretCipher cipher = new SecretCipher(newKey());

        String first = cipher.encrypt("sk-secret-value");
        String second = cipher.encrypt("sk-secret-value");

        assertThat(first).doesNotContain("sk-secret-value");
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void tamperedCiphertextIsRejected() {
        SecretCipher cipher = new SecretCipher(newKey());
        String encrypted = cipher.encrypt("sk-secret-value");
        char flipped = encrypted.charAt(encrypted.length() - 2) == 'A' ? 'B' : 'A';
        String tampered = encrypted.substring(0, encrypted.length() - 2) + flipped + encrypted.charAt(encrypted.length() - 1);

        assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingMasterKeyRefusesToWriteSecretsWithAReadableMessage() {
        SecretCipher cipher = new SecretCipher("");

        assertThat(cipher.isAvailable()).isFalse();
        assertThatThrownBy(() -> cipher.encrypt("sk-secret-value"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("SPECLAB_SECRET_KEY");
    }

    @Test
    void keyThatIsNotThirtyTwoBytesIsRejected() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new SecretCipher(shortKey))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("32 Byte");
    }
}
