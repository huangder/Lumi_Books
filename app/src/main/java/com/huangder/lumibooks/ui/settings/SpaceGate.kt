package com.huangder.lumibooks.ui.settings

import java.security.MessageDigest

/** Closed-testing gate for LUMI Space. Only a salted hash of the code is kept here. */
internal object SpaceGate {
    private const val SALT = "lumi-space-gate:"
    private const val DIGEST = "809b493a4d5a760c64f83df832951ce8eb8e3715642aaf2ee76b06846f488e35"

    /** Taps on a changelog version heading that open the code prompt. */
    const val TAPS = 7

    fun matches(code: String): Boolean {
        val bytes = MessageDigest.getInstance("SHA-256").digest((SALT + code.trim()).toByteArray(Charsets.UTF_8))
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(hex.toByteArray(), DIGEST.toByteArray())
    }
}
