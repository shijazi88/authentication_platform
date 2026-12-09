package ai.motabiq.yemen_id

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Yemen ID device key (spec §6.2): P-256, signs requests and decisions, runs ECDH
 * for authenticator secrets.
 *
 * Android 12+ (API 31): one Android Keystore key for both, in StrongBox when the phone
 * has it, otherwise the TEE; it never leaves secure hardware. Older phones cannot do ECDH
 * with a Keystore key, so there the key is generated in software and kept encrypted by
 * a Keystore AES key.
 */
class DeviceKeys(private val context: Context) : MethodChannel.MethodCallHandler {

    private companion object {
        const val ALIAS = "yemenid.device"
        const val WRAP_ALIAS = "yemenid.device.wrap"
        const val PREFS = "yemenid.device_key"
        const val KEYSTORE = "AndroidKeyStore"
    }

    private val keyStore: KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    private val hardwareAgreement = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        try {
            when (call.method) {
                "create" -> result.success(create())
                "publicKey" -> result.success(publicKey()?.let { coordinates(it) })
                "sign" -> result.success(sign(call.argument<ByteArray>("data")!!))
                "agree" -> result.success(agree(call.argument<ByteArray>("x")!!, call.argument<ByteArray>("y")!!))
                "delete" -> { delete(); result.success(null) }
                "isHardwareBacked" -> result.success(isHardwareBacked())
                else -> result.notImplemented()
            }
        } catch (e: Exception) {
            result.error("DEVICE_KEY", e.toString(), null)
        }
    }

    private fun create(): Map<String, ByteArray> {
        delete()
        return if (hardwareAgreement) {
            val pair = try {
                keystorePair(strongBox = true)
            } catch (e: Exception) {
                keystorePair(strongBox = false)   // no StrongBox, or it cannot agree keys
            }
            coordinates(pair.public)
        } else {
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val wrap = wrappingKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, wrap) }
            val sealed = cipher.doFinal(pair.private.encoded)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("iv", b64(cipher.iv))
                .putString("private", b64(sealed))
                .putString("public", b64(pair.public.encoded))
                .apply()
            coordinates(pair.public)
        }
    }

    private fun keystorePair(strongBox: Boolean) = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE).apply {
        initialize(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_AGREE_KEY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .apply { if (strongBox) setIsStrongBoxBacked(true) }
                .build()
        )
    }.generateKeyPair()

    private fun publicKey(): PublicKey? =
        if (hardwareAgreement) {
            keyStore.getCertificate(ALIAS)?.publicKey
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("public", null)?.let {
                KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(it)))
            }
        }

    private fun privateKey(): PrivateKey {
        if (hardwareAgreement) {
            return keyStore.getKey(ALIAS, null) as? PrivateKey ?: throw IllegalStateException("No device key")
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val iv = prefs.getString("iv", null) ?: throw IllegalStateException("No device key")
        val sealed = prefs.getString("private", null) ?: throw IllegalStateException("No device key")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, unb64(iv)))
        }
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(cipher.doFinal(unb64(sealed))))
    }

    /** ECDSA P-256 / SHA-256; DER. */
    private fun sign(data: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").apply { initSign(privateKey()); update(data) }.sign()

    /** Raw ECDH shared secret Z with the sender's ephemeral key. */
    private fun agree(x: ByteArray, y: ByteArray): ByteArray {
        val params = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
        val peer = KeyFactory.getInstance("EC")
            .generatePublic(ECPublicKeySpec(ECPoint(BigInteger(1, x), BigInteger(1, y)), params))
        val agreement = if (hardwareAgreement) KeyAgreement.getInstance("ECDH", KEYSTORE) else KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey())
        agreement.doPhase(peer, true)
        return agreement.generateSecret()
    }

    private fun isHardwareBacked(): Boolean {
        if (!hardwareAgreement) return false
        val key = keyStore.getKey(ALIAS, null) as? PrivateKey ?: return false
        val info = KeyFactory.getInstance(key.algorithm, KEYSTORE).getKeySpec(key, KeyInfo::class.java)
        return info.securityLevel != KeyProperties.SECURITY_LEVEL_SOFTWARE
    }

    private fun delete() {
        if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun wrappingKey(): SecretKey {
        (keyStore.getKey(WRAP_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(WRAP_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    private fun coordinates(key: PublicKey): Map<String, ByteArray> {
        val w = (key as ECPublicKey).w
        return mapOf("x" to unsigned32(w.affineX), "y" to unsigned32(w.affineY))
    }

    private fun unsigned32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        return when {
            b.size == 32 -> b
            b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
            else -> ByteArray(32 - b.size) + b
        }
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
