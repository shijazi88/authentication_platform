package com.middleware.platform.unit;

import com.middleware.platform.citizenid.crypto.CidProperties;
import com.middleware.platform.citizenid.crypto.EnvKeyProvider;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.KeyProvider;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnvelopeEncryptorTest {

    private static final String KEY_A = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String KEY_B = Base64.getEncoder().encodeToString(filled(32, (byte) 7));
    private static final String CONTEXT = "cid_citizens.national_number";

    @Test
    void roundTripsAndUsesAFreshDataKeyPerValue() {
        EnvelopeEncryptor enc = encryptor(KEY_A, "env-1");

        byte[] first = enc.encrypt("213274040424", CONTEXT);
        byte[] second = enc.encrypt("213274040424", CONTEXT);

        assertThat(first).isNotEqualTo(second);
        assertThat(new String(first)).doesNotContain("213274040424");
        assertThat(enc.decrypt(first, CONTEXT)).isEqualTo("213274040424");
        assertThat(enc.decrypt(second, CONTEXT)).isEqualTo("213274040424");
        assertThat(enc.encrypt(null, CONTEXT)).isNull();
        assertThat(enc.decrypt(null, CONTEXT)).isNull();
    }

    @Test
    void valueBoundToItsColumnDoesNotDecryptElsewhere() {
        EnvelopeEncryptor enc = encryptor(KEY_A, "env-1");
        byte[] value = enc.encrypt("secret", CONTEXT);

        assertThatThrownBy(() -> enc.decrypt(value, "cid_devices.push_token"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void tamperedValueIsRejected() {
        EnvelopeEncryptor enc = encryptor(KEY_A, "env-1");
        byte[] value = enc.encrypt("secret", CONTEXT);
        value[value.length - 1] ^= 1;

        assertThatThrownBy(() -> enc.decrypt(value, CONTEXT)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> enc.decrypt(new byte[]{1, 3}, CONTEXT)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anotherMasterKeyCannotUnwrap() {
        byte[] value = encryptor(KEY_A, "env-1").encrypt("secret", CONTEXT);

        assertThatThrownBy(() -> encryptor(KEY_B, "env-1").decrypt(value, CONTEXT))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encryptor(KEY_A, "env-2").decrypt(value, CONTEXT))
                .hasMessageContaining("Unknown CID master key id");
    }

    @Test
    void unwrappedDataKeysAreCachedForReads() {
        AtomicInteger unwraps = new AtomicInteger();
        KeyProvider real = provider(KEY_A, "env-1");
        KeyProvider counting = new KeyProvider() {
            public String currentKeyId() { return real.currentKeyId(); }
            public byte[] wrap(byte[] dataKey) { return real.wrap(dataKey); }
            public byte[] unwrap(String keyId, byte[] wrapped) {
                unwraps.incrementAndGet();
                return real.unwrap(keyId, wrapped);
            }
        };
        EnvelopeEncryptor enc = new EnvelopeEncryptor(counting, props(KEY_A, "env-1"));
        byte[] value = enc.encrypt("secret", CONTEXT);

        enc.decrypt(value, CONTEXT);
        enc.decrypt(value, CONTEXT);

        assertThat(unwraps).hasValue(1);
    }

    @Test
    void missingMasterKeyFailsOnUseWithAClearMessage() {
        EnvelopeEncryptor enc = encryptor("", "env-1");

        assertThatThrownBy(() -> enc.encrypt("secret", CONTEXT)).hasMessageContaining("PLATFORM_CID_MASTER_KEY");
    }

    @Test
    void wrongKeyLengthIsRejectedAtStartup() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> provider(shortKey, "env-1")).hasMessageContaining("32 bytes");
    }

    private static EnvelopeEncryptor encryptor(String masterKey, String keyId) {
        return new EnvelopeEncryptor(provider(masterKey, keyId), props(masterKey, keyId));
    }

    private static EnvKeyProvider provider(String masterKey, String keyId) {
        return new EnvKeyProvider(props(masterKey, keyId), new MockEnvironment());
    }

    private static CidProperties props(String masterKey, String keyId) {
        return new CidProperties("env", keyId, masterKey, null, 5);
    }

    private static byte[] filled(int len, byte value) {
        byte[] b = new byte[len];
        java.util.Arrays.fill(b, value);
        return b;
    }
}
