package com.jk.sofasiren.core.security

/** Encrypts small secrets for storage. Each platform backs it with its own secure key store. */
interface SecretCipher {
    fun encrypt(plain: String): String

    /** Returns null if [encoded] cannot be decrypted, for example when the key no longer exists. */
    fun decrypt(encoded: String): String?
}
