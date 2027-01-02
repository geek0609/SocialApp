package net.nosial.socialapp.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.nosial.socialapp.model.SocialAccount
import net.nosial.socialapp.model.SocialBackend
import net.nosial.socialapp.platform.AccountStore
import net.nosial.socialapp.platform.DeviceSession
import net.nosial.socialapp.platform.PickedFile
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.common.PortableFileInspectorHost
import net.nosial.socialapp.ui.common.TextPromptDialog
import net.nosial.socialapp.ui.common.pickFile

@Composable
fun AccessScreen(
    backend: SocialBackend,
    session: DeviceSession,
    initialError: String?,
    openSaved: Boolean = true,
    store: AccountStore? = null,
    preferredSlotId: String? = null,
    startInSignIn: Boolean = false,
    onPickFile: suspend (String, (String) -> Unit) -> PickedFile? = { title, onError -> pickFile(title, onError) },
    onAuthenticated: (SocialAccount, String?) -> Unit,
    onSlotAuthenticated: ((SocialAccount, String?, DeviceSession, String?) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val accent = LocalAppUiSettings.current.accent

    val state = remember(backend, session, store) {
        AccessState(
            backend = backend,
            session = session,
            store = store,
            preferredSlotId = preferredSlotId,
            startInSignIn = startInSignIn,
            initialError = initialError,
            scope = scope,
            onPickFile = onPickFile,
            onAuthenticated = onAuthenticated,
            onSlotAuthenticated = onSlotAuthenticated,
            onToast = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
        )
    }

    LaunchedEffect(initialError) {
        state.error = initialError
    }

    LaunchedEffect(preferredSlotId, store) {
        if (store != null && preferredSlotId != null) {
            val slots = store.listAccounts()
            state.savedSlots = slots
            if (slots.any { it.slotId == preferredSlotId }) {
                state.selectedSlotId = preferredSlotId
            }
        }
    }

    LaunchedEffect(startInSignIn, preferredSlotId, state.hasSavedSession) {
        when {
            startInSignIn -> state.mode = AccessMode.SignIn
            !state.hasSavedSession && state.mode == AccessMode.Unlock -> state.mode = AccessMode.SignIn
            preferredSlotId != null && state.hasSavedSession -> state.mode = AccessMode.Unlock
        }
    }

    LaunchedEffect(state.activeSession, state.selectedSlotId, startInSignIn) {
        if (!startInSignIn && openSaved && state.hasSavedSession && !state.unlockNeedsPassphrase) {
            state.doUnlock()
        }
    }

    LaunchedEffect(state.mode, state.rememberSession) {
        state.probeRegKeychainIfNeeded()
    }

    LaunchedEffect(state.pendingLink) {
        val handle = state.pendingLink ?: return@LaunchedEffect
        state.pollPendingLink(handle)
    }

    DisposableEffect(Unit) {
        onDispose {
            state.question?.answer?.complete(null)
        }
    }

    if (state.restoringBackup) {
        TextPromptDialog(
            title = "Restore backup",
            message = "Choose a .sbbackup to resume an active session or a SocialDesktop .sbxa to sign in with its account key.",
            label = "Backup passphrase",
            minLength = 1,
            confirmLabel = "Choose backup",
            obscure = true,
            busy = state.busy,
            error = state.restoreError,
            onDismiss = { state.restoringBackup = false },
            onConfirm = state::restoreBackup,
        )
    }

    val copyText: (String, String) -> Unit = { value, toast ->
        clipboard.setText(AnnotatedString(value))
        state.onToast(toast)
    }

    Scaffold(
        containerColor = SocialColors.SurfaceBg,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.22f),
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("SocialApp", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Connect to your Socialbox server", color = SocialColors.TextMuted, fontSize = 14.sp)
                Spacer(Modifier.height(22.dp))

                val modes = buildList {
                    if (state.hasSavedSession) add(AccessMode.Unlock to if (state.unlockNeedsPassphrase) "Unlock" else "Saved")
                    add(AccessMode.SignIn to "Sign in")
                    add(AccessMode.LinkDevice to "Link")
                    add(AccessMode.Register to "Create account")
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { idx, (m, label) ->
                        SegmentedButton(
                            selected = state.mode == m,
                            onClick = {
                                if (!state.busy) {
                                    state.mode = m
                                    state.error = null
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                            icon = {},
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Card(
                    colors = CardDefaults.cardColors(containerColor = SocialColors.CardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (state.mode) {
                            AccessMode.Unlock -> AccessUnlockContent(state)
                            AccessMode.SignIn -> AccessSignInContent(state)
                            AccessMode.Register -> AccessRegisterContent(state, copyText)
                            AccessMode.LinkDevice -> AccessLinkContent(state, copyText)
                        }

                        if (!state.error.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SocialColors.Danger.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.error!!,
                                    color = SocialColors.Danger,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = state::pickPortableFile) {
                        Icon(Icons.Outlined.Description, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Inspect Socialbox file")
                    }
                    TextButton(onClick = { state.showAdvanced = !state.showAdvanced }) {
                        Icon(Icons.Outlined.Dns, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.showAdvanced) "Hide DNS" else "DNS overrides")
                    }
                }

                if (state.showAdvanced) {
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = state.customDnsServer,
                            onValueChange = { state.customDnsServer = it },
                            label = { Text("Custom DNS server (optional)") },
                            placeholder = { Text("1.1.1.1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = state.dnsMocksPath,
                            onValueChange = { state.dnsMocksPath = it },
                            label = { Text("Test DNS overrides file (optional)") },
                            placeholder = { Text("/path/to/dns-mocks.txt") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    state.question?.let { pending ->
        key(pending) { QuestionDialog(pending) }
    }

    PortableFileInspectorHost(
        pendingBytes = state.inspectBytes,
        account = null,
        backend = backend,
        onDone = { state.inspectBytes = null },
    )
}
