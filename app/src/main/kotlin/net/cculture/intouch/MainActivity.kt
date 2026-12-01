package net.cculture.intouch

import android.content.Intent
import android.graphics.Color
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

    private lateinit var controller: InTouchController
    private var externalCode by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        controller = InTouchController(applicationContext)
        externalCode = intent?.dataString
        controller.start()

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
    }

    override fun onStart() {
        super.onStart()
        if (::controller.isInitialized) controller.resume()
    }

    override fun onStop() {
        if (::controller.isInitialized) controller.pause()
        super.onStop()
    }

    override fun onDestroy() {
        if (::controller.isInitialized && isFinishing) controller.shutdown()
        super.onDestroy()
    }
}
