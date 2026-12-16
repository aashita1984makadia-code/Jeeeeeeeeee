package com.example.crypto

import android.net.Uri
import android.util.Base64
import com.example.model.DeviceCategory
import com.example.model.PairingPayload
import com.example.model.WirePacket
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object JeelCrypto {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val secureRandom = SecureRandom()

    fun generatePin(length: Int = 6): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(secureRandom.nextInt(10))
        }
        return sb.toString()
    }

    fun generateNonce(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeAuthHmac(pin: String, nonce: String, senderId: String, timestamp: Long): String {
        val keyBytes = sha256Raw("jeel-auth:$pin")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        val data = "$nonce|$senderId|$timestamp".toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(mac.doFinal(data), Base64.NO_WRAP)
    }

    fun verifyAuthHmac(pin: String, nonce: String, senderId: String, timestamp: Long, candidateHmac: String): Boolean {
        if (candidateHmac.isBlank() || pin.isBlank()) return false
        val expected = computeAuthHmac(pin, nonce, senderId, timestamp)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            candidateHmac.toByteArray(Charsets.UTF_8)
        )
    }

    private fun deriveAesKey(pin: String, salt: String = "JEEL_WIRELESS_AES_V1"): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(Charsets.UTF_8), 10000, 256)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptPacket(packet: WirePacket, pin: String): WirePacket {
        if (pin.isBlank()) return packet
        val plaintext = json.encodeToString(WirePacket.serializer(), packet)
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(pin), GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return WirePacket(
            type = "ENCRYPTED",
            senderId = packet.senderId,
            senderName = packet.senderName,
            senderCategory = packet.senderCategory,
            timestamp = packet.timestamp,
            encryptedData = Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            roomId = packet.roomId,
            targetId = packet.targetId
        )
    }

    fun decryptPacket(envelope: WirePacket, pin: String): WirePacket? {
        if (envelope.type != "ENCRYPTED") return envelope
        if (pin.isBlank() || envelope.encryptedData.isBlank() || envelope.iv.isBlank()) return null
        return runCatching {
            val iv = Base64.decode(envelope.iv, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(envelope.encryptedData, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(pin), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            json.decodeFromString(WirePacket.serializer(), plain)
        }.getOrNull()
    }

    fun encodePairingUri(payload: PairingPayload): String {
        return Uri.Builder()
            .scheme("jeel")
            .authority("pair")
            .appendQueryParameter("id", payload.deviceId)
            .appendQueryParameter("name", payload.deviceName)
            .appendQueryParameter("cat", payload.category.name)
            .appendQueryParameter("ip", payload.lanIp)
            .appendQueryParameter("ws", payload.wsPort.toString())
            .appendQueryParameter("http", payload.httpPort.toString())
            .appendQueryParameter("pin", payload.pin)
            .appendQueryParameter("relay", payload.relayUrl)
            .appendQueryParameter("room", payload.roomId)
            .appendQueryParameter("fp", payload.tlsFingerprint)
            .appendQueryParameter("enc", payload.supportsEncryption.toString())
            .build()
            .toString()
    }

    fun parsePairingPayload(raw: String): PairingPayload? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("{")) {
            return runCatching {
                json.decodeFromString(PairingPayload.serializer(), trimmed)
            }.getOrNull()
        }
        return runCatching {
            val uri = Uri.parse(trimmed)
            if (uri.scheme != "jeel" || uri.host != "pair") return null
            val catName = uri.getQueryParameter("cat") ?: DeviceCategory.OTHER.name
            val category = DeviceCategory.entries.firstOrNull { it.name == catName } ?: DeviceCategory.OTHER
            PairingPayload(
                deviceId = uri.getQueryParameter("id").orEmpty().ifBlank { generateNonce().take(12) },
                deviceName = uri.getQueryParameter("name").orEmpty().ifBlank { "JEEL Receiver" },
                category = category,
                lanIp = uri.getQueryParameter("ip").orEmpty(),
                wsPort = uri.getQueryParameter("ws")?.toIntOrNull() ?: 47891,
                httpPort = uri.getQueryParameter("http")?.toIntOrNull() ?: 47892,
                pin = uri.getQueryParameter("pin").orEmpty(),
                relayUrl = uri.getQueryParameter("relay").orEmpty(),
                roomId = uri.getQueryParameter("room").orEmpty(),
                tlsFingerprint = uri.getQueryParameter("fp").orEmpty(),
                supportsEncryption = uri.getQueryParameter("enc")?.toBooleanStrictOrNull() ?: true
            )
        }.getOrNull()
    }

    private fun sha256Raw(input: String): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    }
}
