package com.example.chat.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.R
import com.example.chat.ui.core.components.auth.ChatyUiTokens
import com.example.chat.ui.kit.ChatyActionButton
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Holds the system launch screen's picture while the saved session is read, so a person sees one mark from tap to
 * first screen. The mark, its size and both colours come from the resources the launch window uses. There is no
 * animation and no minimum time: [onRoute] runs as soon as [routeToHome] answers.
 */
@Composable
fun SplashScreen(routeToHome: suspend () -> Boolean, onRoute: (Boolean) -> Unit) {
    var retryAttempt by remember { mutableIntStateOf(0) }
    var storageError by remember { mutableStateOf(false) }

    LaunchedEffect(retryAttempt) {
        storageError = false
        // A failed or slow read is not a signed-out session. Keep the stores and let the owner retry.
        val route = try {
            withTimeoutOrNull(20_000L) { routeToHome() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (route == null) storageError = true else onRoute(route)
    }

    if (storageError) StorageErrorPage(onRetry = { storageError = false; retryAttempt++ }) else LaunchMark()
}

@Composable
private fun LaunchMark() {
    val view = LocalView.current
    // The launch window centres its icon on the whole window. This box can sit below the status bar, so make up the difference.
    var shift by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.fillMaxSize().background(colorResource(R.color.chaty_launch_background)).onGloballyPositioned { box ->
            shift = view.rootView.height / 2f - (box.positionInWindow().y + box.size.height / 2f)
        },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.chaty_launch_mark), contentDescription = "Chaty",
            modifier = Modifier.requiredSize(288.dp).graphicsLayer { translationY = shift },
        )
    }
}

@Composable
private fun StorageErrorPage(onRetry: () -> Unit) {
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize().background(colors.background).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(stringResource(R.string.startup_secure_storage_error), color = colors.foreground, fontSize = ChatyUiTokens.text16,
                lineHeight = 23.sp, textAlign = TextAlign.Center)
            ChatyActionButton(onClick = onRetry, label = stringResource(R.string.startup_retry))
        }
    }
}
