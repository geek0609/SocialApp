package net.nosial.socialapp.ui.boards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.nosial.socialapp.model.SpaceSummary
import net.nosial.socialapp.theme.SocialColors
import net.nosial.socialapp.ui.admin.ReportAbuseDialog
import net.nosial.socialapp.ui.common.Avatar
import net.nosial.socialapp.ui.common.CreateSpaceOptionsDialog
import net.nosial.socialapp.ui.common.SpaceManagementDialog
import net.nosial.socialapp.ui.common.TextPromptDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardDialogs(
    state: BoardsState,
    onToast: (String) -> Unit,
) {
    if (state.showBoardsSheet) {
        ModalBottomSheet(
            onDismissRequest = { state.showBoardsSheet = false },
            containerColor = SocialColors.CardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
            ) {
                Text(
                    "Your boards",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
                for (b in state.followed) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Avatar(b.title, size = 32.dp) },
                        headlineContent = { Text(b.title) },
                        supportingContent = { Text(b.address, color = SocialColors.TextMuted) },
                        modifier = Modifier.clickable {
                            state.showBoardsSheet = false
                            state.openBoard(b)
                        },
                    )
                }
                HorizontalDivider(color = SocialColors.Divider)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Add, null) },
                    headlineContent = { Text("Create a board") },
                    modifier = Modifier.clickable {
                        state.showBoardsSheet = false
                        state.showCreateBoard = true
                    },
                )
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Outlined.Explore, null) },
                    headlineContent = { Text("Discover boards") },
                    modifier = Modifier.clickable {
                        state.showBoardsSheet = false
                        state.activeBoard = null
                        state.activePost = null
                        state.selectFeedTab("Discover")
                    },
                )
            }
        }
    }

    if (state.showCreateBoard) {
        CreateSpaceOptionsDialog(
            title = "Create board",
            handleLabel = "Board handle",
            handleHint = "cycling",
            nameHint = "Cycling",
            onDismiss = { state.showCreateBoard = false },
            onCreate = state::createBoard,
        )
    }

    state.manageBoardAddress?.let { addr ->
        SpaceManagementDialog(
            account = state.account,
            address = addr,
            isGroup = false,
            onDeleted = {
                state.activePost = null
                state.activeBoard = null
                state.loadTimeline()
            },
            onDismiss = { state.manageBoardAddress = null },
            onToast = onToast,
        )
    }

    state.editingPost?.let { target ->
        var editTitle by remember(target) { mutableStateOf(target.title) }
        var editBody by remember(target) { mutableStateOf(target.text) }
        AlertDialog(
            onDismissRequest = { state.editingPost = null },
            title = { Text("Edit post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        editTitle,
                        { editTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        editBody,
                        { editBody = it },
                        label = { Text("Body") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { state.editPost(target, editTitle, editBody) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { state.editingPost = null }) { Text("Cancel") } },
        )
    }

    if (state.showNewPostDialog && state.newPostTarget != null) {
        NewPostDialog(
            initialBoard = state.newPostTarget!!,
            boards = state.followed.ifEmpty { listOf(state.newPostTarget!!) },
            onDismiss = { state.showNewPostDialog = false },
            onSubmit = state::publishPost,
        )
    }

    state.reportPostTarget?.let { target ->
        ReportAbuseDialog(
            targetLabel = "Post by ${target.author} in ${target.board}",
            destinationServer = target.board.substringAfter('@', "home server"),
            evidenceSummary = target.title.ifBlank { target.text.take(100) },
            onDismiss = { state.reportPostTarget = null },
            onSubmit = { reason, note -> state.account.admin.reportBoardItem(target.board, target.id, reason, note) },
            onToast = onToast,
        )
    }

    state.exportPost?.let { post ->
        TextPromptDialog(
            title = "Export post",
            label = "Passphrase (optional)",
            confirmFieldLabel = "Confirm passphrase",
            obscure = true,
            confirmLabel = "Export",
            onDismiss = { state.exportPost = null },
            onConfirm = { pass -> state.exportPost(post, pass) },
        )
    }
}

@Composable
private fun NewPostDialog(
    initialBoard: SpaceSummary,
    boards: List<SpaceSummary>,
    onDismiss: () -> Unit,
    onSubmit: (board: SpaceSummary, title: String, body: String) -> Unit,
) {
    var chosen by remember(initialBoard) { mutableStateOf(initialBoard) }
    var boardMenuOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New post") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (boards.size > 1) {
                    Box {
                        OutlinedButton(onClick = { boardMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Board: ${chosen.title}")
                        }
                        DropdownMenu(expanded = boardMenuOpen, onDismissRequest = { boardMenuOpen = false }) {
                            for (b in boards) {
                                DropdownMenuItem(
                                    text = { Text(b.title) },
                                    onClick = {
                                        chosen = b
                                        boardMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Body (optional)") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty(),
                onClick = { onSubmit(chosen, title.trim(), body.trim()) },
            ) { Text("Post") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
