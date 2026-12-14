package com.example.librarysync.data

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random

@OptIn(ExperimentalEncodingApi::class)
actual fun encryptSteamPasswordRsaPkcs1(
    password: String,
    modulusHex: String,
    exponentHex: String,
): String {
    val modBytes = hexToUnsignedBytes(modulusHex)
    val expBytes = hexToUnsignedBytes(exponentHex)
    val k = modBytes.size
    val msg = password.encodeToByteArray()
    require(k >= msg.size + 11) { "RSA modulus too short for PKCS#1 v1.5 padding" }

    // PKCS#1 v1.5 Type 2 block: 0x00 || 0x02 || PS (non-zero random, >= 8 bytes) || 0x00 || M
    val block = ByteArray(k)
    block[0] = 0
    block[1] = 2
    val psLen = k - msg.size - 3
    for (i in 0 until psLen) {
        var r = 0
        while (r == 0) {
            r = Random.nextInt(1, 256)
        }
        block[2 + i] = r.toByte()
    }
    block[2 + psLen] = 0
    msg.copyInto(block, destinationOffset = 3 + psLen)

    val encrypted = modPowUnsigned(block, expBytes, modBytes, k)
    return Base64.encode(encrypted)
}

private fun hexToUnsignedBytes(hex: String): ByteArray {
    val clean = hex.trim().let { if (it.length % 2 != 0) "0$it" else it }
    val raw = ByteArray(clean.length / 2) { idx ->
        clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
    val firstNonZero = raw.indexOfFirst { it.toInt() != 0 }
    return if (firstNonZero == -1) byteArrayOf(0) else raw.copyOfRange(firstNonZero, raw.size)
}

private fun modPowUnsigned(base: ByteArray, exp: ByteArray, mod: ByteArray, targetLen: Int): ByteArray {
    var result = byteArrayOf(1)
    var b = modUnsigned(base, mod)
    for (byteVal in exp) {
        val u = byteVal.toInt() and 0xFF
        for (bit in 7 downTo 0) {
            result = modUnsigned(mulUnsigned(result, result), mod)
            if (((u ushr bit) and 1) == 1) {
                result = modUnsigned(mulUnsigned(result, b), mod)
            }
        }
    }
    if (result.size == targetLen) return result
    if (result.size > targetLen) return result.copyOfRange(result.size - targetLen, result.size)
    val padded = ByteArray(targetLen)
    result.copyInto(padded, destinationOffset = targetLen - result.size)
    return padded
}

private fun mulUnsigned(a: ByteArray, b: ByteArray): ByteArray {
    val out = IntArray(a.size + b.size)
    for (i in a.indices.reversed()) {
        val ai = a[i].toInt() and 0xFF
        var carry = 0
        for (j in b.indices.reversed()) {
            val bj = b[j].toInt() and 0xFF
            val sum = out[i + j + 1] + ai * bj + carry
            out[i + j + 1] = sum and 0xFF
            carry = sum ushr 8
        }
        out[i] += carry
    }
    val bytes = ByteArray(out.size) { out[it].toByte() }
    val firstNonZero = bytes.indexOfFirst { it.toInt() != 0 }
    return if (firstNonZero == -1) byteArrayOf(0) else bytes.copyOfRange(firstNonZero, bytes.size)
}

private fun modUnsigned(a: ByteArray, mod: ByteArray): ByteArray {
    var rem = byteArrayOf(0)
    for (byteVal in a) {
        val u = byteVal.toInt() and 0xFF
        for (bit in 7 downTo 0) {
            rem = shiftLeftOnePlusBit(rem, (u ushr bit) and 1)
            if (compareUnsigned(rem, mod) >= 0) {
                rem = subUnsigned(rem, mod)
            }
        }
    }
    return rem
}

private fun shiftLeftOnePlusBit(a: ByteArray, bit: Int): ByteArray {
    val out = ByteArray(a.size + 1)
    var carry = bit
    for (i in a.indices.reversed()) {
        val v = ((a[i].toInt() and 0xFF) shl 1) or carry
        out[i + 1] = (v and 0xFF).toByte()
        carry = (v ushr 8) and 1
    }
    out[0] = carry.toByte()
    val firstNonZero = out.indexOfFirst { it.toInt() != 0 }
    return if (firstNonZero == -1) byteArrayOf(0) else out.copyOfRange(firstNonZero, out.size)
}

private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
    val aStart = a.indexOfFirst { it.toInt() != 0 }.let { if (it == -1) a.size else it }
    val bStart = b.indexOfFirst { it.toInt() != 0 }.let { if (it == -1) b.size else it }
    val aLen = a.size - aStart
    val bLen = b.size - bStart
    if (aLen != bLen) return aLen.compareTo(bLen)
    for (i in 0 until aLen) {
        val av = a[aStart + i].toInt() and 0xFF
        val bv = b[bStart + i].toInt() and 0xFF
        if (av != bv) return av.compareTo(bv)
    }
    return 0
}

private fun subUnsigned(a: ByteArray, b: ByteArray): ByteArray {
    val out = ByteArray(a.size)
    var borrow = 0
    val offset = a.size - b.size
    for (i in a.indices.reversed()) {
        val av = a[i].toInt() and 0xFF
        val bv = if (i - offset >= 0) (b[i - offset].toInt() and 0xFF) else 0
        var diff = av - bv - borrow
        if (diff < 0) {
            diff += 256
            borrow = 1
        } else {
            borrow = 0
        }
        out[i] = diff.toByte()
    }
    val firstNonZero = out.indexOfFirst { it.toInt() != 0 }
    return if (firstNonZero == -1) byteArrayOf(0) else out.copyOfRange(firstNonZero, out.size)
}
