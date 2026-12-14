package com.example.librarysync.data

/**
 * Encrypts a UTF-8 Steam password using RSA/ECB/PKCS1Padding (PKCS#1 v1.5)
 * with the hex-encoded modulus and exponent returned by
 * `IAuthenticationService/GetPasswordRSAPublicKey/v1/`, returning Base64.
 */
expect fun encryptSteamPasswordRsaPkcs1(
    password: String,
    modulusHex: String,
    exponentHex: String,
): String
