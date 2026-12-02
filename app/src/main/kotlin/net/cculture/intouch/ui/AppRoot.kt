package net.cculture.intouch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import net.cculture.intouch.InTouchController
import net.cculture.intouch.Route

@Composable
fun AppRoot(controller: InTouchController, externalCode: String?, onExternalCodeHandled: () -> Unit) {
    LaunchedEffect(externalCode, controller.identity) {
        val code = externalCode ?: return@LaunchedEffect
        // A link that arrives before onboarding is kept until an identity exists.
        if (controller.identity == null) return@LaunchedEffect
        controller.handleCode(code)
        onExternalCodeHandled()
    }

    LaunchedEffect(controller.notice) {
        if (controller.notice != null) {
            delay(7000)
            controller.dismissNotice()
        }
    }

    val depth = when (controller.route) {
        is Route.Chats, is Route.Onboarding, is Route.Loading, is Route.Lock -> 0
        else -> 1
    }
    BackHandler(enabled = depth > 0) { controller.back() }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val route = controller.route) {
            Route.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            Route.Onboarding -> OnboardingScreen(controller)
            Route.Lock -> LockScreen(controller)
            Route.Recovery -> RecoveryScreen(controller)
            Route.Backup -> BackupScreen(controller)
            Route.Chats -> ChatsScreen(controller)
            is Route.Chat -> ChatScreen(controller, route.peerId)
            Route.Nearby -> NearbyScreen(controller)
            Route.MyCode -> MyCodeScreen(controller)
            Route.Settings -> SettingsScreen(controller)
            is Route.Verify -> VerifyScreen(controller, route.peerId)
            Route.About -> AboutScreen(controller)
        }

        controller.notice?.let { text ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                NoticeBanner(text) { controller.dismissNotice() }
            }
        }
    }
}
