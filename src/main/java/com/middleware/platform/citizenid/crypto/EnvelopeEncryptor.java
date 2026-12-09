package com.middleware.platform.citizenid.crypto;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * Envelope encryption for CID columns (spec §2.3). Every value gets its own
 * random data key; the {@link KeyProvider} wraps that key with the master key.
 *
 * <p>Stored layout ({@code varbinary}):
 * <pre>
 *   version (1) | keyId length (1) | keyId | wrapped key length (2) | wrapped key | iv || ciphertext || tag
 * </pre>
 * The {@code context} names the column (e.g. {@code "cid_citizens.national_number"}) and is
 * bound into the ciphertext, so a value copied into another column will not decrypt.
 */
@Component
public class EnvelopeEncryptor {

    private static final byte VERSION = 1;

    private final KeyProvider keyProvider;
    /** Unwrapped data keys, so reads do not call the provider (a KMS) every time. */
    private final Cache<String, byte[]> dataKeys;

    public EnvelopeEncryptor(KeyProvider keyProvider, CidProperties props) {
        this.keyProvider = keyProvider;
        this.dataKeys = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(props.dataKeyCacheMinutesOrDefault()))
                .maximumSize(10_000)
                .build();
    }

    public byte[] encrypt(String plaintext, String context) {
        if (plaintext == null) return null;
        byte[] dataKey = AesGcm.newKey();
        String keyId = keyProvider.currentKeyId();
        byte[] wrapped = keyProvider.wrap(dataKey);
        byte[] body = AesGcm.encrypt(dataKey, plaintext.getBytes(StandardCharsets.UTF_8), aad(context));

        byte[] id = keyId.getBytes(StandardCharsets.UTF_8);
        if (id.length > 255 || wrapped.length > 0xFFFF) {
            throw new IllegalStateException("Key id or wrapped key too long for the envelope header");
        }
        return ByteBuffer.allocate(1 + 1 + id.length + 2 + wrapped.length + body.length)
                .put(VERSION)
                .put((byte) id.length).put(id)
                .putShort((short) wrapped.length).put(wrapped)
                .put(body)
                .array();
    }

    public String decrypt(byte[] envelope, String context) {
        if (envelope == null) return null;
        try {
            ByteBuffer in = ByteBuffer.wrap(envelope);
            if (in.get() != VERSION) throw new IllegalStateException("Unsupported envelope version");
            byte[] id = new byte[Byte.toUnsignedInt(in.get())];
            in.get(id);
            byte[] wrapped = new byte[Short.toUnsignedInt(in.getShort())];
            in.get(wrapped);
            byte[] body = new byte[in.remaining()];
            in.get(body);

            String keyId = new String(id, StandardCharsets.UTF_8);
            byte[] dataKey = dataKeys.get(keyId + ":" + Base64.getEncoder().encodeToString(wrapped),
                    k -> keyProvider.unwrap(keyId, wrapped));
            return new String(AesGcm.decrypt(dataKey, body, aad(context)), StandardCharsets.UTF_8);
        } catch (java.nio.BufferUnderflowException ex) {
            throw new IllegalStateException("Malformed envelope", ex);
        }
    }

    private static byte[] aad(String context) {
        return ("cid:" + context).getBytes(StandardCharsets.UTF_8);
    }
}
