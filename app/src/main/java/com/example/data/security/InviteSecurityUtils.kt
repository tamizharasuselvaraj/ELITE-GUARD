package com.example.data.security

import android.util.Base64
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

object InviteSecurityUtils {
    const val WEB_INVITE_BASE_URL =
        "https://ais-dev-a7wi4bqv2ro3wcyivwpgqf-1040023673149.asia-northeast1.run.app/invite.html"
    const val CUSTOM_SCHEME_BASE_URL = "eliteguard://invite"
    const val DEFAULT_COUNTRY_CODE = "+91"
    const val INVITE_COOLDOWN_MS = 5_000L

    private val secureRandom = SecureRandom()

    /**
     * Generates a cryptographically random 32-byte URL-safe raw invitation token.
     * Store only [sha256Hex] of this token in Firestore.
     */
    fun generateInviteToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun tokenPrefix(rawToken: String): String = rawToken.take(6).uppercase()

    /**
     * Normalizes a user-entered or contact-book phone number into E.164 format.
     * Returns null if invalid.
     */
    fun normalizePhoneToE164(raw: String, defaultCountryCode: String = DEFAULT_COUNTRY_CODE): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val startsWithPlus = trimmed.startsWith("+")
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.length < 7 || digitsOnly.length > 15) return null

        val normalized = when {
            startsWithPlus -> "+$digitsOnly"
            digitsOnly.length == 10 -> "$defaultCountryCode$digitsOnly"
            digitsOnly.startsWith("00") && digitsOnly.length > 9 -> "+${digitsOnly.drop(2)}"
            digitsOnly.startsWith("0") && digitsOnly.length == 11 ->
                "$defaultCountryCode${digitsOnly.drop(1)}"
            else -> "+$digitsOnly"
        }

        val finalDigits = normalized.removePrefix("+")
        if (finalDigits.length !in 8..15) return null
        return normalized
    }

    fun hashPhoneE164(phoneE164: String): String = sha256Hex("eliteguard_phone:$phoneE164")

    fun maskPhone(phoneE164: String): String {
        val clean = phoneE164.trim()
        if (clean.length <= 5) return "***"
        val countryPart = if (clean.startsWith("+") && clean.length >= 10) {
            clean.take(clean.length - 10)
        } else {
            clean.take(3)
        }
        val tail = clean.takeLast(4)
        return "$countryPart •••• $tail"
    }

    const val OPEN_LINK_PHONE_HASH =
        "0000000000000000000000000000000000000000000000000000000000000000"

    fun isValidHttpsUrl(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        if (clean.contains(" ") || clean.length <= 10 || clean.length > 500) return false
        return try {
            val uri = java.net.URI(clean)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.host.contains('.')
        } catch (_: Exception) {
            false
        }
    }

    fun buildInviteWebLink(rawToken: String): String {
        val encoded = URLEncoder.encode(rawToken, StandardCharsets.UTF_8.name())
        return "$WEB_INVITE_BASE_URL?token=$encoded"
    }

    fun buildDeepLink(rawToken: String): String {
        val encoded = URLEncoder.encode(rawToken, StandardCharsets.UTF_8.name())
        return "$CUSTOM_SCHEME_BASE_URL?token=$encoded"
    }

    fun buildInvitationMessage(
        rawToken: String,
        apkDownloadUrl: String = "",
        iosDistributionUrl: String = ""
    ): String {
        val link = buildInviteWebLink(rawToken)
        return buildInvitationMessageFromLink(
            inviteLink = link,
            apkDownloadUrl = apkDownloadUrl,
            iosDistributionUrl = iosDistributionUrl
        )
    }

    fun buildInvitationMessageFromLink(
        inviteLink: String,
        apkDownloadUrl: String = "",
        iosDistributionUrl: String = ""
    ): String {
        val downloadLine = when {
            isValidHttpsUrl(apkDownloadUrl) -> apkDownloadUrl.trim()
            else -> WEB_INVITE_BASE_URL
        }
        val iosSection = if (isValidHttpsUrl(iosDistributionUrl)) {
            "\n\niOS App (TestFlight / App Store):\n${iosDistributionUrl.trim()}"
        } else {
            ""
        }
        return """ELITE GUARD – You're Invited!

Download ELITE GUARD:
$downloadLine

Join Your Private Group:
$inviteLink$iosSection

Install the app, verify your phone number, and open your invitation link to join the group."""
    }

    /**
     * Extracts an invitation token from either a web URL (`?token=` or `?invite=`)
     * or custom scheme deep link (`eliteguard://invite?token=...`).
     */
    fun extractTokenFromUriString(uriString: String?): String? {
        if (uriString.isNullOrBlank()) return null
        val trimmed = uriString.trim()
        val queryStart = trimmed.indexOf('?')
        if (queryStart >= 0) {
            val query = trimmed.substring(queryStart + 1).substringBefore('#')
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val key = pair.substring(0, eq).lowercase()
                    val value = pair.substring(eq + 1)
                    if ((key == "token" || key == "invite") && value.length >= 16) {
                        return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8.name())
                    }
                }
            }
        }
        return null
    }

    fun isWithinCooldown(lastActionMs: Long, nowMs: Long = System.currentTimeMillis(), cooldownMs: Long = INVITE_COOLDOWN_MS): Boolean {
        return lastActionMs > 0L && (nowMs - lastActionMs) < cooldownMs
    }
}

