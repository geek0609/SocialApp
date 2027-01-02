// Material Design Icons subset (Apache-2.0; see LICENSES/Apache-2.0.txt).
package net.nosial.socialapp.ui.icons.outlined

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private var cachedAdminPanelSettings: ImageVector? = null

val Icons.Outlined.AdminPanelSettings: ImageVector
    get() = cachedAdminPanelSettings ?: ImageVector.Builder(
        name = "Outlined.AdminPanelSettings",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        ) {
            moveTo(17f, 15.5f)
            moveToRelative(-1.12f, 0f)
            arcToRelative(1.12f, 1.12f, 0f, true, true, 2.24f, 0f)
            arcToRelative(1.12f, 1.12f, 0f, true, true, -2.24f, 0f)
        }
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        ) {
            moveTo(17f, 17.5f)
            curveToRelative(-0.73f, 0f, -2.19f, 0.36f, -2.24f, 1.08f)
            curveToRelative(0.5f, 0.71f, 1.32f, 1.17f, 2.24f, 1.17f)
            reflectiveCurveToRelative(1.74f, -0.46f, 2.24f, -1.17f)
            curveTo(19.19f, 17.86f, 17.73f, 17.5f, 17f, 17.5f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        ) {
            moveTo(18f, 11.09f)
            verticalLineTo(6.27f)
            lineTo(10.5f, 3f)
            lineTo(3f, 6.27f)
            verticalLineToRelative(4.91f)
            curveToRelative(0f, 4.54f, 3.2f, 8.79f, 7.5f, 9.82f)
            curveToRelative(0.55f, -0.13f, 1.08f, -0.32f, 1.6f, -0.55f)
            curveTo(13.18f, 21.99f, 14.97f, 23f, 17f, 23f)
            curveToRelative(3.31f, 0f, 6f, -2.69f, 6f, -6f)
            curveTo(23f, 14.03f, 20.84f, 11.57f, 18f, 11.09f)
            close()
            moveTo(11f, 17f)
            curveToRelative(0f, 0.56f, 0.08f, 1.11f, 0.23f, 1.62f)
            curveToRelative(-0.24f, 0.11f, -0.48f, 0.22f, -0.73f, 0.3f)
            curveToRelative(-3.17f, -1f, -5.5f, -4.24f, -5.5f, -7.74f)
            verticalLineToRelative(-3.6f)
            lineToRelative(5.5f, -2.4f)
            lineToRelative(5.5f, 2.4f)
            verticalLineToRelative(3.51f)
            curveTo(13.16f, 11.57f, 11f, 14.03f, 11f, 17f)
            close()
            moveTo(17f, 21f)
            curveToRelative(-2.21f, 0f, -4f, -1.79f, -4f, -4f)
            curveToRelative(0f, -2.21f, 1.79f, -4f, 4f, -4f)
            reflectiveCurveToRelative(4f, 1.79f, 4f, 4f)
            curveTo(21f, 19.21f, 19.21f, 21f, 17f, 21f)
            close()
        }
    }.build().also { cachedAdminPanelSettings = it }

private var cachedAllInbox: ImageVector? = null

val Icons.Outlined.AllInbox: ImageVector
    get() = cachedAllInbox ?: ImageVector.Builder(
        name = "Outlined.AllInbox",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 3f)
            lineTo(5f, 3f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(7f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(5f, 10f)
            horizontalLineToRelative(3.13f)
            curveToRelative(0.21f, 0.78f, 0.67f, 1.47f, 1.27f, 2f)
            lineTo(5f, 12f)
            verticalLineToRelative(-2f)
            close()
            moveTo(19f, 12f)
            horizontalLineToRelative(-4.4f)
            curveToRelative(0.6f, -0.53f, 1.06f, -1.22f, 1.27f, -2f)
            lineTo(19f, 10f)
            verticalLineToRelative(2f)
            close()
            moveTo(19f, 8f)
            horizontalLineToRelative(-5f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 1.07f, -0.93f, 2f, -2f, 2f)
            reflectiveCurveToRelative(-2f, -0.93f, -2f, -2f)
            lineTo(10f, 8f)
            lineTo(5f, 8f)
            lineTo(5f, 5f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(3f)
            close()
            moveTo(17f, 15f)
            horizontalLineToRelative(-3f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 0.47f, -0.19f, 0.9f, -0.48f, 1.25f)
            curveToRelative(-0.37f, 0.45f, -0.92f, 0.75f, -1.52f, 0.75f)
            reflectiveCurveToRelative(-1.15f, -0.3f, -1.52f, -0.75f)
            curveToRelative(-0.29f, -0.35f, -0.48f, -0.78f, -0.48f, -1.25f)
            verticalLineToRelative(-1f)
            lineTo(3f, 15f)
            verticalLineToRelative(4f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(-4f)
            close()
            moveTo(5f, 17f)
            horizontalLineToRelative(3.13f)
            curveToRelative(0.02f, 0.09f, 0.06f, 0.17f, 0.09f, 0.25f)
            curveToRelative(0.24f, 0.68f, 0.65f, 1.28f, 1.18f, 1.75f)
            lineTo(5f, 19f)
            verticalLineToRelative(-2f)
            close()
            moveTo(19f, 19f)
            horizontalLineToRelative(-4.4f)
            curveToRelative(0.54f, -0.47f, 0.95f, -1.07f, 1.18f, -1.75f)
            curveToRelative(0.03f, -0.08f, 0.07f, -0.16f, 0.09f, -0.25f)
            lineTo(19f, 17f)
            verticalLineToRelative(2f)
            close()
        }
    }.build().also { cachedAllInbox = it }

private var cachedArchive: ImageVector? = null

val Icons.Outlined.Archive: ImageVector
    get() = cachedArchive ?: ImageVector.Builder(
        name = "Outlined.Archive",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20.54f, 5.23f)
            lineToRelative(-1.39f, -1.68f)
            curveTo(18.88f, 3.21f, 18.47f, 3f, 18f, 3f)
            lineTo(6f, 3f)
            curveToRelative(-0.47f, 0f, -0.88f, 0.21f, -1.16f, 0.55f)
            lineTo(3.46f, 5.23f)
            curveTo(3.17f, 5.57f, 3f, 6.02f, 3f, 6.5f)
            lineTo(3f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 6.5f)
            curveToRelative(0f, -0.48f, -0.17f, -0.93f, -0.46f, -1.27f)
            close()
            moveTo(6.24f, 5f)
            horizontalLineToRelative(11.52f)
            lineToRelative(0.81f, 0.97f)
            lineTo(5.44f, 5.97f)
            lineToRelative(0.8f, -0.97f)
            close()
            moveTo(5f, 19f)
            lineTo(5f, 8f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(11f)
            lineTo(5f, 19f)
            close()
            moveTo(13.45f, 10f)
            horizontalLineToRelative(-2.9f)
            verticalLineToRelative(3f)
            lineTo(8f, 13f)
            lineToRelative(4f, 4f)
            lineToRelative(4f, -4f)
            horizontalLineToRelative(-2.55f)
            close()
        }
    }.build().also { cachedArchive = it }

private var cachedArrowDownward: ImageVector? = null

val Icons.Outlined.ArrowDownward: ImageVector
    get() = cachedArrowDownward ?: ImageVector.Builder(
        name = "Outlined.ArrowDownward",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 12f)
            lineToRelative(-1.41f, -1.41f)
            lineTo(13f, 16.17f)
            verticalLineTo(4f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(12.17f)
            lineToRelative(-5.58f, -5.59f)
            lineTo(4f, 12f)
            lineToRelative(8f, 8f)
            lineToRelative(8f, -8f)
            close()
        }
    }.build().also { cachedArrowDownward = it }

private var cachedArrowUpward: ImageVector? = null

val Icons.Outlined.ArrowUpward: ImageVector
    get() = cachedArrowUpward ?: ImageVector.Builder(
        name = "Outlined.ArrowUpward",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(4f, 12f)
            lineToRelative(1.41f, 1.41f)
            lineTo(11f, 7.83f)
            verticalLineTo(20f)
            horizontalLineToRelative(2f)
            verticalLineTo(7.83f)
            lineToRelative(5.58f, 5.59f)
            lineTo(20f, 12f)
            lineToRelative(-8f, -8f)
            lineToRelative(-8f, 8f)
            close()
        }
    }.build().also { cachedArrowUpward = it }

private var cachedAttachFile: ImageVector? = null

val Icons.Outlined.AttachFile: ImageVector
    get() = cachedAttachFile ?: ImageVector.Builder(
        name = "Outlined.AttachFile",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(16.5f, 6f)
            verticalLineToRelative(11.5f)
            curveToRelative(0f, 2.21f, -1.79f, 4f, -4f, 4f)
            reflectiveCurveToRelative(-4f, -1.79f, -4f, -4f)
            verticalLineTo(5f)
            curveToRelative(0f, -1.38f, 1.12f, -2.5f, 2.5f, -2.5f)
            reflectiveCurveToRelative(2.5f, 1.12f, 2.5f, 2.5f)
            verticalLineToRelative(10.5f)
            curveToRelative(0f, 0.55f, -0.45f, 1f, -1f, 1f)
            reflectiveCurveToRelative(-1f, -0.45f, -1f, -1f)
            verticalLineTo(6f)
            horizontalLineTo(10f)
            verticalLineToRelative(9.5f)
            curveToRelative(0f, 1.38f, 1.12f, 2.5f, 2.5f, 2.5f)
            reflectiveCurveToRelative(2.5f, -1.12f, 2.5f, -2.5f)
            verticalLineTo(5f)
            curveToRelative(0f, -2.21f, -1.79f, -4f, -4f, -4f)
            reflectiveCurveTo(7f, 2.79f, 7f, 5f)
            verticalLineToRelative(12.5f)
            curveToRelative(0f, 3.04f, 2.46f, 5.5f, 5.5f, 5.5f)
            reflectiveCurveToRelative(5.5f, -2.46f, 5.5f, -5.5f)
            verticalLineTo(6f)
            horizontalLineToRelative(-1.5f)
            close()
        }
    }.build().also { cachedAttachFile = it }

private var cachedBackup: ImageVector? = null

val Icons.Outlined.Backup: ImageVector
    get() = cachedBackup ?: ImageVector.Builder(
        name = "Outlined.Backup",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19.35f, 10.04f)
            curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
            curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
            curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
            curveToRelative(0f, 3.31f, 2.69f, 6f, 6f, 6f)
            horizontalLineToRelative(13f)
            curveToRelative(2.76f, 0f, 5f, -2.24f, 5f, -5f)
            curveToRelative(0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
            close()
            moveTo(19f, 18f)
            horizontalLineTo(6f)
            curveToRelative(-2.21f, 0f, -4f, -1.79f, -4f, -4f)
            curveToRelative(0f, -2.05f, 1.53f, -3.76f, 3.56f, -3.97f)
            lineToRelative(1.07f, -0.11f)
            lineToRelative(0.5f, -0.95f)
            curveTo(8.08f, 7.14f, 9.94f, 6f, 12f, 6f)
            curveToRelative(2.62f, 0f, 4.88f, 1.86f, 5.39f, 4.43f)
            lineToRelative(0.3f, 1.5f)
            lineToRelative(1.53f, 0.11f)
            curveToRelative(1.56f, 0.1f, 2.78f, 1.41f, 2.78f, 2.96f)
            curveToRelative(0f, 1.65f, -1.35f, 3f, -3f, 3f)
            close()
            moveTo(8f, 13f)
            horizontalLineToRelative(2.55f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(2.9f)
            verticalLineToRelative(-3f)
            horizontalLineTo(16f)
            lineToRelative(-4f, -4f)
            close()
        }
    }.build().also { cachedBackup = it }

private var cachedBlock: ImageVector? = null

val Icons.Outlined.Block: ImageVector
    get() = cachedBlock ?: ImageVector.Builder(
        name = "Outlined.Block",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(4f, 12f)
            curveToRelative(0f, -4.42f, 3.58f, -8f, 8f, -8f)
            curveToRelative(1.85f, 0f, 3.55f, 0.63f, 4.9f, 1.69f)
            lineTo(5.69f, 16.9f)
            curveTo(4.63f, 15.55f, 4f, 13.85f, 4f, 12f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-1.85f, 0f, -3.55f, -0.63f, -4.9f, -1.69f)
            lineTo(18.31f, 7.1f)
            curveTo(19.37f, 8.45f, 20f, 10.15f, 20f, 12f)
            curveToRelative(0f, 4.42f, -3.58f, 8f, -8f, 8f)
            close()
        }
    }.build().also { cachedBlock = it }

private var cachedBugReport: ImageVector? = null

val Icons.Outlined.BugReport: ImageVector
    get() = cachedBugReport ?: ImageVector.Builder(
        name = "Outlined.BugReport",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 8f)
            horizontalLineToRelative(-2.81f)
            curveToRelative(-0.45f, -0.78f, -1.07f, -1.45f, -1.82f, -1.96f)
            lineTo(17f, 4.41f)
            lineTo(15.59f, 3f)
            lineToRelative(-2.17f, 2.17f)
            curveTo(12.96f, 5.06f, 12.49f, 5f, 12f, 5f)
            reflectiveCurveToRelative(-0.96f, 0.06f, -1.41f, 0.17f)
            lineTo(8.41f, 3f)
            lineTo(7f, 4.41f)
            lineToRelative(1.62f, 1.63f)
            curveTo(7.88f, 6.55f, 7.26f, 7.22f, 6.81f, 8f)
            lineTo(4f, 8f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2.09f)
            curveToRelative(-0.05f, 0.33f, -0.09f, 0.66f, -0.09f, 1f)
            verticalLineToRelative(1f)
            lineTo(4f, 12f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 0.34f, 0.04f, 0.67f, 0.09f, 1f)
            lineTo(4f, 16f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2.81f)
            curveToRelative(1.04f, 1.79f, 2.97f, 3f, 5.19f, 3f)
            reflectiveCurveToRelative(4.15f, -1.21f, 5.19f, -3f)
            lineTo(20f, 18f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2.09f)
            curveToRelative(0.05f, -0.33f, 0.09f, -0.66f, 0.09f, -1f)
            verticalLineToRelative(-1f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(-1f)
            curveToRelative(0f, -0.34f, -0.04f, -0.67f, -0.09f, -1f)
            lineTo(20f, 10f)
            lineTo(20f, 8f)
            close()
            moveTo(16f, 12f)
            verticalLineToRelative(3f)
            curveToRelative(0f, 0.22f, -0.03f, 0.47f, -0.07f, 0.7f)
            lineToRelative(-0.1f, 0.65f)
            lineToRelative(-0.37f, 0.65f)
            curveToRelative(-0.72f, 1.24f, -2.04f, 2f, -3.46f, 2f)
            reflectiveCurveToRelative(-2.74f, -0.77f, -3.46f, -2f)
            lineToRelative(-0.37f, -0.64f)
            lineToRelative(-0.1f, -0.65f)
            curveTo(8.03f, 15.48f, 8f, 15.23f, 8f, 15f)
            verticalLineToRelative(-4f)
            curveToRelative(0f, -0.23f, 0.03f, -0.48f, 0.07f, -0.7f)
            lineToRelative(0.1f, -0.65f)
            lineToRelative(0.37f, -0.65f)
            curveToRelative(0.3f, -0.52f, 0.72f, -0.97f, 1.21f, -1.31f)
            lineToRelative(0.57f, -0.39f)
            lineToRelative(0.74f, -0.18f)
            curveToRelative(0.31f, -0.08f, 0.63f, -0.12f, 0.94f, -0.12f)
            curveToRelative(0.32f, 0f, 0.63f, 0.04f, 0.95f, 0.12f)
            lineToRelative(0.68f, 0.16f)
            lineToRelative(0.61f, 0.42f)
            curveToRelative(0.5f, 0.34f, 0.91f, 0.78f, 1.21f, 1.31f)
            lineToRelative(0.38f, 0.65f)
            lineToRelative(0.1f, 0.65f)
            curveToRelative(0.04f, 0.22f, 0.07f, 0.47f, 0.07f, 0.69f)
            verticalLineToRelative(1f)
            close()
            moveTo(10f, 14f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-4f)
            close()
            moveTo(10f, 10f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-4f)
            close()
        }
    }.build().also { cachedBugReport = it }

private var cachedChatBubbleOutline: ImageVector? = null

val Icons.Outlined.ChatBubbleOutline: ImageVector
    get() = cachedChatBubbleOutline ?: ImageVector.Builder(
        name = "Outlined.ChatBubbleOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 2f)
            lineTo(4f, 2f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(18f)
            lineToRelative(4f, -4f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(22f, 4f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(20f, 16f)
            lineTo(6f, 16f)
            lineToRelative(-2f, 2f)
            lineTo(4f, 4f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(12f)
            close()
        }
    }.build().also { cachedChatBubbleOutline = it }

private var cachedCheckBox: ImageVector? = null

val Icons.Outlined.CheckBox: ImageVector
    get() = cachedCheckBox ?: ImageVector.Builder(
        name = "Outlined.CheckBox",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 3f)
            lineTo(5f, 3f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(19f, 19f)
            lineTo(5f, 19f)
            lineTo(5f, 5f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(14f)
            close()
            moveTo(17.99f, 9f)
            lineToRelative(-1.41f, -1.42f)
            lineToRelative(-6.59f, 6.59f)
            lineToRelative(-2.58f, -2.57f)
            lineToRelative(-1.42f, 1.41f)
            lineToRelative(4f, 3.99f)
            close()
        }
    }.build().also { cachedCheckBox = it }

private var cachedCleaningServices: ImageVector? = null

val Icons.Outlined.CleaningServices: ImageVector
    get() = cachedCleaningServices ?: ImageVector.Builder(
        name = "Outlined.CleaningServices",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(16f, 11f)
            horizontalLineToRelative(-1f)
            verticalLineTo(3f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineToRelative(-2f)
            curveTo(9.9f, 1f, 9f, 1.9f, 9f, 3f)
            verticalLineToRelative(8f)
            horizontalLineTo(8f)
            curveToRelative(-2.76f, 0f, -5f, 2.24f, -5f, 5f)
            verticalLineToRelative(7f)
            horizontalLineToRelative(18f)
            verticalLineToRelative(-7f)
            curveTo(21f, 13.24f, 18.76f, 11f, 16f, 11f)
            close()
            moveTo(11f, 3f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(-2f)
            verticalLineTo(3f)
            close()
            moveTo(19f, 21f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(-3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(-3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
            verticalLineToRelative(3f)
            horizontalLineTo(9f)
            verticalLineToRelative(-3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            reflectiveCurveToRelative(-1f, 0.45f, -1f, 1f)
            verticalLineToRelative(3f)
            horizontalLineTo(5f)
            verticalLineToRelative(-5f)
            curveToRelative(0f, -1.65f, 1.35f, -3f, 3f, -3f)
            horizontalLineToRelative(8f)
            curveToRelative(1.65f, 0f, 3f, 1.35f, 3f, 3f)
            verticalLineTo(21f)
            close()
        }
    }.build().also { cachedCleaningServices = it }

private var cachedContacts: ImageVector? = null

val Icons.Outlined.Contacts: ImageVector
    get() = cachedContacts ?: ImageVector.Builder(
        name = "Outlined.Contacts",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 4f)
            lineTo(4f, 4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(22f, 6f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(20f, 18f)
            lineTo(4f, 18f)
            lineTo(4f, 6f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(12f)
            close()
            moveTo(4f, 0f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(2f)
            lineTo(4f, 2f)
            close()
            moveTo(4f, 22f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(2f)
            lineTo(4f, 24f)
            close()
            moveTo(12f, 12f)
            curveToRelative(1.38f, 0f, 2.5f, -1.12f, 2.5f, -2.5f)
            reflectiveCurveTo(13.38f, 7f, 12f, 7f)
            reflectiveCurveTo(9.5f, 8.12f, 9.5f, 9.5f)
            reflectiveCurveTo(10.62f, 12f, 12f, 12f)
            close()
            moveTo(12f, 8.5f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            reflectiveCurveToRelative(-0.45f, 1f, -1f, 1f)
            reflectiveCurveToRelative(-1f, -0.45f, -1f, -1f)
            reflectiveCurveToRelative(0.45f, -1f, 1f, -1f)
            close()
            moveTo(17f, 15.99f)
            curveTo(17f, 13.9f, 13.69f, 13f, 12f, 13f)
            reflectiveCurveToRelative(-5f, 0.9f, -5f, 2.99f)
            lineTo(7f, 17f)
            horizontalLineToRelative(10f)
            verticalLineToRelative(-1.01f)
            close()
            moveTo(8.81f, 15.5f)
            curveToRelative(0.61f, -0.52f, 2.03f, -1f, 3.19f, -1f)
            curveToRelative(1.17f, 0f, 2.59f, 0.48f, 3.2f, 1f)
            lineTo(8.81f, 15.5f)
            close()
        }
    }.build().also { cachedContacts = it }

private var cachedContentCopy: ImageVector? = null

val Icons.Outlined.ContentCopy: ImageVector
    get() = cachedContentCopy ?: ImageVector.Builder(
        name = "Outlined.ContentCopy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(16f, 1f)
            lineTo(4f, 1f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            horizontalLineToRelative(2f)
            lineTo(4f, 3f)
            horizontalLineToRelative(12f)
            lineTo(16f, 1f)
            close()
            moveTo(19f, 5f)
            lineTo(8f, 5f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(11f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 7f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(19f, 21f)
            lineTo(8f, 21f)
            lineTo(8f, 7f)
            horizontalLineToRelative(11f)
            verticalLineToRelative(14f)
            close()
        }
    }.build().also { cachedContentCopy = it }

private var cachedCreateNewFolder: ImageVector? = null

val Icons.Outlined.CreateNewFolder: ImageVector
    get() = cachedCreateNewFolder ?: ImageVector.Builder(
        name = "Outlined.CreateNewFolder",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 6f)
            horizontalLineToRelative(-8f)
            lineToRelative(-2f, -2f)
            lineTo(4f, 4f)
            curveToRelative(-1.11f, 0f, -1.99f, 0.89f, -1.99f, 2f)
            lineTo(2f, 18f)
            curveToRelative(0f, 1.11f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.11f, 0f, 2f, -0.89f, 2f, -2f)
            lineTo(22f, 8f)
            curveToRelative(0f, -1.11f, -0.89f, -2f, -2f, -2f)
            close()
            moveTo(20f, 18f)
            lineTo(4f, 18f)
            lineTo(4f, 6f)
            horizontalLineToRelative(5.17f)
            lineToRelative(2f, 2f)
            lineTo(20f, 8f)
            verticalLineToRelative(10f)
            close()
            moveTo(12f, 14f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-2f)
            close()
        }
    }.build().also { cachedCreateNewFolder = it }

private var cachedDeleteForever: ImageVector? = null

val Icons.Outlined.DeleteForever: ImageVector
    get() = cachedDeleteForever ?: ImageVector.Builder(
        name = "Outlined.DeleteForever",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(14.12f, 10.47f)
            lineTo(12f, 12.59f)
            lineToRelative(-2.13f, -2.12f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(10.59f, 14f)
            lineToRelative(-2.12f, 2.12f)
            lineToRelative(1.41f, 1.41f)
            lineTo(12f, 15.41f)
            lineToRelative(2.12f, 2.12f)
            lineToRelative(1.41f, -1.41f)
            lineTo(13.41f, 14f)
            lineToRelative(2.12f, -2.12f)
            close()
            moveTo(15.5f, 4f)
            lineToRelative(-1f, -1f)
            horizontalLineToRelative(-5f)
            lineToRelative(-1f, 1f)
            horizontalLineTo(5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14f)
            verticalLineTo(4f)
            close()
            moveTo(6f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(7f)
            horizontalLineTo(6f)
            verticalLineToRelative(12f)
            close()
            moveTo(8f, 9f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(10f)
            horizontalLineTo(8f)
            verticalLineTo(9f)
            close()
        }
    }.build().also { cachedDeleteForever = it }

private var cachedDeleteOutline: ImageVector? = null

val Icons.Outlined.DeleteOutline: ImageVector
    get() = cachedDeleteOutline ?: ImageVector.Builder(
        name = "Outlined.DeleteOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(6f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(18f, 7f)
            lineTo(6f, 7f)
            verticalLineToRelative(12f)
            close()
            moveTo(8f, 9f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(10f)
            lineTo(8f, 19f)
            lineTo(8f, 9f)
            close()
            moveTo(15.5f, 4f)
            lineToRelative(-1f, -1f)
            horizontalLineToRelative(-5f)
            lineToRelative(-1f, 1f)
            lineTo(5f, 4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14f)
            lineTo(19f, 4f)
            horizontalLineToRelative(-3.5f)
            close()
        }
    }.build().also { cachedDeleteOutline = it }

private var cachedDeleteSweep: ImageVector? = null

val Icons.Outlined.DeleteSweep: ImageVector
    get() = cachedDeleteSweep ?: ImageVector.Builder(
        name = "Outlined.DeleteSweep",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(15f, 16f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-4f)
            close()
            moveTo(15f, 8f)
            horizontalLineToRelative(7f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-7f)
            close()
            moveTo(15f, 12f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-6f)
            close()
            moveTo(3f, 18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(6f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(13f, 8f)
            lineTo(3f, 8f)
            verticalLineToRelative(10f)
            close()
            moveTo(5f, 10f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(8f)
            lineTo(5f, 18f)
            verticalLineToRelative(-8f)
            close()
            moveTo(10f, 4f)
            lineTo(6f, 4f)
            lineTo(5f, 5f)
            lineTo(2f, 5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(12f)
            lineTo(14f, 5f)
            horizontalLineToRelative(-3f)
            close()
        }
    }.build().also { cachedDeleteSweep = it }

private var cachedDescription: ImageVector? = null

val Icons.Outlined.Description: ImageVector
    get() = cachedDescription ?: ImageVector.Builder(
        name = "Outlined.Description",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(8f, 16f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            lineTo(8f, 18f)
            close()
            moveTo(8f, 12f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            lineTo(8f, 14f)
            close()
            moveTo(14f, 2f)
            lineTo(6f, 2f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(16f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 1.99f, 2f)
            lineTo(18f, 22f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(20f, 8f)
            lineToRelative(-6f, -6f)
            close()
            moveTo(18f, 20f)
            lineTo(6f, 20f)
            lineTo(6f, 4f)
            horizontalLineToRelative(7f)
            verticalLineToRelative(5f)
            horizontalLineToRelative(5f)
            verticalLineToRelative(11f)
            close()
        }
    }.build().also { cachedDescription = it }

private var cachedDevices: ImageVector? = null

val Icons.Outlined.Devices: ImageVector
    get() = cachedDevices ?: ImageVector.Builder(
        name = "Outlined.Devices",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(4f, 6f)
            horizontalLineToRelative(18f)
            lineTo(22f, 4f)
            lineTo(4f, 4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(11f)
            lineTo(0f, 17f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(-3f)
            lineTo(4f, 17f)
            lineTo(4f, 6f)
            close()
            moveTo(23f, 8f)
            horizontalLineToRelative(-6f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(10f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(6f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            lineTo(24f, 9f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            close()
            moveTo(22f, 17f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(7f)
            close()
        }
    }.build().also { cachedDevices = it }

private var cachedDns: ImageVector? = null

val Icons.Outlined.Dns: ImageVector
    get() = cachedDns ?: ImageVector.Builder(
        name = "Outlined.Dns",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 15f)
            verticalLineToRelative(4f)
            horizontalLineTo(5f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(14f)
            moveToRelative(1f, -2f)
            horizontalLineTo(4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(6f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(16f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            verticalLineToRelative(-6f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            close()
            moveTo(7f, 18.5f)
            curveToRelative(-0.82f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
            reflectiveCurveToRelative(0.68f, -1.5f, 1.5f, -1.5f)
            reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
            reflectiveCurveToRelative(-0.67f, 1.5f, -1.5f, 1.5f)
            close()
            moveTo(19f, 5f)
            verticalLineToRelative(4f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineToRelative(14f)
            moveToRelative(1f, -2f)
            horizontalLineTo(4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(6f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(16f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            verticalLineTo(4f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            close()
            moveTo(7f, 8.5f)
            curveToRelative(-0.82f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
            reflectiveCurveTo(6.18f, 5.5f, 7f, 5.5f)
            reflectiveCurveToRelative(1.5f, 0.68f, 1.5f, 1.5f)
            reflectiveCurveTo(7.83f, 8.5f, 7f, 8.5f)
            close()
        }
    }.build().also { cachedDns = it }

private var cachedDownload: ImageVector? = null

val Icons.Outlined.Download: ImageVector
    get() = cachedDownload ?: ImageVector.Builder(
        name = "Outlined.Download",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 9f)
            horizontalLineToRelative(-4f)
            lineTo(15f, 3f)
            lineTo(9f, 3f)
            verticalLineToRelative(6f)
            lineTo(5f, 9f)
            lineToRelative(7f, 7f)
            lineToRelative(7f, -7f)
            close()
            moveTo(11f, 11f)
            lineTo(11f, 5f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(1.17f)
            lineTo(12f, 13.17f)
            lineTo(9.83f, 11f)
            lineTo(11f, 11f)
            close()
            moveTo(5f, 18f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(2f)
            lineTo(5f, 20f)
            close()
        }
    }.build().also { cachedDownload = it }

private var cachedDrafts: ImageVector? = null

val Icons.Outlined.Drafts: ImageVector
    get() = cachedDrafts ?: ImageVector.Builder(
        name = "Outlined.Drafts",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(21.99f, 8f)
            curveToRelative(0f, -0.72f, -0.37f, -1.35f, -0.94f, -1.7f)
            lineTo(12f, 1f)
            lineTo(2.95f, 6.3f)
            curveTo(2.38f, 6.65f, 2f, 7.28f, 2f, 8f)
            verticalLineToRelative(10f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineToRelative(-0.01f, -10f)
            close()
            moveTo(19.99f, 8f)
            verticalLineToRelative(0.01f)
            lineTo(12f, 13f)
            lineTo(4f, 8f)
            lineToRelative(8f, -4.68f)
            lineTo(19.99f, 8f)
            close()
            moveTo(4f, 18f)
            verticalLineToRelative(-7.66f)
            lineToRelative(8f, 5.02f)
            lineToRelative(7.99f, -4.99f)
            lineTo(20f, 18f)
            lineTo(4f, 18f)
            close()
        }
    }.build().also { cachedDrafts = it }

private var cachedErrorOutline: ImageVector? = null

val Icons.Outlined.ErrorOutline: ImageVector
    get() = cachedErrorOutline ?: ImageVector.Builder(
        name = "Outlined.ErrorOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(11f, 15f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(-2f)
            close()
            moveTo(11f, 7f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(-2f)
            lineTo(11f, 7f)
            close()
            moveTo(11.99f, 2f)
            curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.47f, 10f, 9.99f, 10f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-4.42f, 0f, -8f, -3.58f, -8f, -8f)
            reflectiveCurveToRelative(3.58f, -8f, 8f, -8f)
            reflectiveCurveToRelative(8f, 3.58f, 8f, 8f)
            reflectiveCurveToRelative(-3.58f, 8f, -8f, 8f)
            close()
        }
    }.build().also { cachedErrorOutline = it }

private var cachedExpandLess: ImageVector? = null

val Icons.Outlined.ExpandLess: ImageVector
    get() = cachedExpandLess ?: ImageVector.Builder(
        name = "Outlined.ExpandLess",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 8f)
            lineToRelative(-6f, 6f)
            lineToRelative(1.41f, 1.41f)
            lineTo(12f, 10.83f)
            lineToRelative(4.59f, 4.58f)
            lineTo(18f, 14f)
            lineToRelative(-6f, -6f)
            close()
        }
    }.build().also { cachedExpandLess = it }

private var cachedExpandMore: ImageVector? = null

val Icons.Outlined.ExpandMore: ImageVector
    get() = cachedExpandMore ?: ImageVector.Builder(
        name = "Outlined.ExpandMore",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(16.59f, 8.59f)
            lineTo(12f, 13.17f)
            lineTo(7.41f, 8.59f)
            lineTo(6f, 10f)
            lineToRelative(6f, 6f)
            lineToRelative(6f, -6f)
            lineToRelative(-1.41f, -1.41f)
            close()
        }
    }.build().also { cachedExpandMore = it }

private var cachedExplore: ImageVector? = null

val Icons.Outlined.Explore: ImageVector
    get() = cachedExplore ?: ImageVector.Builder(
        name = "Outlined.Explore",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-4.41f, 0f, -8f, -3.59f, -8f, -8f)
            reflectiveCurveToRelative(3.59f, -8f, 8f, -8f)
            reflectiveCurveToRelative(8f, 3.59f, 8f, 8f)
            reflectiveCurveToRelative(-3.59f, 8f, -8f, 8f)
            close()
            moveTo(6.5f, 17.5f)
            lineToRelative(7.51f, -3.49f)
            lineTo(17.5f, 6.5f)
            lineTo(9.99f, 9.99f)
            lineTo(6.5f, 17.5f)
            close()
            moveTo(12f, 10.9f)
            curveToRelative(0.61f, 0f, 1.1f, 0.49f, 1.1f, 1.1f)
            reflectiveCurveToRelative(-0.49f, 1.1f, -1.1f, 1.1f)
            reflectiveCurveToRelative(-1.1f, -0.49f, -1.1f, -1.1f)
            reflectiveCurveToRelative(0.49f, -1.1f, 1.1f, -1.1f)
            close()
        }
    }.build().also { cachedExplore = it }

private var cachedFlag: ImageVector? = null

val Icons.Outlined.Flag: ImageVector
    get() = cachedFlag ?: ImageVector.Builder(
        name = "Outlined.Flag",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12.36f, 6f)
            lineToRelative(0.4f, 2f)
            horizontalLineTo(18f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(-3.36f)
            lineToRelative(-0.4f, -2f)
            horizontalLineTo(7f)
            verticalLineTo(6f)
            horizontalLineToRelative(5.36f)
            moveTo(14f, 4f)
            horizontalLineTo(5f)
            verticalLineToRelative(17f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(5.6f)
            lineToRelative(0.4f, 2f)
            horizontalLineToRelative(7f)
            verticalLineTo(6f)
            horizontalLineToRelative(-5.6f)
            lineTo(14f, 4f)
            close()
        }
    }.build().also { cachedFlag = it }

private var cachedFolder: ImageVector? = null

val Icons.Outlined.Folder: ImageVector
    get() = cachedFolder ?: ImageVector.Builder(
        name = "Outlined.Folder",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(9.17f, 6f)
            lineToRelative(2f, 2f)
            horizontalLineTo(20f)
            verticalLineToRelative(10f)
            horizontalLineTo(4f)
            verticalLineTo(6f)
            horizontalLineToRelative(5.17f)
            moveTo(10f, 4f)
            horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(2f, 18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineToRelative(-8f)
            lineToRelative(-2f, -2f)
            close()
        }
    }.build().also { cachedFolder = it }

private var cachedFolderOpen: ImageVector? = null

val Icons.Outlined.FolderOpen: ImageVector
    get() = cachedFolderOpen ?: ImageVector.Builder(
        name = "Outlined.FolderOpen",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 6f)
            horizontalLineToRelative(-8f)
            lineToRelative(-2f, -2f)
            lineTo(4f, 4f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(2f, 18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(22f, 8f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(20f, 18f)
            lineTo(4f, 18f)
            lineTo(4f, 8f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(10f)
            close()
        }
    }.build().also { cachedFolderOpen = it }

private var cachedForum: ImageVector? = null

val Icons.Outlined.Forum: ImageVector
    get() = cachedForum ?: ImageVector.Builder(
        name = "Outlined.Forum",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(15f, 4f)
            verticalLineToRelative(7f)
            lineTo(5.17f, 11f)
            lineTo(4f, 12.17f)
            lineTo(4f, 4f)
            horizontalLineToRelative(11f)
            moveToRelative(1f, -2f)
            lineTo(3f, 2f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(14f)
            lineToRelative(4f, -4f)
            horizontalLineToRelative(10f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            lineTo(17f, 3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            close()
            moveTo(21f, 6f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(9f)
            lineTo(6f, 15f)
            verticalLineToRelative(2f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(11f)
            lineToRelative(4f, 4f)
            lineTo(22f, 7f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            close()
        }
    }.build().also { cachedForum = it }

private var cachedGridView: ImageVector? = null

val Icons.Outlined.GridView: ImageVector
    get() = cachedGridView ?: ImageVector.Builder(
        name = "Outlined.GridView",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(3f, 3f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineTo(3f)
            horizontalLineTo(3f)
            close()
            moveTo(9f, 9f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineToRelative(4f)
            verticalLineTo(9f)
            close()
            moveTo(3f, 13f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-8f)
            horizontalLineTo(3f)
            close()
            moveTo(9f, 19f)
            horizontalLineTo(5f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(4f)
            verticalLineTo(19f)
            close()
            moveTo(13f, 3f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineTo(3f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 9f)
            horizontalLineToRelative(-4f)
            verticalLineTo(5f)
            horizontalLineToRelative(4f)
            verticalLineTo(9f)
            close()
            moveTo(13f, 13f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-8f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 19f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(4f)
            verticalLineTo(19f)
            close()
        }
    }.build().also { cachedGridView = it }

private var cachedGroupAdd: ImageVector? = null

val Icons.Outlined.GroupAdd: ImageVector
    get() = cachedGroupAdd ?: ImageVector.Builder(
        name = "Outlined.GroupAdd",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(22f, 9f)
            lineToRelative(0f, -2f)
            lineToRelative(-2f, 0f)
            lineToRelative(0f, 2f)
            lineToRelative(-2f, 0f)
            lineToRelative(0f, 2f)
            lineToRelative(2f, 0f)
            lineToRelative(0f, 2f)
            lineToRelative(2f, 0f)
            lineToRelative(0f, -2f)
            lineToRelative(2f, 0f)
            lineToRelative(0f, -2f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(8f, 12f)
            curveToRelative(2.21f, 0f, 4f, -1.79f, 4f, -4f)
            reflectiveCurveToRelative(-1.79f, -4f, -4f, -4f)
            reflectiveCurveTo(4f, 5.79f, 4f, 8f)
            reflectiveCurveTo(5.79f, 12f, 8f, 12f)
            close()
            moveTo(8f, 6f)
            curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            reflectiveCurveToRelative(-0.9f, 2f, -2f, 2f)
            reflectiveCurveTo(6f, 9.1f, 6f, 8f)
            reflectiveCurveTo(6.9f, 6f, 8f, 6f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(8f, 13f)
            curveToRelative(-2.67f, 0f, -8f, 1.34f, -8f, 4f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(-3f)
            curveTo(16f, 14.34f, 10.67f, 13f, 8f, 13f)
            close()
            moveTo(14f, 18f)
            horizontalLineTo(2f)
            verticalLineToRelative(-0.99f)
            curveTo(2.2f, 16.29f, 5.3f, 15f, 8f, 15f)
            reflectiveCurveToRelative(5.8f, 1.29f, 6f, 2f)
            verticalLineTo(18f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12.51f, 4.05f)
            curveTo(13.43f, 5.11f, 14f, 6.49f, 14f, 8f)
            reflectiveCurveToRelative(-0.57f, 2.89f, -1.49f, 3.95f)
            curveTo(14.47f, 11.7f, 16f, 10.04f, 16f, 8f)
            reflectiveCurveTo(14.47f, 4.3f, 12.51f, 4.05f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(16.53f, 13.83f)
            curveTo(17.42f, 14.66f, 18f, 15.7f, 18f, 17f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-3f)
            curveTo(20f, 15.55f, 18.41f, 14.49f, 16.53f, 13.83f)
            close()
        }
    }.build().also { cachedGroupAdd = it }

private var cachedGroups: ImageVector? = null

val Icons.Outlined.Groups: ImageVector
    get() = cachedGroups ?: ImageVector.Builder(
        name = "Outlined.Groups",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(4f, 13f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            reflectiveCurveToRelative(-2f, 0.9f, -2f, 2f)
            curveTo(2f, 12.1f, 2.9f, 13f, 4f, 13f)
            close()
            moveTo(5.13f, 14.1f)
            curveTo(4.76f, 14.04f, 4.39f, 14f, 4f, 14f)
            curveToRelative(-0.99f, 0f, -1.93f, 0.21f, -2.78f, 0.58f)
            curveTo(0.48f, 14.9f, 0f, 15.62f, 0f, 16.43f)
            verticalLineTo(18f)
            lineToRelative(4.5f, 0f)
            verticalLineToRelative(-1.61f)
            curveTo(4.5f, 15.56f, 4.73f, 14.78f, 5.13f, 14.1f)
            close()
            moveTo(20f, 13f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            reflectiveCurveToRelative(-2f, 0.9f, -2f, 2f)
            curveTo(18f, 12.1f, 18.9f, 13f, 20f, 13f)
            close()
            moveTo(24f, 16.43f)
            curveToRelative(0f, -0.81f, -0.48f, -1.53f, -1.22f, -1.85f)
            curveTo(21.93f, 14.21f, 20.99f, 14f, 20f, 14f)
            curveToRelative(-0.39f, 0f, -0.76f, 0.04f, -1.13f, 0.1f)
            curveToRelative(0.4f, 0.68f, 0.63f, 1.46f, 0.63f, 2.29f)
            verticalLineTo(18f)
            lineToRelative(4.5f, 0f)
            verticalLineTo(16.43f)
            close()
            moveTo(16.24f, 13.65f)
            curveToRelative(-1.17f, -0.52f, -2.61f, -0.9f, -4.24f, -0.9f)
            curveToRelative(-1.63f, 0f, -3.07f, 0.39f, -4.24f, 0.9f)
            curveTo(6.68f, 14.13f, 6f, 15.21f, 6f, 16.39f)
            verticalLineTo(18f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(-1.61f)
            curveTo(18f, 15.21f, 17.32f, 14.13f, 16.24f, 13.65f)
            close()
            moveTo(8.07f, 16f)
            curveToRelative(0.09f, -0.23f, 0.13f, -0.39f, 0.91f, -0.69f)
            curveToRelative(0.97f, -0.38f, 1.99f, -0.56f, 3.02f, -0.56f)
            reflectiveCurveToRelative(2.05f, 0.18f, 3.02f, 0.56f)
            curveToRelative(0.77f, 0.3f, 0.81f, 0.46f, 0.91f, 0.69f)
            horizontalLineTo(8.07f)
            close()
            moveTo(12f, 8f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            reflectiveCurveToRelative(-0.45f, 1f, -1f, 1f)
            reflectiveCurveToRelative(-1f, -0.45f, -1f, -1f)
            reflectiveCurveTo(11.45f, 8f, 12f, 8f)
            moveTo(12f, 6f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
            reflectiveCurveToRelative(3f, -1.34f, 3f, -3f)
            curveTo(15f, 7.34f, 13.66f, 6f, 12f, 6f)
            lineTo(12f, 6f)
            close()
        }
    }.build().also { cachedGroups = it }

private var cachedInbox: ImageVector? = null

val Icons.Outlined.Inbox: ImageVector
    get() = cachedInbox ?: ImageVector.Builder(
        name = "Outlined.Inbox",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 3f)
            lineTo(5f, 3f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(19f, 19f)
            lineTo(5f, 19f)
            verticalLineToRelative(-3f)
            horizontalLineToRelative(3.56f)
            curveToRelative(0.69f, 1.19f, 1.97f, 2f, 3.45f, 2f)
            reflectiveCurveToRelative(2.75f, -0.81f, 3.45f, -2f)
            lineTo(19f, 16f)
            verticalLineToRelative(3f)
            close()
            moveTo(19f, 14f)
            horizontalLineToRelative(-4.99f)
            curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f)
            reflectiveCurveToRelative(-2f, -0.9f, -2f, -2f)
            lineTo(5f, 14f)
            lineTo(5f, 5f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(9f)
            close()
        }
    }.build().also { cachedInbox = it }

private var cachedKey: ImageVector? = null

val Icons.Outlined.Key: ImageVector
    get() = cachedKey ?: ImageVector.Builder(
        name = "Outlined.Key",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(21f, 10f)
            horizontalLineToRelative(-8.35f)
            curveTo(11.83f, 7.67f, 9.61f, 6f, 7f, 6f)
            curveToRelative(-3.31f, 0f, -6f, 2.69f, -6f, 6f)
            reflectiveCurveToRelative(2.69f, 6f, 6f, 6f)
            curveToRelative(2.61f, 0f, 4.83f, -1.67f, 5.65f, -4f)
            horizontalLineTo(13f)
            lineToRelative(2f, 2f)
            lineToRelative(2f, -2f)
            lineToRelative(2f, 2f)
            lineToRelative(4f, -4.04f)
            lineTo(21f, 10f)
            close()
            moveTo(7f, 15f)
            curveToRelative(-1.65f, 0f, -3f, -1.35f, -3f, -3f)
            curveToRelative(0f, -1.65f, 1.35f, -3f, 3f, -3f)
            reflectiveCurveToRelative(3f, 1.35f, 3f, 3f)
            curveTo(10f, 13.65f, 8.65f, 15f, 7f, 15f)
            close()
        }
    }.build().also { cachedKey = it }

private var cachedLink: ImageVector? = null

val Icons.Outlined.Link: ImageVector
    get() = cachedLink ?: ImageVector.Builder(
        name = "Outlined.Link",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(17f, 7f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4f)
            curveToRelative(1.65f, 0f, 3f, 1.35f, 3f, 3f)
            reflectiveCurveToRelative(-1.35f, 3f, -3f, 3f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4f)
            curveToRelative(2.76f, 0f, 5f, -2.24f, 5f, -5f)
            reflectiveCurveToRelative(-2.24f, -5f, -5f, -5f)
            close()
            moveTo(11f, 15f)
            lineTo(7f, 15f)
            curveToRelative(-1.65f, 0f, -3f, -1.35f, -3f, -3f)
            reflectiveCurveToRelative(1.35f, -3f, 3f, -3f)
            horizontalLineToRelative(4f)
            lineTo(11f, 7f)
            lineTo(7f, 7f)
            curveToRelative(-2.76f, 0f, -5f, 2.24f, -5f, 5f)
            reflectiveCurveToRelative(2.24f, 5f, 5f, 5f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-2f)
            close()
            moveTo(8f, 11f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            lineTo(8f, 13f)
            close()
        }
    }.build().also { cachedLink = it }

private var cachedLockOpen: ImageVector? = null

val Icons.Outlined.LockOpen: ImageVector
    get() = cachedLockOpen ?: ImageVector.Builder(
        name = "Outlined.LockOpen",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(18f, 8f)
            horizontalLineToRelative(-1f)
            lineTo(17f, 6f)
            curveToRelative(0f, -2.76f, -2.24f, -5f, -5f, -5f)
            reflectiveCurveTo(7f, 3.24f, 7f, 6f)
            horizontalLineToRelative(2f)
            curveToRelative(0f, -1.66f, 1.34f, -3f, 3f, -3f)
            reflectiveCurveToRelative(3f, 1.34f, 3f, 3f)
            verticalLineToRelative(2f)
            lineTo(6f, 8f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(10f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(12f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(20f, 10f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(18f, 20f)
            lineTo(6f, 20f)
            lineTo(6f, 10f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(10f)
            close()
            moveTo(12f, 17f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f)
            reflectiveCurveToRelative(-2f, 0.9f, -2f, 2f)
            reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
            close()
        }
    }.build().also { cachedLockOpen = it }

private var cachedMail: ImageVector? = null

val Icons.Outlined.Mail: ImageVector
    get() = cachedMail ?: ImageVector.Builder(
        name = "Outlined.Mail",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(22f, 6f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            lineTo(4f, 4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(22f, 6f)
            close()
            moveTo(20f, 6f)
            lineToRelative(-8f, 4.99f)
            lineTo(4f, 6f)
            horizontalLineToRelative(16f)
            close()
            moveTo(20f, 18f)
            lineTo(4f, 18f)
            lineTo(4f, 8f)
            lineToRelative(8f, 5f)
            lineToRelative(8f, -5f)
            verticalLineToRelative(10f)
            close()
        }
    }.build().also { cachedMail = it }

private var cachedMarkEmailRead: ImageVector? = null

val Icons.Outlined.MarkEmailRead: ImageVector
    get() = cachedMarkEmailRead ?: ImageVector.Builder(
        name = "Outlined.MarkEmailRead",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 4f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8f)
            lineToRelative(0f, -2f)
            horizontalLineTo(4f)
            verticalLineTo(8f)
            lineToRelative(8f, 5f)
            lineToRelative(8f, -5f)
            verticalLineToRelative(5f)
            horizontalLineToRelative(2f)
            verticalLineTo(6f)
            curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f)
            close()
            moveTo(12f, 11f)
            lineTo(4f, 6f)
            horizontalLineToRelative(16f)
            lineTo(12f, 11f)
            close()
            moveTo(17.34f, 22f)
            lineToRelative(-3.54f, -3.54f)
            lineToRelative(1.41f, -1.41f)
            lineToRelative(2.12f, 2.12f)
            lineToRelative(4.24f, -4.24f)
            lineTo(23f, 16.34f)
            lineTo(17.34f, 22f)
            close()
        }
    }.build().also { cachedMarkEmailRead = it }

private var cachedMarkEmailUnread: ImageVector? = null

val Icons.Outlined.MarkEmailUnread: ImageVector
    get() = cachedMarkEmailUnread ?: ImageVector.Builder(
        name = "Outlined.MarkEmailUnread",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(22f, 8.98f)
            verticalLineTo(18f)
            curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f)
            horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f)
            lineTo(2.01f, 6f)
            curveTo(2.01f, 4.9f, 2.9f, 4f, 4f, 4f)
            horizontalLineToRelative(10.1f)
            curveTo(14.04f, 4.32f, 14f, 4.66f, 14f, 5f)
            reflectiveCurveToRelative(0.04f, 0.68f, 0.1f, 1f)
            horizontalLineTo(4f)
            lineToRelative(8f, 5f)
            lineToRelative(3.67f, -2.29f)
            curveToRelative(0.47f, 0.43f, 1.02f, 0.76f, 1.63f, 0.98f)
            lineTo(12f, 13f)
            lineTo(4f, 8f)
            verticalLineToRelative(10f)
            horizontalLineToRelative(16f)
            verticalLineTo(9.9f)
            curveTo(20.74f, 9.75f, 21.42f, 9.42f, 22f, 8.98f)
            close()
            moveTo(16f, 5f)
            curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
            reflectiveCurveToRelative(3f, -1.34f, 3f, -3f)
            reflectiveCurveToRelative(-1.34f, -3f, -3f, -3f)
            reflectiveCurveTo(16f, 3.34f, 16f, 5f)
            close()
        }
    }.build().also { cachedMarkEmailUnread = it }

private var cachedMic: ImageVector? = null

val Icons.Outlined.Mic: ImageVector
    get() = cachedMic ?: ImageVector.Builder(
        name = "Outlined.Mic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 14f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            verticalLineTo(5f)
            curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
            reflectiveCurveTo(9f, 3.34f, 9f, 5f)
            verticalLineToRelative(6f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(17f, 11f)
            curveToRelative(0f, 2.76f, -2.24f, 5f, -5f, 5f)
            reflectiveCurveToRelative(-5f, -2.24f, -5f, -5f)
            horizontalLineTo(5f)
            curveToRelative(0f, 3.53f, 2.61f, 6.43f, 6f, 6.92f)
            verticalLineTo(21f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-3.08f)
            curveToRelative(3.39f, -0.49f, 6f, -3.39f, 6f, -6.92f)
            horizontalLineTo(17f)
            close()
        }
    }.build().also { cachedMic = it }

private var cachedModeComment: ImageVector? = null

val Icons.Outlined.ModeComment: ImageVector
    get() = cachedModeComment ?: ImageVector.Builder(
        name = "Outlined.ModeComment",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 17.17f)
            lineTo(18.83f, 16f)
            horizontalLineTo(4f)
            verticalLineTo(4f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(13.17f)
            close()
            moveTo(20f, 2f)
            horizontalLineTo(4f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            lineToRelative(4f, 4f)
            verticalLineTo(4f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
        }
    }.build().also { cachedModeComment = it }

private var cachedMoveUp: ImageVector? = null

val Icons.Outlined.MoveUp: ImageVector
    get() = cachedMoveUp ?: ImageVector.Builder(
        name = "Outlined.MoveUp",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(3f, 13f)
            curveToRelative(0f, -2.45f, 1.76f, -4.47f, 4.08f, -4.91f)
            lineTo(5.59f, 9.59f)
            lineTo(7f, 11f)
            lineToRelative(4f, -4.01f)
            lineTo(7f, 3f)
            lineTo(5.59f, 4.41f)
            lineToRelative(1.58f, 1.58f)
            lineToRelative(0f, 0.06f)
            curveTo(3.7f, 6.46f, 1f, 9.42f, 1f, 13f)
            curveToRelative(0f, 3.87f, 3.13f, 7f, 7f, 7f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(-2f)
            horizontalLineTo(8f)
            curveTo(5.24f, 18f, 3f, 15.76f, 3f, 13f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(13f, 13f)
            verticalLineToRelative(7f)
            horizontalLineToRelative(9f)
            verticalLineToRelative(-7f)
            horizontalLineTo(13f)
            close()
            moveTo(20f, 18f)
            horizontalLineToRelative(-5f)
            verticalLineToRelative(-3f)
            horizontalLineToRelative(5f)
            verticalLineTo(18f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(13f, 4f)
            horizontalLineToRelative(9f)
            verticalLineToRelative(7f)
            horizontalLineToRelative(-9f)
            close()
        }
    }.build().also { cachedMoveUp = it }
