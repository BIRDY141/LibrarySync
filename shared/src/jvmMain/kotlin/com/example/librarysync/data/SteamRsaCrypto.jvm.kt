package com.example.librarysync.data

import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher

actual fun encryptSteamPasswordRsaPkcs1(
    password: String,
    modulusHex: String,
    exponentHex: String,
): String {
    val modulus = BigInteger(modulusHex, 16)
    val exponent = BigInteger(exponentHex, 16)
    val keySpec = RSAPublicKeySpec(modulus, exponent)
    val publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, publicKey)
    val encryptedBytes = cipher.doFinal(password.encodeToByteArray())
    return Base64.getEncoder().encodeToString(encryptedBytes)
}
