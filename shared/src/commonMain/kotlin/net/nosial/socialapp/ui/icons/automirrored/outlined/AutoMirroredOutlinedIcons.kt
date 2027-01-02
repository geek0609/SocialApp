// Material Design Icons subset (Apache-2.0; see LICENSES/Apache-2.0.txt).
package net.nosial.socialapp.ui.icons.automirrored.outlined

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private var cachedArticle: ImageVector? = null

val Icons.AutoMirrored.Outlined.Article: ImageVector
    get() = cachedArticle ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Article",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 5f)
            verticalLineToRelative(14f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineTo(19f)
            moveTo(19f, 3f)
            horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(5f)
            curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
            lineTo(19f, 3f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(14f, 17f)
            horizontalLineTo(7f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(7f)
            verticalLineTo(17f)
            close()
            moveTo(17f, 13f)
            horizontalLineTo(7f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(10f)
            verticalLineTo(13f)
            close()
            moveTo(17f, 9f)
            horizontalLineTo(7f)
            verticalLineTo(7f)
            horizontalLineToRelative(10f)
            verticalLineTo(9f)
            close()
        }
    }.build().also { cachedArticle = it }

private var cachedDriveFileMove: ImageVector? = null

val Icons.AutoMirrored.Outlined.DriveFileMove: ImageVector
    get() = cachedDriveFileMove ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.DriveFileMove",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 6f)
            horizontalLineToRelative(-8f)
            lineToRelative(-2f, -2f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            close()
            moveTo(20f, 18f)
            horizontalLineTo(4f)
            verticalLineTo(6f)
            horizontalLineToRelative(5.17f)
            lineToRelative(1.41f, 1.41f)
            lineTo(11.17f, 8f)
            horizontalLineTo(20f)
            verticalLineTo(18f)
            close()
            moveTo(12.16f, 12f)
            horizontalLineTo(8f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4.16f)
            lineToRelative(-1.59f, 1.59f)
            lineTo(11.99f, 17f)
            lineTo(16f, 13.01f)
            lineTo(11.99f, 9f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(12.16f, 12f)
            close()
        }
    }.build().also { cachedDriveFileMove = it }

private var cachedForward: ImageVector? = null

val Icons.AutoMirrored.Outlined.Forward: ImageVector
    get() = cachedForward ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Forward",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(14f, 8.83f)
            lineTo(17.17f, 12f)
            lineTo(14f, 15.17f)
            verticalLineTo(14f)
            horizontalLineTo(6f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(8f)
            verticalLineTo(8.83f)
            moveTo(12f, 4f)
            verticalLineToRelative(4f)
            horizontalLineTo(4f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(4f)
            lineToRelative(8f, -8f)
            lineToRelative(-8f, -8f)
            close()
        }
    }.build().also { cachedForward = it }

private var cachedInsertDriveFile: ImageVector? = null

val Icons.AutoMirrored.Outlined.InsertDriveFile: ImageVector
    get() = cachedInsertDriveFile ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.InsertDriveFile",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(14f, 2f)
            horizontalLineTo(6f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(4f, 20f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 1.99f, 2f)
            horizontalLineTo(18f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            lineToRelative(-6f, -6f)
            close()
            moveTo(6f, 20f)
            verticalLineTo(4f)
            horizontalLineToRelative(7f)
            verticalLineToRelative(5f)
            horizontalLineToRelative(5f)
            verticalLineToRelative(11f)
            horizontalLineTo(6f)
            close()
        }
    }.build().also { cachedInsertDriveFile = it }

private var cachedLabel: ImageVector? = null

val Icons.AutoMirrored.Outlined.Label: ImageVector
    get() = cachedLabel ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Label",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(17.63f, 5.84f)
            curveTo(17.27f, 5.33f, 16.67f, 5f, 16f, 5f)
            lineTo(5f, 5.01f)
            curveTo(3.9f, 5.01f, 3f, 5.9f, 3f, 7f)
            verticalLineToRelative(10f)
            curveToRelative(0f, 1.1f, 0.9f, 1.99f, 2f, 1.99f)
            lineTo(16f, 19f)
            curveToRelative(0.67f, 0f, 1.27f, -0.33f, 1.63f, -0.84f)
            lineTo(22f, 12f)
            lineToRelative(-4.37f, -6.16f)
            close()
            moveTo(16f, 17f)
            horizontalLineTo(5f)
            verticalLineTo(7f)
            horizontalLineToRelative(11f)
            lineToRelative(3.55f, 5f)
            lineTo(16f, 17f)
            close()
        }
    }.build().also { cachedLabel = it }

private var cachedLogout: ImageVector? = null

val Icons.AutoMirrored.Outlined.Logout: ImageVector
    get() = cachedLogout ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Logout",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(17f, 8f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(17.17f, 11f)
            horizontalLineTo(9f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(8.17f)
            lineToRelative(-1.58f, 1.58f)
            lineTo(17f, 16f)
            lineToRelative(4f, -4f)
            lineTo(17f, 8f)
            close()
            moveTo(5f, 5f)
            horizontalLineToRelative(7f)
            verticalLineTo(3f)
            horizontalLineTo(5f)
            curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(7f)
            verticalLineToRelative(-2f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            close()
        }
    }.build().also { cachedLogout = it }

private var cachedNotes: ImageVector? = null

val Icons.AutoMirrored.Outlined.Notes: ImageVector
    get() = cachedNotes ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Notes",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(21f, 11.01f)
            lineTo(3f, 11f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(18f)
            close()
            moveTo(3f, 16f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(2f)
            horizontalLineTo(3f)
            close()
            moveTo(21f, 6f)
            horizontalLineTo(3f)
            verticalLineToRelative(2.01f)
            lineTo(21f, 8f)
            close()
        }
    }.build().also { cachedNotes = it }

private var cachedReply: ImageVector? = null

val Icons.AutoMirrored.Outlined.Reply: ImageVector
    get() = cachedReply ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Reply",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(10f, 9f)
            verticalLineTo(5f)
            lineToRelative(-7f, 7f)
            lineToRelative(7f, 7f)
            verticalLineToRelative(-4.1f)
            curveToRelative(5f, 0f, 8.5f, 1.6f, 11f, 5.1f)
            curveToRelative(-1f, -5f, -4f, -10f, -11f, -11f)
            close()
        }
    }.build().also { cachedReply = it }

private var cachedReplyAll: ImageVector? = null

val Icons.AutoMirrored.Outlined.ReplyAll: ImageVector
    get() = cachedReplyAll ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.ReplyAll",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(7f, 8f)
            lineTo(7f, 5f)
            lineToRelative(-7f, 7f)
            lineToRelative(7f, 7f)
            verticalLineToRelative(-3f)
            lineToRelative(-4f, -4f)
            lineToRelative(4f, -4f)
            close()
            moveTo(13f, 9f)
            lineTo(13f, 5f)
            lineToRelative(-7f, 7f)
            lineToRelative(7f, 7f)
            verticalLineToRelative(-4.1f)
            curveToRelative(5f, 0f, 8.5f, 1.6f, 11f, 5.1f)
            curveToRelative(-1f, -5f, -4f, -10f, -11f, -11f)
            close()
        }
    }.build().also { cachedReplyAll = it }

private var cachedShortcut: ImageVector? = null

val Icons.AutoMirrored.Outlined.Shortcut: ImageVector
    get() = cachedShortcut ?: ImageVector.Builder(
        name = "AutoMirrored.Outlined.Shortcut",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = true,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(15f, 5f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(15f, 7.83f)
            lineTo(17.17f, 10f)
            horizontalLineTo(8f)
            curveToRelative(-2.76f, 0f, -5f, 2.24f, -5f, 5f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-4f)
            curveToRelative(0f, -1.65f, 1.35f, -3f, 3f, -3f)
            horizontalLineToRelative(9.17f)
            lineTo(15f, 14.17f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(15f, 17f)
            lineToRelative(6f, -6f)
            lineTo(15f, 5f)
            close()
        }
    }.build().also { cachedShortcut = it }
