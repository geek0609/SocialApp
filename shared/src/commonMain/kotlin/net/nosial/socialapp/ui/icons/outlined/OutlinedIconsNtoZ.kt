// Material Design Icons subset (Apache-2.0; see LICENSES/Apache-2.0.txt).
package net.nosial.socialapp.ui.icons.outlined

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private var cachedNotificationsActive: ImageVector? = null

val Icons.Outlined.NotificationsActive: ImageVector
    get() = cachedNotificationsActive ?: ImageVector.Builder(
        name = "Outlined.NotificationsActive",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 22f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            horizontalLineToRelative(-4f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            close()
            moveTo(18f, 16f)
            verticalLineToRelative(-5f)
            curveToRelative(0f, -3.07f, -1.63f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4f)
            curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveTo(7.64f, 5.36f, 6f, 7.92f, 6f, 11f)
            verticalLineToRelative(5f)
            lineToRelative(-2f, 2f)
            verticalLineToRelative(1f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(-1f)
            lineToRelative(-2f, -2f)
            close()
            moveTo(16f, 17f)
            lineTo(8f, 17f)
            verticalLineToRelative(-6f)
            curveToRelative(0f, -2.48f, 1.51f, -4.5f, 4f, -4.5f)
            reflectiveCurveToRelative(4f, 2.02f, 4f, 4.5f)
            verticalLineToRelative(6f)
            close()
            moveTo(7.58f, 4.08f)
            lineTo(6.15f, 2.65f)
            curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
            horizontalLineToRelative(2f)
            curveToRelative(0.15f, -2.65f, 1.51f, -4.97f, 3.55f, -6.42f)
            close()
            moveTo(19.97f, 10.5f)
            horizontalLineToRelative(2f)
            curveToRelative(-0.15f, -3.2f, -1.73f, -6.02f, -4.12f, -7.85f)
            lineToRelative(-1.42f, 1.43f)
            curveToRelative(2.02f, 1.45f, 3.39f, 3.77f, 3.54f, 6.42f)
            close()
        }
    }.build().also { cachedNotificationsActive = it }

private var cachedNotificationsOff: ImageVector? = null

val Icons.Outlined.NotificationsOff: ImageVector
    get() = cachedNotificationsOff ?: ImageVector.Builder(
        name = "Outlined.NotificationsOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 22f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            horizontalLineToRelative(-4f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            close()
            moveTo(12f, 6.5f)
            curveToRelative(2.49f, 0f, 4f, 2.02f, 4f, 4.5f)
            verticalLineToRelative(0.1f)
            lineToRelative(2f, 2f)
            lineTo(18f, 11f)
            curveToRelative(0f, -3.07f, -1.63f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4f)
            curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveToRelative(-0.24f, 0.06f, -0.47f, 0.15f, -0.69f, 0.23f)
            lineToRelative(1.64f, 1.64f)
            curveToRelative(0.18f, -0.02f, 0.36f, -0.05f, 0.55f, -0.05f)
            close()
            moveTo(5.41f, 3.35f)
            lineTo(4f, 4.76f)
            lineToRelative(2.81f, 2.81f)
            curveTo(6.29f, 8.57f, 6f, 9.74f, 6f, 11f)
            verticalLineToRelative(5f)
            lineToRelative(-2f, 2f)
            verticalLineToRelative(1f)
            horizontalLineToRelative(14.24f)
            lineToRelative(1.74f, 1.74f)
            lineToRelative(1.41f, -1.41f)
            lineTo(5.41f, 3.35f)
            close()
            moveTo(16f, 17f)
            lineTo(8f, 17f)
            verticalLineToRelative(-6f)
            curveToRelative(0f, -0.68f, 0.12f, -1.32f, 0.34f, -1.9f)
            lineTo(16f, 16.76f)
            lineTo(16f, 17f)
            close()
        }
    }.build().also { cachedNotificationsOff = it }

private var cachedPeople: ImageVector? = null

val Icons.Outlined.People: ImageVector
    get() = cachedPeople ?: ImageVector.Builder(
        name = "Outlined.People",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(9f, 13.75f)
            curveToRelative(-2.34f, 0f, -7f, 1.17f, -7f, 3.5f)
            lineTo(2f, 19f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(-1.75f)
            curveToRelative(0f, -2.33f, -4.66f, -3.5f, -7f, -3.5f)
            close()
            moveTo(4.34f, 17f)
            curveToRelative(0.84f, -0.58f, 2.87f, -1.25f, 4.66f, -1.25f)
            reflectiveCurveToRelative(3.82f, 0.67f, 4.66f, 1.25f)
            lineTo(4.34f, 17f)
            close()
            moveTo(9f, 12f)
            curveToRelative(1.93f, 0f, 3.5f, -1.57f, 3.5f, -3.5f)
            reflectiveCurveTo(10.93f, 5f, 9f, 5f)
            reflectiveCurveTo(5.5f, 6.57f, 5.5f, 8.5f)
            reflectiveCurveTo(7.07f, 12f, 9f, 12f)
            close()
            moveTo(9f, 7f)
            curveToRelative(0.83f, 0f, 1.5f, 0.67f, 1.5f, 1.5f)
            reflectiveCurveTo(9.83f, 10f, 9f, 10f)
            reflectiveCurveToRelative(-1.5f, -0.67f, -1.5f, -1.5f)
            reflectiveCurveTo(8.17f, 7f, 9f, 7f)
            close()
            moveTo(16.04f, 13.81f)
            curveToRelative(1.16f, 0.84f, 1.96f, 1.96f, 1.96f, 3.44f)
            lineTo(18f, 19f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-1.75f)
            curveToRelative(0f, -2.02f, -3.5f, -3.17f, -5.96f, -3.44f)
            close()
            moveTo(15f, 12f)
            curveToRelative(1.93f, 0f, 3.5f, -1.57f, 3.5f, -3.5f)
            reflectiveCurveTo(16.93f, 5f, 15f, 5f)
            curveToRelative(-0.54f, 0f, -1.04f, 0.13f, -1.5f, 0.35f)
            curveToRelative(0.63f, 0.89f, 1f, 1.98f, 1f, 3.15f)
            reflectiveCurveToRelative(-0.37f, 2.26f, -1f, 3.15f)
            curveToRelative(0.46f, 0.22f, 0.96f, 0.35f, 1.5f, 0.35f)
            close()
        }
    }.build().also { cachedPeople = it }

private var cachedPersonAdd: ImageVector? = null

val Icons.Outlined.PersonAdd: ImageVector
    get() = cachedPersonAdd ?: ImageVector.Builder(
        name = "Outlined.PersonAdd",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(15f, 12f)
            curveToRelative(2.21f, 0f, 4f, -1.79f, 4f, -4f)
            reflectiveCurveToRelative(-1.79f, -4f, -4f, -4f)
            reflectiveCurveToRelative(-4f, 1.79f, -4f, 4f)
            reflectiveCurveToRelative(1.79f, 4f, 4f, 4f)
            close()
            moveTo(15f, 6f)
            curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            reflectiveCurveToRelative(-0.9f, 2f, -2f, 2f)
            reflectiveCurveToRelative(-2f, -0.9f, -2f, -2f)
            reflectiveCurveToRelative(0.9f, -2f, 2f, -2f)
            close()
            moveTo(15f, 14f)
            curveToRelative(-2.67f, 0f, -8f, 1.34f, -8f, 4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(-2f)
            curveToRelative(0f, -2.66f, -5.33f, -4f, -8f, -4f)
            close()
            moveTo(9f, 18f)
            curveToRelative(0.22f, -0.72f, 3.31f, -2f, 6f, -2f)
            curveToRelative(2.7f, 0f, 5.8f, 1.29f, 6f, 2f)
            lineTo(9f, 18f)
            close()
            moveTo(6f, 15f)
            verticalLineToRelative(-3f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(-2f)
            lineTo(6f, 10f)
            lineTo(6f, 7f)
            lineTo(4f, 7f)
            verticalLineToRelative(3f)
            lineTo(1f, 10f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(3f)
            close()
        }
    }.build().also { cachedPersonAdd = it }

private var cachedPublic: ImageVector? = null

val Icons.Outlined.Public: ImageVector
    get() = cachedPublic ?: ImageVector.Builder(
        name = "Outlined.Public",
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
            curveToRelative(0f, -0.61f, 0.08f, -1.21f, 0.21f, -1.78f)
            lineTo(8.99f, 15f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            verticalLineToRelative(1.93f)
            curveTo(7.06f, 19.43f, 4f, 16.07f, 4f, 12f)
            close()
            moveTo(17.89f, 17.4f)
            curveToRelative(-0.26f, -0.81f, -1f, -1.4f, -1.9f, -1.4f)
            horizontalLineToRelative(-1f)
            verticalLineToRelative(-3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-6f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(2f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            lineTo(10.99f, 7f)
            horizontalLineToRelative(2f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-0.41f)
            curveTo(17.92f, 5.77f, 20f, 8.65f, 20f, 12f)
            curveToRelative(0f, 2.08f, -0.81f, 3.98f, -2.11f, 5.4f)
            close()
        }
    }.build().also { cachedPublic = it }

private var cachedPushPin: ImageVector? = null

val Icons.Outlined.PushPin: ImageVector
    get() = cachedPushPin ?: ImageVector.Builder(
        name = "Outlined.PushPin",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(14f, 4f)
            verticalLineToRelative(5f)
            curveToRelative(0f, 1.12f, 0.37f, 2.16f, 1f, 3f)
            horizontalLineTo(9f)
            curveToRelative(0.65f, -0.86f, 1f, -1.9f, 1f, -3f)
            verticalLineTo(4f)
            horizontalLineTo(14f)
            moveTo(17f, 2f)
            horizontalLineTo(7f)
            curveTo(6.45f, 2f, 6f, 2.45f, 6f, 3f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            curveToRelative(0f, 0f, 0f, 0f, 0f, 0f)
            lineToRelative(1f, 0f)
            verticalLineToRelative(5f)
            curveToRelative(0f, 1.66f, -1.34f, 3f, -3f, 3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(5.97f)
            verticalLineToRelative(7f)
            lineToRelative(1f, 1f)
            lineToRelative(1f, -1f)
            verticalLineToRelative(-7f)
            horizontalLineTo(19f)
            verticalLineToRelative(-2f)
            curveToRelative(0f, 0f, 0f, 0f, 0f, 0f)
            curveToRelative(-1.66f, 0f, -3f, -1.34f, -3f, -3f)
            verticalLineTo(4f)
            lineToRelative(1f, 0f)
            curveToRelative(0f, 0f, 0f, 0f, 0f, 0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            curveTo(18f, 2.45f, 17.55f, 2f, 17f, 2f)
            lineTo(17f, 2f)
            close()
        }
    }.build().also { cachedPushPin = it }

private var cachedReport: ImageVector? = null

val Icons.Outlined.Report: ImageVector
    get() = cachedReport ?: ImageVector.Builder(
        name = "Outlined.Report",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(15.73f, 3f)
            horizontalLineTo(8.27f)
            lineTo(3f, 8.27f)
            verticalLineToRelative(7.46f)
            lineTo(8.27f, 21f)
            horizontalLineToRelative(7.46f)
            lineTo(21f, 15.73f)
            verticalLineTo(8.27f)
            lineTo(15.73f, 3f)
            close()
            moveTo(19f, 14.9f)
            lineTo(14.9f, 19f)
            horizontalLineTo(9.1f)
            lineTo(5f, 14.9f)
            verticalLineTo(9.1f)
            lineTo(9.1f, 5f)
            horizontalLineToRelative(5.8f)
            lineTo(19f, 9.1f)
            verticalLineToRelative(5.8f)
            close()
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 16f)
            moveToRelative(-1f, 0f)
            arcToRelative(1f, 1f, 0f, true, true, 2f, 0f)
            arcToRelative(1f, 1f, 0f, true, true, -2f, 0f)
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(11f, 7f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(7f)
            horizontalLineToRelative(-2f)
            close()
        }
    }.build().also { cachedReport = it }

private var cachedRestore: ImageVector? = null

val Icons.Outlined.Restore: ImageVector
    get() = cachedRestore ?: ImageVector.Builder(
        name = "Outlined.Restore",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(13f, 3f)
            curveToRelative(-4.97f, 0f, -9f, 4.03f, -9f, 9f)
            lineTo(1f, 12f)
            lineToRelative(4f, 3.99f)
            lineTo(9f, 12f)
            lineTo(6f, 12f)
            curveToRelative(0f, -3.87f, 3.13f, -7f, 7f, -7f)
            reflectiveCurveToRelative(7f, 3.13f, 7f, 7f)
            reflectiveCurveToRelative(-3.13f, 7f, -7f, 7f)
            curveToRelative(-1.93f, 0f, -3.68f, -0.79f, -4.94f, -2.06f)
            lineToRelative(-1.42f, 1.42f)
            curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
            curveToRelative(4.97f, 0f, 9f, -4.03f, 9f, -9f)
            reflectiveCurveToRelative(-4.03f, -9f, -9f, -9f)
            close()
            moveTo(12f, 8f)
            verticalLineToRelative(5f)
            lineToRelative(4.25f, 2.52f)
            lineToRelative(0.77f, -1.28f)
            lineToRelative(-3.52f, -2.09f)
            lineTo(13.5f, 8f)
            close()
        }
    }.build().also { cachedRestore = it }

private var cachedRestoreFromTrash: ImageVector? = null

val Icons.Outlined.RestoreFromTrash: ImageVector
    get() = cachedRestoreFromTrash ?: ImageVector.Builder(
        name = "Outlined.RestoreFromTrash",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(15.5f, 4f)
            lineToRelative(-1f, -1f)
            horizontalLineToRelative(-5f)
            lineToRelative(-1f, 1f)
            lineTo(5f, 4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14f)
            lineTo(19f, 4f)
            close()
            moveTo(6f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(18f, 7f)
            lineTo(6f, 7f)
            verticalLineToRelative(12f)
            close()
            moveTo(8f, 14f)
            lineTo(8f, 9f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(10f)
            lineTo(8f, 19f)
            verticalLineToRelative(-5f)
            close()
            moveTo(10f, 18f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(2f)
            lineToRelative(-4f, -4f)
            lineToRelative(-4f, 4f)
            horizontalLineToRelative(2f)
            close()
        }
    }.build().also { cachedRestoreFromTrash = it }

private var cachedRssFeed: ImageVector? = null

val Icons.Outlined.RssFeed: ImageVector
    get() = cachedRssFeed ?: ImageVector.Builder(
        name = "Outlined.RssFeed",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(6.18f, 17.82f)
            moveToRelative(-2.18f, 0f)
            arcToRelative(2.18f, 2.18f, 0f, true, true, 4.36f, 0f)
            arcToRelative(2.18f, 2.18f, 0f, true, true, -4.36f, 0f)
        }
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(4f, 4.44f)
            verticalLineToRelative(2.83f)
            curveToRelative(7.03f, 0f, 12.73f, 5.7f, 12.73f, 12.73f)
            horizontalLineToRelative(2.83f)
            curveToRelative(0f, -8.59f, -6.97f, -15.56f, -15.56f, -15.56f)
            close()
            moveTo(4f, 10.1f)
            verticalLineToRelative(2.83f)
            curveToRelative(3.9f, 0f, 7.07f, 3.17f, 7.07f, 7.07f)
            horizontalLineToRelative(2.83f)
            curveToRelative(0f, -5.47f, -4.43f, -9.9f, -9.9f, -9.9f)
            close()
        }
    }.build().also { cachedRssFeed = it }

private var cachedSave: ImageVector? = null

val Icons.Outlined.Save: ImageVector
    get() = cachedSave ?: ImageVector.Builder(
        name = "Outlined.Save",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(17f, 3f)
            lineTo(5f, 3f)
            curveToRelative(-1.11f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 7f)
            lineToRelative(-4f, -4f)
            close()
            moveTo(19f, 19f)
            lineTo(5f, 19f)
            lineTo(5f, 5f)
            horizontalLineToRelative(11.17f)
            lineTo(19f, 7.83f)
            lineTo(19f, 19f)
            close()
            moveTo(12f, 12f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f)
            reflectiveCurveToRelative(3f, -1.34f, 3f, -3f)
            reflectiveCurveToRelative(-1.34f, -3f, -3f, -3f)
            close()
            moveTo(6f, 6f)
            horizontalLineToRelative(9f)
            verticalLineToRelative(4f)
            lineTo(6f, 10f)
            close()
        }
    }.build().also { cachedSave = it }

private var cachedSecurity: ImageVector? = null

val Icons.Outlined.Security: ImageVector
    get() = cachedSecurity ?: ImageVector.Builder(
        name = "Outlined.Security",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 1f)
            lineTo(3f, 5f)
            verticalLineToRelative(6f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f)
            lineTo(21f, 5f)
            lineToRelative(-9f, -4f)
            close()
            moveTo(12f, 11.99f)
            horizontalLineToRelative(7f)
            curveToRelative(-0.53f, 4.12f, -3.28f, 7.79f, -7f, 8.94f)
            lineTo(12f, 12f)
            lineTo(5f, 12f)
            lineTo(5f, 6.3f)
            lineToRelative(7f, -3.11f)
            verticalLineToRelative(8.8f)
            close()
        }
    }.build().also { cachedSecurity = it }

private var cachedSmartToy: ImageVector? = null

val Icons.Outlined.SmartToy: ImageVector
    get() = cachedSmartToy ?: ImageVector.Builder(
        name = "Outlined.SmartToy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 9f)
            verticalLineTo(7f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineToRelative(-3f)
            curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
            reflectiveCurveTo(9f, 3.34f, 9f, 5f)
            horizontalLineTo(6f)
            curveTo(4.9f, 5f, 4f, 5.9f, 4f, 7f)
            verticalLineToRelative(2f)
            curveToRelative(-1.66f, 0f, -3f, 1.34f, -3f, 3f)
            reflectiveCurveToRelative(1.34f, 3f, 3f, 3f)
            verticalLineToRelative(4f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(12f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-4f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            reflectiveCurveTo(21.66f, 9f, 20f, 9f)
            close()
            moveTo(18f, 19f)
            lineTo(6f, 19f)
            verticalLineTo(7f)
            horizontalLineToRelative(12f)
            verticalLineTo(19f)
            close()
            moveTo(9f, 13f)
            curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
            reflectiveCurveTo(8.17f, 10f, 9f, 10f)
            reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
            reflectiveCurveTo(9.83f, 13f, 9f, 13f)
            close()
            moveTo(16.5f, 11.5f)
            curveToRelative(0f, 0.83f, -0.67f, 1.5f, -1.5f, 1.5f)
            reflectiveCurveToRelative(-1.5f, -0.67f, -1.5f, -1.5f)
            reflectiveCurveTo(14.17f, 10f, 15f, 10f)
            reflectiveCurveTo(16.5f, 10.67f, 16.5f, 11.5f)
            close()
            moveTo(8f, 15f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            horizontalLineTo(8f)
            verticalLineTo(15f)
            close()
        }
    }.build().also { cachedSmartToy = it }

private var cachedStarBorder: ImageVector? = null

val Icons.Outlined.StarBorder: ImageVector
    get() = cachedStarBorder ?: ImageVector.Builder(
        name = "Outlined.StarBorder",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(22f, 9.24f)
            lineToRelative(-7.19f, -0.62f)
            lineTo(12f, 2f)
            lineTo(9.19f, 8.63f)
            lineTo(2f, 9.24f)
            lineToRelative(5.46f, 4.73f)
            lineTo(5.82f, 21f)
            lineTo(12f, 17.27f)
            lineTo(18.18f, 21f)
            lineToRelative(-1.63f, -7.03f)
            lineTo(22f, 9.24f)
            close()
            moveTo(12f, 15.4f)
            lineToRelative(-3.76f, 2.27f)
            lineToRelative(1f, -4.28f)
            lineToRelative(-3.32f, -2.88f)
            lineToRelative(4.38f, -0.38f)
            lineTo(12f, 6.1f)
            lineToRelative(1.71f, 4.04f)
            lineToRelative(4.38f, 0.38f)
            lineToRelative(-3.32f, 2.88f)
            lineToRelative(1f, 4.28f)
            lineTo(12f, 15.4f)
            close()
        }
    }.build().also { cachedStarBorder = it }

private var cachedStop: ImageVector? = null

val Icons.Outlined.Stop: ImageVector
    get() = cachedStop ?: ImageVector.Builder(
        name = "Outlined.Stop",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(16f, 8f)
            verticalLineToRelative(8f)
            horizontalLineTo(8f)
            verticalLineTo(8f)
            horizontalLineToRelative(8f)
            moveToRelative(2f, -2f)
            horizontalLineTo(6f)
            verticalLineToRelative(12f)
            horizontalLineToRelative(12f)
            verticalLineTo(6f)
            close()
        }
    }.build().also { cachedStop = it }

private var cachedStorage: ImageVector? = null

val Icons.Outlined.Storage: ImageVector
    get() = cachedStorage ?: ImageVector.Builder(
        name = "Outlined.Storage",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(2f, 20f)
            horizontalLineToRelative(20f)
            verticalLineToRelative(-4f)
            lineTo(2f, 16f)
            verticalLineToRelative(4f)
            close()
            moveTo(4f, 17f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            lineTo(4f, 19f)
            verticalLineToRelative(-2f)
            close()
            moveTo(2f, 4f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(20f)
            lineTo(22f, 4f)
            lineTo(2f, 4f)
            close()
            moveTo(6f, 7f)
            lineTo(4f, 7f)
            lineTo(4f, 5f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            close()
            moveTo(2f, 14f)
            horizontalLineToRelative(20f)
            verticalLineToRelative(-4f)
            lineTo(2f, 10f)
            verticalLineToRelative(4f)
            close()
            moveTo(4f, 11f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            lineTo(4f, 13f)
            verticalLineToRelative(-2f)
            close()
        }
    }.build().also { cachedStorage = it }

private var cachedSync: ImageVector? = null

val Icons.Outlined.Sync: ImageVector
    get() = cachedSync ?: ImageVector.Builder(
        name = "Outlined.Sync",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 4f)
            lineTo(12f, 1f)
            lineTo(8f, 5f)
            lineToRelative(4f, 4f)
            lineTo(12f, 6f)
            curveToRelative(3.31f, 0f, 6f, 2.69f, 6f, 6f)
            curveToRelative(0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
            lineToRelative(1.46f, 1.46f)
            curveTo(19.54f, 15.03f, 20f, 13.57f, 20f, 12f)
            curveToRelative(0f, -4.42f, -3.58f, -8f, -8f, -8f)
            close()
            moveTo(12f, 18f)
            curveToRelative(-3.31f, 0f, -6f, -2.69f, -6f, -6f)
            curveToRelative(0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
            lineTo(5.24f, 7.74f)
            curveTo(4.46f, 8.97f, 4f, 10.43f, 4f, 12f)
            curveToRelative(0f, 4.42f, 3.58f, 8f, 8f, 8f)
            verticalLineToRelative(3f)
            lineToRelative(4f, -4f)
            lineToRelative(-4f, -4f)
            verticalLineToRelative(3f)
            close()
        }
    }.build().also { cachedSync = it }

private var cachedTune: ImageVector? = null

val Icons.Outlined.Tune: ImageVector
    get() = cachedTune ?: ImageVector.Builder(
        name = "Outlined.Tune",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(3f, 17f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(-2f)
            lineTo(3f, 17f)
            close()
            moveTo(3f, 5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10f)
            lineTo(13f, 5f)
            lineTo(3f, 5f)
            close()
            moveTo(13f, 21f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(2f)
            close()
            moveTo(7f, 9f)
            verticalLineToRelative(2f)
            lineTo(3f, 11f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            lineTo(9f, 9f)
            lineTo(7f, 9f)
            close()
            moveTo(21f, 13f)
            verticalLineToRelative(-2f)
            lineTo(11f, 11f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10f)
            close()
            moveTo(15f, 9f)
            horizontalLineToRelative(2f)
            lineTo(17f, 7f)
            horizontalLineToRelative(4f)
            lineTo(21f, 5f)
            horizontalLineToRelative(-4f)
            lineTo(17f, 3f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(6f)
            close()
        }
    }.build().also { cachedTune = it }

private var cachedUpload: ImageVector? = null

val Icons.Outlined.Upload: ImageVector
    get() = cachedUpload ?: ImageVector.Builder(
        name = "Outlined.Upload",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(9f, 16f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(-6f)
            horizontalLineToRelative(4f)
            lineToRelative(-7f, -7f)
            lineToRelative(-7f, 7f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(6f)
            close()
            moveTo(12f, 5.83f)
            lineTo(14.17f, 8f)
            lineTo(13f, 8f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(-2f)
            lineTo(11f, 8f)
            lineTo(9.83f, 8f)
            lineTo(12f, 5.83f)
            close()
            moveTo(5f, 18f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(2f)
            lineTo(5f, 20f)
            close()
        }
    }.build().also { cachedUpload = it }

private var cachedVerifiedUser: ImageVector? = null

val Icons.Outlined.VerifiedUser: ImageVector
    get() = cachedVerifiedUser ?: ImageVector.Builder(
        name = "Outlined.VerifiedUser",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 1f)
            lineTo(3f, 5f)
            verticalLineToRelative(6f)
            curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9f, 12f)
            curveToRelative(5.16f, -1.26f, 9f, -6.45f, 9f, -12f)
            lineTo(21f, 5f)
            lineToRelative(-9f, -4f)
            close()
            moveTo(19f, 11f)
            curveToRelative(0f, 4.52f, -2.98f, 8.69f, -7f, 9.93f)
            curveToRelative(-4.02f, -1.24f, -7f, -5.41f, -7f, -9.93f)
            lineTo(5f, 6.3f)
            lineToRelative(7f, -3.11f)
            lineToRelative(7f, 3.11f)
            lineTo(19f, 11f)
            close()
            moveTo(7.41f, 11.59f)
            lineTo(6f, 13f)
            lineToRelative(4f, 4f)
            lineToRelative(8f, -8f)
            lineToRelative(-1.41f, -1.42f)
            lineTo(10f, 14.17f)
            close()
        }
    }.build().also { cachedVerifiedUser = it }

private var cachedVisibility: ImageVector? = null

val Icons.Outlined.Visibility: ImageVector
    get() = cachedVisibility ?: ImageVector.Builder(
        name = "Outlined.Visibility",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 6f)
            curveToRelative(3.79f, 0f, 7.17f, 2.13f, 8.82f, 5.5f)
            curveTo(19.17f, 14.87f, 15.79f, 17f, 12f, 17f)
            reflectiveCurveToRelative(-7.17f, -2.13f, -8.82f, -5.5f)
            curveTo(4.83f, 8.13f, 8.21f, 6f, 12f, 6f)
            moveToRelative(0f, -2f)
            curveTo(7f, 4f, 2.73f, 7.11f, 1f, 11.5f)
            curveTo(2.73f, 15.89f, 7f, 19f, 12f, 19f)
            reflectiveCurveToRelative(9.27f, -3.11f, 11f, -7.5f)
            curveTo(21.27f, 7.11f, 17f, 4f, 12f, 4f)
            close()
            moveTo(12f, 9f)
            curveToRelative(1.38f, 0f, 2.5f, 1.12f, 2.5f, 2.5f)
            reflectiveCurveTo(13.38f, 14f, 12f, 14f)
            reflectiveCurveToRelative(-2.5f, -1.12f, -2.5f, -2.5f)
            reflectiveCurveTo(10.62f, 9f, 12f, 9f)
            moveToRelative(0f, -2f)
            curveToRelative(-2.48f, 0f, -4.5f, 2.02f, -4.5f, 4.5f)
            reflectiveCurveTo(9.52f, 16f, 12f, 16f)
            reflectiveCurveToRelative(4.5f, -2.02f, 4.5f, -4.5f)
            reflectiveCurveTo(14.48f, 7f, 12f, 7f)
            close()
        }
    }.build().also { cachedVisibility = it }

private var cachedVisibilityOff: ImageVector? = null

val Icons.Outlined.VisibilityOff: ImageVector
    get() = cachedVisibilityOff ?: ImageVector.Builder(
        name = "Outlined.VisibilityOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 6f)
            curveToRelative(3.79f, 0f, 7.17f, 2.13f, 8.82f, 5.5f)
            curveToRelative(-0.59f, 1.22f, -1.42f, 2.27f, -2.41f, 3.12f)
            lineToRelative(1.41f, 1.41f)
            curveToRelative(1.39f, -1.23f, 2.49f, -2.77f, 3.18f, -4.53f)
            curveTo(21.27f, 7.11f, 17f, 4f, 12f, 4f)
            curveToRelative(-1.27f, 0f, -2.49f, 0.2f, -3.64f, 0.57f)
            lineToRelative(1.65f, 1.65f)
            curveTo(10.66f, 6.09f, 11.32f, 6f, 12f, 6f)
            close()
            moveTo(10.93f, 7.14f)
            lineTo(13f, 9.21f)
            curveToRelative(0.57f, 0.25f, 1.03f, 0.71f, 1.28f, 1.28f)
            lineToRelative(2.07f, 2.07f)
            curveToRelative(0.08f, -0.34f, 0.14f, -0.7f, 0.14f, -1.07f)
            curveTo(16.5f, 9.01f, 14.48f, 7f, 12f, 7f)
            curveToRelative(-0.37f, 0f, -0.72f, 0.05f, -1.07f, 0.14f)
            close()
            moveTo(2.01f, 3.87f)
            lineToRelative(2.68f, 2.68f)
            curveTo(3.06f, 7.83f, 1.77f, 9.53f, 1f, 11.5f)
            curveTo(2.73f, 15.89f, 7f, 19f, 12f, 19f)
            curveToRelative(1.52f, 0f, 2.98f, -0.29f, 4.32f, -0.82f)
            lineToRelative(3.42f, 3.42f)
            lineToRelative(1.41f, -1.41f)
            lineTo(3.42f, 2.45f)
            lineTo(2.01f, 3.87f)
            close()
            moveTo(9.51f, 11.37f)
            lineToRelative(2.61f, 2.61f)
            curveToRelative(-0.04f, 0.01f, -0.08f, 0.02f, -0.12f, 0.02f)
            curveToRelative(-1.38f, 0f, -2.5f, -1.12f, -2.5f, -2.5f)
            curveToRelative(0f, -0.05f, 0.01f, -0.08f, 0.01f, -0.13f)
            close()
            moveTo(6.11f, 7.97f)
            lineToRelative(1.75f, 1.75f)
            curveToRelative(-0.23f, 0.55f, -0.36f, 1.15f, -0.36f, 1.78f)
            curveToRelative(0f, 2.48f, 2.02f, 4.5f, 4.5f, 4.5f)
            curveToRelative(0.63f, 0f, 1.23f, -0.13f, 1.77f, -0.36f)
            lineToRelative(0.98f, 0.98f)
            curveToRelative(-0.88f, 0.24f, -1.8f, 0.38f, -2.75f, 0.38f)
            curveToRelative(-3.79f, 0f, -7.17f, -2.13f, -8.82f, -5.5f)
            curveToRelative(0.7f, -1.43f, 1.72f, -2.61f, 2.93f, -3.53f)
            close()
        }
    }.build().also { cachedVisibilityOff = it }

private var cachedWarningAmber: ImageVector? = null

val Icons.Outlined.WarningAmber: ImageVector
    get() = cachedWarningAmber ?: ImageVector.Builder(
        name = "Outlined.WarningAmber",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 5.99f)
            lineTo(19.53f, 19f)
            lineTo(4.47f, 19f)
            lineTo(12f, 5.99f)
            moveTo(12f, 2f)
            lineTo(1f, 21f)
            horizontalLineToRelative(22f)
            lineTo(12f, 2f)
            close()
            moveTo(13f, 16f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-2f)
            close()
            moveTo(13f, 10f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-4f)
            close()
        }
    }.build().also { cachedWarningAmber = it }

private var cachedWifi: ImageVector? = null

val Icons.Outlined.Wifi: ImageVector
    get() = cachedWifi ?: ImageVector.Builder(
        name = "Outlined.Wifi",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(1f, 9f)
            lineToRelative(2f, 2f)
            curveToRelative(4.97f, -4.97f, 13.03f, -4.97f, 18f, 0f)
            lineToRelative(2f, -2f)
            curveTo(16.93f, 2.93f, 7.08f, 2.93f, 1f, 9f)
            close()
            moveTo(9f, 17f)
            lineToRelative(3f, 3f)
            lineToRelative(3f, -3f)
            curveToRelative(-1.65f, -1.66f, -4.34f, -1.66f, -6f, 0f)
            close()
            moveTo(5f, 13f)
            lineToRelative(2f, 2f)
            curveToRelative(2.76f, -2.76f, 7.24f, -2.76f, 10f, 0f)
            lineToRelative(2f, -2f)
            curveTo(15.14f, 9.14f, 8.87f, 9.14f, 5f, 13f)
            close()
        }
    }.build().also { cachedWifi = it }
