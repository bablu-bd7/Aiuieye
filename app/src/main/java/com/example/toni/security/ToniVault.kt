// Adapted from fazakis/magicphone (commit a3a0293)
// Copyright 2026 Nikos Fazakis. SPDX-License-Identifier: MIT OR Apache-2.0
package com.example.toni.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM secret vault with atomic file writes
 * and AAD binding. Used by TONI to store API keys and GitHub tokens without ever
 * hardcoding them or writing plaintext credentials to disk or logs.
 */
class ToniVault(context: Context) {
    private val root = File(context.filesDir, "toni_vault").apply { mkdirs() }
    private val alias = "toni_vault_master_key_v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(
                    KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
            }
            .generateKey()
    }

    private fun file(name: String): AtomicFile {
        require(name.matches(Regex("[a-z0-9_-]{1,80}"))) { "Invalid vault key name" }
        return AtomicFile(File(root, "$name.enc"))
    }

    @Synchronized
    fun read(name: String): String? {
        val f = file(name)
        if (!f.baseFile.exists() && !File(f.baseFile.path + ".bak").exists()) return null
        val b = f.readFully()
        require(b.size in 29..(MAX_SECRET_BYTES + 29) && b[0] == 1.toByte())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b.copyOfRange(1, 13)))
        cipher.updateAAD(name.toByteArray())
        return cipher.doFinal(b.copyOfRange(13, b.size)).decodeToString()
    }

    @Synchronized
    fun write(name: String, value: String) {
        val bytes = value.toByteArray()
        require(bytes.size <= MAX_SECRET_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(name.toByteArray())
        val payload = byteArrayOf(1) + cipher.iv + cipher.doFinal(bytes)
        val f = file(name)
        val out = f.startWrite()
        try {
            out.write(payload)
            f.finishWrite(out)
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    @Synchronized
    fun delete(name: String) {
        file(name).delete()
    }

    @Synchronized
    fun exists(name: String): Boolean {
        val f = file(name)
        return f.baseFile.exists() || File(f.baseFile.path + ".bak").exists()
    }

    private companion object {
        const val MAX_SECRET_BYTES = 4 * 1024 * 1024
    }
}
