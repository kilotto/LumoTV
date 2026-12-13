package it.michele.lumo.data.secure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import it.michele.lumo.data.xtream.XtreamCredentials
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Credenziali cifrate con AES-GCM. La chiave resta nell'Android Keystore; il file sta in
 * noBackupFilesDir. Formato: [lunghezza IV][IV][testo cifrato].
 */
class CredentialStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "credentials.bin"))

    fun save(credentials: XtreamCredentials) {
        val plain = buildJsonObject {
            put("server", credentials.server)
            put("username", credentials.username)
            put("password", credentials.password)
        }.toString().toByteArray()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(plain)
        val out = file.startWrite()
        try {
            out.write(cipher.iv.size)
            out.write(cipher.iv)
            out.write(encrypted)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    /** null se non c'è nulla di salvato o se i dati non si possono più decifrare. */
    fun load(): XtreamCredentials? {
        if (!file.baseFile.exists()) return null
        return runCatching {
            val bytes = file.readFully()
            val ivSize = bytes[0].toInt()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 1, ivSize))
            val plain = cipher.doFinal(bytes, 1 + ivSize, bytes.size - 1 - ivSize)
            val json = Json.parseToJsonElement(plain.decodeToString()).jsonObject
            fun field(name: String) = json.getValue(name).jsonPrimitive.content
            XtreamCredentials(field("server"), field("username"), field("password"))
        }.getOrNull()
    }

    fun clear() = file.delete()

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "lumo.credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
