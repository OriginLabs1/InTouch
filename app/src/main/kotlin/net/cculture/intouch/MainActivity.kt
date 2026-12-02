package net.cculture.intouch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.cculture.intouch.ui.AppRoot
import net.cculture.intouch.ui.theme.InTouchTheme

class MainActivity : ComponentActivity() {

    private val controller: InTouchController get() = (application as InTouchApp).controller
    private var externalCode by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        externalCode = intent?.dataString

        setContent {
            InTouchTheme(darkTheme = true) {
                AppRoot(
                    controller = controller,
                    externalCode = externalCode,
                    onExternalCodeHandled = { externalCode = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let { externalCode = it }
        openFromNotification(intent)
    }

    override fun onStart() {
        super.onStart()
        controller.setUiVisible(true)
        controller.resume()
        if (controller.identity != null) {
            // A foreground service keeps the encrypted endpoint open when the screen
            // is off. Started here, from a visible activity, so Android's background
            // start limits do not apply.
            InTouchService.start(this)
            requestNotificationPermission()
        }
        openFromNotification(intent)
    }

    override fun onStop() {
        controller.setUiVisible(false)
        super.onStop()
    }

    private fun openFromNotification(intent: Intent?) {
        val peerId = intent?.getStringExtra(EXTRA_PEER) ?: return
        if (controller.identity == null) return
        controller.go(Route.Chat(peerId))
        intent.removeExtra(EXTRA_PEER)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_PEER = "net.cculture.intouch.extra.PEER"
        private const val REQUEST_NOTIFICATIONS = 7
    }
}
