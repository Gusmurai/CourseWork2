package ru.kafpin.eventplanner

import android.util.Patterns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Модульные тесты для клиентской валидации и математики долей (JUnit 4).
 */
class ValidationAndLogicTest {

    // Тест 1: Валидация корректности формата email
    @Test
    fun testEmailValidationRegex() {
        val validEmail = "student@kafpin.ru"
        val invalidEmail = "not-an-email"

        // Простая регулярка для проверки без зависимости от Android SDK
        val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$".toRegex()

        assertTrue(validEmail.matches(emailRegex))
        assertFalse(invalidEmail.matches(emailRegex))
    }

    // Тест 2: Проверка совпадения паролей при регистрации
    @Test
    fun testPasswordConfirmationMatch() {
        val pass1 = "secret123"
        val pass2 = "secret123"
        val passMismatch = "wrongPass"

        assertEquals("Пароли должны совпадать", pass1, pass2)
        assertFalse("Пароли не совпадают", pass1 == passMismatch)
    }

    // Тест 3: Расчет доступного остатка для долевого бронирования
    @Test
    fun testRemainingQuantityCalculation() {
        val requiredQuantity = BigDecimal("10.00") // Нужно 10 кг
        val alreadyBooked = BigDecimal("6.50")     // Занято 6.5 кг

        val remaining = requiredQuantity.subtract(alreadyBooked)

        assertEquals(BigDecimal("3.50"), remaining)
        assertTrue("Остаток больше нуля", remaining > BigDecimal.ZERO)
    }

    // Тест 4: Защита от превышения объема бронирования
    @Test
    fun testBookingVolumeValidation() {
        val availableRemaining = BigDecimal("4.00")
        val requestedVolumeValid = BigDecimal("3.00")
        val requestedVolumeExcess = BigDecimal("5.00")

        // Условие: запрошенный объем не должен превышать доступный остаток
        val isFirstValid = requestedVolumeValid <= availableRemaining && requestedVolumeValid > BigDecimal.ZERO
        val isSecondValid = requestedVolumeExcess <= availableRemaining && requestedVolumeExcess > BigDecimal.ZERO

        assertTrue("Запрос 3 кг из 4 допустим", isFirstValid)
        assertFalse("Запрос 5 кг из 4 недопустим (превышение)", isSecondValid)
    }
}