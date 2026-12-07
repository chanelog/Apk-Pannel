package com.xveon.rebuild.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Cadangan .xveonbak: JSON (profil + setelan), opsional dienkripsi AES-GCM dengan kunci PBKDF2-HMAC-SHA256. */
object Backup {
    private const val MAGIC = "XVB1"
    private const val ITER = 100_000

    fun create(profiles: List<Profile>, settings: JSONObject, password: String): ByteArray {
        val arr = JSONArray(); profiles.forEach { arr.put(it.toJson()) }
        val json = JSONObject().put("format", "xveon-rebuild-backup").put("version", 1)
            .put("profiles", arr).put("settings", settings).toString().toByteArray()
        if (password.isEmpty()) return json
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(pbkdf2(password.toByteArray(), salt), "AES"), GCMParameterSpec(128, iv))
        return MAGIC.toByteArray() + salt + iv + c.doFinal(json)
    }

    fun isEncrypted(b: ByteArray) = b.size > 4 + 16 + 12 && String(b, 0, 4) == MAGIC

    fun open(b: ByteArray, password: String): JSONObject {
        val json = if (isEncrypted(b)) {
            require(password.isNotEmpty()) { "Password diperlukan" }
            val salt = b.copyOfRange(4, 20); val iv = b.copyOfRange(20, 32); val ct = b.copyOfRange(32, b.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(pbkdf2(password.toByteArray(), salt), "AES"), GCMParameterSpec(128, iv))
            String(c.doFinal(ct))
        } else String(b)
        return JSONObject(json)
    }

    private fun pbkdf2(pw: ByteArray, salt: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(pw, "HmacSHA256"))
        mac.update(salt); mac.update(byteArrayOf(0, 0, 0, 1))
        var u = mac.doFinal()
        val t = u.copyOf()
        repeat(ITER - 1) {
            u = mac.doFinal(u)
            for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
        }
        return t
    }
}
