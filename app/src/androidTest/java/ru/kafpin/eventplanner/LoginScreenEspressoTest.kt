package ru.kafpin.eventplanner

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Автоматизированный UI-тест экрана входа с использованием Espresso.
 */
@RunWith(AndroidJUnit4::class)
class LoginScreenEspressoTest {

    @Test
    fun testLoginFieldsAndButtonsVisible() {
        // Запуск активности
        ActivityScenario.launch(MainActivity::class.java)

        // Проверка: отображаются ли заголовок, поле почты, пароля и кнопка входа
        onView(withText(R.string.auth_sign_in)).check(matches(isDisplayed()))
        onView(withId(R.id.tilEmail)).check(matches(isDisplayed()))
        onView(withId(R.id.tilPassword)).check(matches(isDisplayed()))
        onView(withId(R.id.btnLogin)).check(matches(isDisplayed()))
    }

    @Test
    fun testTypingCredentialsIntoFields() {
        ActivityScenario.launch(MainActivity::class.java)

        // Ввод тестового email
        onView(withId(R.id.etEmail))
            .perform(typeText("test@kafpin.ru"), closeSoftKeyboard())

        // Ввод пароля
        onView(withId(R.id.etPassword))
            .perform(typeText("secret123"), closeSoftKeyboard())

        // Проверка, что текст реально введен в поля
        onView(withId(R.id.etEmail)).check(matches(withText("test@kafpin.ru")))
        onView(withId(R.id.etPassword)).check(matches(withText("secret123")))
    }
}
