package com.example.data.security

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.cryptoDataStore by preferencesDataStore(name = "paperguard_e2ee_keys")

/**
 * Established-algorithm End-to-End Encryption manager using:
 * - ECDH (secp256r1 / P-256) device key pairs
 * - SHA-256 key derivation for pairwise key wrapping
 * - AES-256-GCM authenticated encryption per message
 *
 * Private keys remain exclusively on the user's device; only X.509 public keys
 * are published to the campus directory for peer key exchange.
 */
class E2eeCryptoManager(private val context: Context) {

    private val secureRandom = SecureRandom()

    data class EncryptedPayload(
        val ciphertextBase64: String,
        val ivBase64: String,
        val wrappedKeys: Map<String, String>
    )

    suspend fun getOrCreateIdentityKeyPair(userId: String): KeyPair {
        val privKeyPref = stringPreferencesKey("ec_priv_$userId")
        val pubKeyPref = stringPreferencesKey("ec_pub_$userId")
        val prefs = context.cryptoDataStore.data.first()
        val storedPriv = prefs[privKeyPref]
        val storedPub = prefs[pubKeyPref]

        if (!storedPriv.isNullOrBlank() && !storedPub.isNullOrBlank()) {
            return try {
                val kf = KeyFactory.getInstance("EC")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(storedPriv, Base64.NO_WRAP)))
                val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(storedPub, Base64.NO_WRAP)))
                KeyPair(pub, priv)
            } catch (_: Exception) {
                generateAndStoreKeyPair(userId)
            }
        }
        return generateAndStoreKeyPair(userId)
    }

    suspend fun rotateKeyPair(userId: String): KeyPair = generateAndStoreKeyPair(userId)

    private suspend fun generateAndStoreKeyPair(userId: String): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val kp = kpg.generateKeyPair()
        val privB64 = Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP)
        val pubB64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        context.cryptoDataStore.edit { prefs ->
            prefs[stringPreferencesKey("ec_priv_$userId")] = privB64
            prefs[stringPreferencesKey("ec_pub_$userId")] = pubB64
        }
        return kp
    }

    fun exportPublicKeyBase64(publicKey: PublicKey): String =
        Base64.encodeToString(publicKey.encoded, Base64.NO_WRAP)

    suspend fun encryptMessageForParticipants(
        senderId: String,
        plaintext: String,
        participantPublicKeys: Map<String, String>
    ): EncryptedPayload {
        val myKeyPair = getOrCreateIdentityKeyPair(senderId)
        val msgKeyBytes = ByteArray(32).also { secureRandom.nextBytes(it) }
        val msgKey: SecretKey = SecretKeySpec(msgKeyBytes, "AES")

        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, msgKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val wrappedKeys = mutableMapOf<String, String>()
        // Always wrap for sender + each participant who has an exported public key
        val allRecipients = participantPublicKeys.toMutableMap()
        if (!allRecipients.containsKey(senderId)) {
            allRecipients[senderId] = exportPublicKeyBase64(myKeyPair.public)
        }

        allRecipients.forEach { (uid, pubB64) ->
            if (pubB64.isNotBlank()) {
                runCatching {
                    val peerPub = decodePublicKey(pubB64)
                    val sharedWrappingKey = derivePairwiseKey(myKeyPair.private, peerPub)
                    val wrapIv = ByteArray(12).also { secureRandom.nextBytes(it) }
                    val wrapCipher = Cipher.getInstance("AES/GCM/NoPadding")
                    wrapCipher.init(Cipher.ENCRYPT_MODE, sharedWrappingKey, GCMParameterSpec(128, wrapIv))
                    val wrapped = wrapCipher.doFinal(msgKeyBytes)
                    val combined = wrapIv + wrapped
                    wrappedKeys[uid] = Base64.encodeToString(combined, Base64.NO_WRAP)
                }
            }
        }

        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            wrappedKeys = wrappedKeys
        )
    }

    suspend fun decryptMessage(
        currentUserId: String,
        senderPublicKeyBase64: String,
        ciphertextBase64: String,
        ivBase64: String,
        wrappedKeys: Map<String, String>
    ): String? {
        val wrappedForMe = wrappedKeys[currentUserId] ?: return null
        if (senderPublicKeyBase64.isBlank() || ivBase64.isBlank()) return null

        return runCatching {
            val myKeyPair = getOrCreateIdentityKeyPair(currentUserId)
            val senderPub = decodePublicKey(senderPublicKeyBase64)
            val sharedWrappingKey = derivePairwiseKey(myKeyPair.private, senderPub)

            val combined = Base64.decode(wrappedForMe, Base64.NO_WRAP)
            if (combined.size <= 12) return null
            val wrapIv = combined.copyOfRange(0, 12)
            val wrappedBytes = combined.copyOfRange(12, combined.size)

            val unwrapCipher = Cipher.getInstance("AES/GCM/NoPadding")
            unwrapCipher.init(Cipher.DECRYPT_MODE, sharedWrappingKey, GCMParameterSpec(128, wrapIv))
            val msgKeyBytes = unwrapCipher.doFinal(wrappedBytes)
            val msgKey = SecretKeySpec(msgKeyBytes, "AES")

            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, msgKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun decodePublicKey(pubB64: String): PublicKey {
        val bytes = Base64.decode(pubB64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    private fun derivePairwiseKey(privateKey: PrivateKey, peerPublicKey: PublicKey): SecretKey {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privateKey)
        ka.doPhase(peerPublicKey, true)
        val sharedSecret = ka.generateSecret()
        val digest = MessageDigest.getInstance("SHA-256").digest(sharedSecret)
        return SecretKeySpec(digest, "AES")
    }
}
