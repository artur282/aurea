package com.artur282.audilibros.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artur282.audilibros.ui.theme.AudilibrosTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato del primer arranque: la bienvenida enseña las tres promesas, el
 * segundo paso es el permiso de notificaciones y «Empezar a escuchar» completa
 * el flujo (el flag lo persiste quien monta la pantalla).
 */
@RunWith(AndroidJUnit4::class)
class PantallaPrimerArranqueTest {

    @get:Rule
    val compose = createComposeRule()

    private var completado = false

    @Before
    fun montar() {
        compose.setContent {
            AudilibrosTheme {
                PantallaPrimerArranque(onCompletar = { completado = true })
            }
        }
    }

    @Test
    fun laBienvenidaEnseñaLasTresPromesas() {
        compose.onNodeWithText("Tus libros, ahora con voz propia").assertIsDisplayed()
        compose.onNodeWithText("Síntesis local").assertIsDisplayed()
        compose.onNodeWithText("Lectura sincronizada").assertIsDisplayed()
        compose.onNodeWithText("Procesamiento en segundo plano").assertIsDisplayed()
    }

    @Test
    fun elSegundoPasoSellaElPrimerArranque() {
        compose.onNodeWithText("Continuar").performClick()

        compose.onNodeWithText("Permitir notificaciones").assertIsDisplayed()
        compose.onNodeWithTag(TAG_EMPEZAR).performScrollTo().performClick()

        assertTrue(completado)
    }
}
