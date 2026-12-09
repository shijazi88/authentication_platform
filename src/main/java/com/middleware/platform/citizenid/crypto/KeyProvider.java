package com.middleware.platform.citizenid.crypto;

/**
 * Holds the master key that wraps per-value data keys (envelope encryption,
 * spec §2.3). The master key never leaves the provider and is never stored in
 * the database.
 *
 * <p>{@link EnvKeyProvider} is for development and test. Production CID data
 * uses a cloud KMS provider, or Vault/OpenBao if the regulators require keys on
 * our own infrastructure. Switching providers needs only a re-wrap of the data
 * keys; the encrypted values themselves are not re-encrypted.
 */
public interface KeyProvider {

    /** Id of the master key that wraps new data keys; stored with every encrypted value. */
    String currentKeyId();

    /** Wraps a data key with the current master key. */
    byte[] wrap(byte[] dataKey);

    /** Unwraps a data key that was wrapped by the master key {@code keyId}. */
    byte[] unwrap(String keyId, byte[] wrappedKey);
}
