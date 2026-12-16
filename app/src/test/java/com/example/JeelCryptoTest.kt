package com.example

import com.example.crypto.JeelCrypto
import com.example.model.DeviceCategory
import com.example.model.PairingPayload
import com.example.model.WirePacket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JeelCryptoTest {

    @Test
    fun `hmac authentication verifies matching pin and rejects wrong pin`() {
        val pin = "482910"
        val nonce = JeelCrypto.generateNonce()
        val ts = 1700000000000L
        val hmac = JeelCrypto.computeAuthHmac(pin, nonce, "ctrl-1", ts)

        assertTrue(JeelCrypto.verifyAuthHmac(pin, nonce, "ctrl-1", ts, hmac))
        assertFalse(JeelCrypto.verifyAuthHmac("999999", nonce, "ctrl-1", ts, hmac))
    }

    @Test
    fun `aes gcm encrypt and decrypt roundtrip preserves packet`() {
        val pin = "739104"
        val original = WirePacket(
            type = "KEY_EVENT",
            senderId = "phone-1",
            senderName = "Pixel",
            keyCode = "ENTER",
            modifiers = listOf("CTRL", "SHIFT")
        )
        val encrypted = JeelCrypto.encryptPacket(original, pin)
        assertEquals("ENCRYPTED", encrypted.type)
        assertTrue(encrypted.encryptedData.isNotBlank())

        val decrypted = JeelCrypto.decryptPacket(encrypted, pin)
        assertNotNull(decrypted)
        assertEquals("KEY_EVENT", decrypted?.type)
        assertEquals("ENTER", decrypted?.keyCode)
        assertEquals(listOf("CTRL", "SHIFT"), decrypted?.modifiers)

        assertNull(JeelCrypto.decryptPacket(encrypted, "000000"))
    }

    @Test
    fun `qr pairing uri roundtrip parses payload cleanly`() {
        val payload = PairingPayload(
            deviceId = "jeel-win01",
            deviceName = "Studio PC",
            category = DeviceCategory.WINDOWS_PC,
            lanIp = "192.168.1.44",
            wsPort = 47891,
            httpPort = 47892,
            pin = "519203",
            relayUrl = "wss://relay.example.com",
            roomId = "ROOM42",
            tlsFingerprint = "ABCD1234",
            supportsEncryption = true
        )
        val uri = JeelCrypto.encodePairingUri(payload)
        val parsed = JeelCrypto.parsePairingPayload(uri)
        assertNotNull(parsed)
        assertEquals(payload.deviceId, parsed?.deviceId)
        assertEquals(payload.deviceName, parsed?.deviceName)
        assertEquals(payload.category, parsed?.category)
        assertEquals(payload.lanIp, parsed?.lanIp)
        assertEquals(payload.wsPort, parsed?.wsPort)
        assertEquals(payload.pin, parsed?.pin)
        assertEquals(payload.relayUrl, parsed?.relayUrl)
        assertEquals(payload.roomId, parsed?.roomId)
    }
}
