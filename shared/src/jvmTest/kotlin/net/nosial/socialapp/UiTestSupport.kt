package net.nosial.socialapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.nosial.socialapp.model.BoardPost
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.theme.SocialAppTheme
import net.nosial.socialapp.ui.auth.AccessScreen
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal fun SemanticsNodeInteraction.assertMasked(length: Int) {
    val config = fetchSemanticsNode().config
    assertTrue(SemanticsProperties.Password in config)
    assertFalse(SemanticsActions.CopyText in config)
    assertFalse(SemanticsActions.CutText in config)
    val layouts = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
    assertEquals("•".repeat(length), layouts.single().layoutInput.text.text)
}

internal fun withSession(block: (DeviceSession) -> Unit) {
    val directory = Files.createTempDirectory("socialapp-test").toFile()
    try {
        block(DeviceSession(directory.path, FakeKeychain(available = false)))
    } finally {
        directory.deleteRecursively()
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showApp(
    session: DeviceSession,
    account: SocialAccount = FakeAccount(),
    tab: Int = 0,
    width: () -> Dp = { 1200.dp },
) {
    setContent {
        Box(modifier = Modifier.size(width(), 800.dp)) {
            SocialAppRoot(
                backend = FakeBackend(),
                initialAccount = account,
                initialTab = tab,
                session = session,
                useCustomFont = false,
            )
        }
    }
    waitForIdle()
}

internal fun post(id: String, title: String, parent: String? = null) = BoardPost(
    id, "!technology@nosial.net", "ashwin@nosial.net", title, "$title text",
    emptyList(), emptyList(), 0, 0, 0, parent, 1_798_500_000_000L,
)

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.register(
    session: DeviceSession,
    backend: FakeBackend,
    onDone: (String?) -> Unit = {},
    fill: () -> Unit = {},
) {
    setContent {
        SocialAppTheme(useCustomFont = false) {
            AccessScreen(backend, session, initialError = null, onAuthenticated = { _, notice -> onDone(notice) })
        }
    }
    onNodeWithText("Create account").performClick()
    onNodeWithText("Address").performTextInput("new@nosial.net")
    fill()
    waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Continue") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithText("Continue").performClick()
    waitForIdle()
}
