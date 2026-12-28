package com.corewatch.companion

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.children
import androidx.lifecycle.ViewModelProvider
import com.corewatch.companion.data.Backup
import com.corewatch.companion.insights.CheckRun
import com.corewatch.companion.insights.CheckStep
import com.corewatch.companion.insights.FullCheck
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Draws pages of the app into pictures, on the computer and without a phone. Only part of the tests with `-Pscreens`:
 *
 *     gradlew testDevUnitTest -Pscreens --tests '*Screens*'
 *
 * Environment: CORE_HEALTH_BACKUP = a backup file with the data to show, CORE_HEALTH_SCREENS = the folder for the pictures,
 * CORE_HEALTH_PAGES = the pages, like "today energy trends:SLEEP" ("dark" and "light" switch the theme on the way, "tap=My_Watch"
 * presses something, "shot=name" draws what is there then, and "check=MEASURING" shows a full check at that step).
 * The window is as wide as a phone and very tall, so a page is seen as a whole.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w360dp-h3000dp-xhdpi")
class Screens {
    private val looper = shadowOf(Looper.getMainLooper())

    /** Lets the app work until [done], at most [seconds]. */
    private fun wait(what: String, seconds: Int = 60, done: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!done()) {
            check(System.nanoTime() < end) { "$what took too long" }
            looper.idleFor(Duration.ofMillis(20))
            Thread.sleep(10)
        }
    }

    /** Presses the button, row or tab with this text, or else the first whose text begins with it. */
    private fun tap(root: View, text: String) {
        fun roots(v: View): List<RootForTest> = listOfNotNull(v as? RootForTest) + (v as? ViewGroup)?.children?.flatMap { roots(it) }?.toList().orEmpty()
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val nodes = roots(root).flatMap { all(it.semanticsOwner.rootSemanticsNode) }.filter { SemanticsActions.OnClick in it.config }
        fun find(fits: (String) -> Boolean) = nodes.firstOrNull { n -> (n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()).any(fits) }
        val node = find { it == text } ?: find { it.startsWith(text) }
        checkNotNull(node) { "There is nothing to tap with the text \"$text\"" }.config[SemanticsActions.OnClick].action!!.invoke()
    }

    @Test fun draw() {
        val backup = File(System.getenv("CORE_HEALTH_BACKUP") ?: return)
        val folder = File(System.getenv("CORE_HEALTH_SCREENS") ?: return).apply { mkdirs() }
        val pages = System.getenv("CORE_HEALTH_PAGES").orEmpty().ifBlank { "today" }.split(' ')
        // What the app writes into the system log goes next to the pictures.
        java.io.PrintStream(File(folder, "log.txt")).let { org.robolectric.shadows.ShadowLog.stream = it }
        val hub = (RuntimeEnvironment.getApplication() as CoreWatchApp).hub
        wait("Loading") { hub.logs.data.value.loaded }
        var ready = false
        hub.scope.launch { hub.restore(backup.inputStream().use { Backup.read(it) }, settings = true); ready = true }
        wait("Restoring") { ready }
        android.util.Log.i("Screens", "After the restore: " + hub.repo.data.value.all.groupingBy { it.type }.eachCount())
        wait("Working out the numbers") { hub.insights.value?.days.orEmpty().size > 5 }

        val controller = Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra(MainActivity.EXTRA_PAGE, "today")).setup()
        val activity = controller.get()
        val vm = ViewModelProvider(activity)[AppViewModel::class.java]
        var theme = ""
        pages.forEach { page ->
            if (page == "dark" || page == "light") { vm.themeMode.value = if (page == "dark") 2 else 1; theme = if (page == "dark") "-dark" else ""; return@forEach }
            val view = activity.window.decorView
            if (page.startsWith("check=")) System.currentTimeMillis().let { hub.fullCheck.value = CheckRun(it - 95_000, CheckStep.valueOf(page.removePrefix("check=")), FullCheck.next(it), it) }
            else if (page.startsWith("tap=")) tap(view, page.removePrefix("tap=").replace('_', ' '))
            else if (!page.startsWith("shot=")) controller.newIntent(Intent().putExtra(MainActivity.EXTRA_PAGE, page))
            repeat(16) { looper.idleFor(Duration.ofMillis(60)); Thread.sleep(6) }
            if (page.startsWith("tap=") || page.startsWith("check=")) return@forEach
            val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(picture))
            File(folder, page.removePrefix("shot=").replace(':', '-') + theme + ".png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            picture.recycle()
        }
    }
}
