package com.hamja.applocker

import com.hamja.applocker.data.PinCrypto
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinCryptoTest {

    @Test
    fun pinFormatValidation_accepts4To6DigitsOnly() {
        assertTrue(PinCrypto.isValidPinFormat("1234"))
        assertTrue(PinCrypto.isValidPinFormat("123456"))
        assertFalse(PinCrypto.isValidPinFormat("123"))
        assertFalse(PinCrypto.isValidPinFormat("1234567"))
        assertFalse(PinCrypto.isValidPinFormat("12a4"))
    }

    @Test
    fun verifyPin_succeedsForMatchingPinAndFailsOtherwise() {
        val salt = PinCrypto.generateSalt()
        val hash = PinCrypto.hashPin("4829", salt)

        assertTrue(PinCrypto.verifyPin("4829", salt, hash))
        assertFalse(PinCrypto.verifyPin("0000", salt, hash))
        assertFalse(PinCrypto.verifyPin("48290", salt, hash))
    }
}
