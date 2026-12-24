package io.github.nanunic9379.rideplan.widget

import androidx.glance.appwidget.action.ActionCallback
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The widget buttons (#916): Glance makes the callback from its class name with the no-argument constructor. A
 * release build (R8) lost that constructor and "Filled up" did nothing, so both ends are checked here.
 */
class WidgetActionCallbackTest {
    private val callbacks: List<Class<out ActionCallback>> = listOf(FilledUpAction::class.java, UndoFilledUpAction::class.java)

    @Test
    fun everyButtonCallbackHasANoArgumentConstructor() {
        callbacks.forEach { type -> type.getDeclaredConstructor().newInstance() }
    }

    @Test
    fun theReleaseBuildKeepsTheConstructorOfEveryActionCallback() {
        val rules = listOf(File("proguard-rules.pro"), File("androidApp/proguard-rules.pro")).first { it.isFile }.readText()
        val block = Regex("""-keepclassmembers\s+class\s+\*\s+extends\s+androidx\.glance\.appwidget\.action\.ActionCallback\s*\{([^}]*)}""")
            .find(rules)?.groupValues?.get(1)
        assertTrue("proguard-rules.pro must keep <init>() of ActionCallback subclasses", block != null && "<init>()" in block)
    }
}
