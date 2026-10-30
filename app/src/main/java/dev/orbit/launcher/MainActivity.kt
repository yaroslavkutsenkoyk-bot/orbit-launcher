package dev.orbit.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.orbit.launcher.search.SearchViewModel
import dev.orbit.launcher.ui.LauncherScreen
import dev.orbit.launcher.ui.OrbitTheme
import kotlinx.coroutines.flow.MutableSharedFlow

/** The home screen. Everything else lives in Compose (see ui/LauncherScreen.kt). */
class MainActivity : ComponentActivity() {

    private val vm: SearchViewModel by viewModels()
    private val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        // A launcher never closes on Back. Compose's BackHandler (drawer) takes priority over this.
        onBackPressedDispatcher.addCallback(this) { }
        setContent {
            OrbitTheme {
                LauncherScreen(vm, homePresses)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home while already home: close the drawer.
        if (Intent.ACTION_MAIN == intent.action && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePresses.tryEmit(Unit)
        }
    }
}
