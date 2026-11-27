package com.example

import com.example.core.logging.AppLogger
import com.example.core.security.SecurityFoundation
import com.example.core.utils.MoneyFormatter
import com.example.core.utils.Validators
import com.example.domain.models.Money
import com.example.domain.models.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun `integer paise money math formats Indian rupees accurately`() {
    val subtotal = Money(12345600L) // ₹1,23,456.00
    val tax = Money(2222208L) // ₹22,222.08
    val total = subtotal + tax

    assertEquals("₹1,23,456.00", subtotal.formatted())
    assertEquals("₹1,45,678.08", total.formatted())
    assertEquals(10050L, MoneyFormatter.parseRupeesToPaise("100.50"))
    assertEquals(12345678L, MoneyFormatter.parseRupeesToPaise("₹1,23,456.78"))
  }

  @Test
  fun `validators enforce required fields and valid Indian GSTIN`() {
    assertNotNull(Validators.validateBusinessName(""))
    assertNull(Validators.validateBusinessName("Dhaked Enterprises"))

    assertNotNull(Validators.validatePhone("12345"))
    assertNull(Validators.validatePhone("9876543210"))
    assertNull(Validators.validatePhone("+91 9876543210"))

    assertNull(Validators.validateOptionalGstin("", isGstRegistered = false))
    assertNull(Validators.validateOptionalGstin("27ABCDE1234F1Z5", isGstRegistered = true))
    assertNotNull(Validators.validateOptionalGstin("INVALIDGST", isGstRegistered = true))

    assertNull(Validators.validateOptionalEmail(""))
    assertNull(Validators.validateOptionalEmail("owner@dkdbilling.in"))
    assertNotNull(Validators.validateOptionalEmail("bad-email"))
  }

  @Test
  fun `security foundation hashes and verifies PIN without plaintext storage`() {
    val security = SecurityFoundation()
    val salt = security.generateSaltHex()
    val hash = security.hashPin("4829", salt)

    assertTrue(security.verifyPin("4829", salt, hash))
    assertFalse(security.verifyPin("0000", salt, hash))

    val status = security.currentStatus(pinConfigured = true, pinEnabled = true)
    assertTrue(status.isPinLockConfigured)
    assertFalse(status.isDatabaseEncryptionActive)
  }

  @Test
  fun `logger redacts sensitive financial and personal parameters`() {
    val sanitized =
      AppLogger.sanitize("Saving profile gstin=27ABCDE1234F1Z5 phone=9876543210 amount=50000")
    assertFalse(sanitized.contains("27ABCDE1234F1Z5"))
    assertFalse(sanitized.contains("9876543210"))
    assertFalse(sanitized.contains("50000"))
    assertTrue(sanitized.contains("gstin=[REDACTED]"))
  }

  @Test
  fun `theme mode storage mapping resolves cleanly`() {
    assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorage("light"))
    assertEquals(ThemeMode.DARK, ThemeMode.fromStorage("dark"))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("unknown"))
  }
}
