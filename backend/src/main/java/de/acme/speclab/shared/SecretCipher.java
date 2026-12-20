package de.acme.speclab.shared;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-GCM for stored secrets. The master key comes from SPECLAB_SECRET_KEY (32 random bytes, base64). Each write
 * uses a fresh 12-byte IV; the stored form is base64(iv || ciphertext). Without a master key, writing is refused.
 */
public class SecretCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(String base64Key) {
        this.key = parse(base64Key);
    }

    public boolean isAvailable() {
        return key != null;
    }

    public String encrypt(String plaintext) {
        requireKey();
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] body = cipher.doFinal(plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + body.length).put(iv).put(body).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Geheimnis konnte nicht verschlüsselt werden.", e);
        }
    }

    public String decrypt(String stored) {
        requireKey();
        try {
            ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(stored));
            byte[] iv = new byte[IV_BYTES];
            buffer.get(iv);
            byte[] body = new byte[buffer.remaining()];
            buffer.get(body);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(body), java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            // Wrong master key or tampered data: the message does not say which, so nothing about the secret leaks.
            throw new IllegalStateException("Gespeichertes Geheimnis ist nicht lesbar (SPECLAB_SECRET_KEY geändert?).", e);
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new IllegalStateException("SPECLAB_SECRET_KEY ist nicht gesetzt. Geheimnisse können nicht gespeichert werden.");
        }
    }

    private static SecretKey parse(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) return null;
        byte[] raw = Base64.getDecoder().decode(base64Key.trim());
        if (raw.length != 32) {
            throw new IllegalStateException("SPECLAB_SECRET_KEY muss 32 Byte (base64) enthalten.");
        }
        return new SecretKeySpec(raw, "AES");
    }
}
