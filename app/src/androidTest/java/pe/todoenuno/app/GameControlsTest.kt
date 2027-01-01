package pe.todoenuno.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pe.todoenuno.design.Ph
import pe.todoenuno.games.HoldButton
import pe.todoenuno.games.TapButton

@RunWith(AndroidJUnit4::class)
class GameControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actsOnTouchDownOnlyOnce() {
        val count = AtomicInteger()
        compose.setContent { MaterialTheme { TapButton(Ph.arrowUp, "Saltar", true, Modifier.testTag("control")) { count.incrementAndGet() } } }
        compose.onNodeWithTag("control").performTouchInput { down(center) }
        compose.runOnIdle { assertEquals(1, count.get()) }
        compose.onNodeWithTag("control").performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, count.get()) }
        compose.onNodeWithTag("control").performClick()
        compose.runOnIdle { assertEquals(2, count.get()) }
    }

    @Test fun holdingRepeatsAndReleasingStops() {
        val count = AtomicInteger()
        compose.setContent { MaterialTheme { TapButton(Ph.arrowUp, "Disparar", true, Modifier.testTag("control"), repeat = 80) { count.incrementAndGet() } } }
        compose.onNodeWithTag("control").performTouchInput { down(center) }
        compose.waitUntil(2000) { count.get() >= 3 }
        compose.onNodeWithTag("control").performTouchInput { up() }
        val released = compose.runOnIdle { count.get() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(released, count.get()) }
    }

    /** Al pausar con el dedo puesto, el mando no puede quedarse «pegado». */
    @Test fun disablingReleasesAHeldControl() {
        var held = false
        var enabled by mutableStateOf(true)
        compose.setContent { MaterialTheme { HoldButton(Ph.arrowRight, "Derecha", enabled, Modifier.testTag("control")) { held = it } } }
        compose.onNodeWithTag("control").performTouchInput { down(center) }
        compose.runOnIdle { assertEquals(true, held); enabled = false }
        compose.runOnIdle { assertEquals(false, held) }
        compose.onNodeWithTag("control").assertIsNotEnabled()
    }

    @Test fun twoControlsCanBeHeldTogether() {
        var moving = false
        var firing = false
        compose.setContent {
            MaterialTheme {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HoldButton(Ph.arrowLeft, "Mover", true, Modifier.testTag("move")) { moving = it }
                    HoldButton(Ph.bomb, "Fuego", true, Modifier.testTag("fire")) { firing = it }
                }
            }
        }
        val left = compose.onNodeWithTag("move").fetchSemanticsNode().boundsInRoot.center
        val right = compose.onNodeWithTag("fire").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { down(0, left); down(1, right) }
        compose.runOnIdle { assertEquals(true to true, moving to firing) }
        compose.onRoot().performTouchInput { up(0) }
        compose.runOnIdle { assertEquals(false to true, moving to firing) }
        compose.onRoot().performTouchInput { up(1) }
    }
}
