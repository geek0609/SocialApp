// Material Design Icons subset (Apache-2.0; see LICENSES/Apache-2.0.txt).
package net.nosial.socialapp.ui.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private var cachedContacts: ImageVector? = null

val Icons.Filled.Contacts: ImageVector
    get() = cachedContacts ?: ImageVector.Builder(
        name = "Filled.Contacts",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(20f, 0f)
            lineTo(4f, 0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(16f)
            lineTo(20f, 0f)
            close()
            moveTo(4f, 24f)
            horizontalLineToRelative(16f)
            verticalLineToRelative(-2f)
            lineTo(4f, 22f)
            verticalLineToRelative(2f)
            close()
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
            moveTo(12f, 6.75f)
            curveToRelative(1.24f, 0f, 2.25f, 1.01f, 2.25f, 2.25f)
            reflectiveCurveToRelative(-1.01f, 2.25f, -2.25f, 2.25f)
            reflectiveCurveTo(9.75f, 10.24f, 9.75f, 9f)
            reflectiveCurveTo(10.76f, 6.75f, 12f, 6.75f)
            close()
            moveTo(17f, 17f)
            lineTo(7f, 17f)
            verticalLineToRelative(-1.5f)
            curveToRelative(0f, -1.67f, 3.33f, -2.5f, 5f, -2.5f)
            reflectiveCurveToRelative(5f, 0.83f, 5f, 2.5f)
            lineTo(17f, 17f)
            close()
        }
    }.build().also { cachedContacts = it }

private var cachedFlag: ImageVector? = null

val Icons.Filled.Flag: ImageVector
    get() = cachedFlag ?: ImageVector.Builder(
        name = "Filled.Flag",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(14.4f, 6f)
            lineTo(14f, 4f)
            horizontalLineTo(5f)
            verticalLineToRelative(17f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-7f)
            horizontalLineToRelative(5.6f)
            lineToRelative(0.4f, 2f)
            horizontalLineToRelative(7f)
            verticalLineTo(6f)
            close()
        }
    }.build().also { cachedFlag = it }

private var cachedForum: ImageVector? = null

val Icons.Filled.Forum: ImageVector
    get() = cachedForum ?: ImageVector.Builder(
        name = "Filled.Forum",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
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
            moveTo(17f, 12f)
            lineTo(17f, 3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            lineTo(3f, 2f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(14f)
            lineToRelative(4f, -4f)
            horizontalLineToRelative(10f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            close()
        }
    }.build().also { cachedForum = it }

private var cachedGridView: ImageVector? = null

val Icons.Filled.GridView: ImageVector
    get() = cachedGridView ?: ImageVector.Builder(
        name = "Filled.GridView",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        ) {
            moveTo(3f, 3f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            lineTo(11f, 3f)
            lineTo(3f, 3f)
            close()
            moveTo(9f, 9f)
            lineTo(5f, 9f)
            lineTo(5f, 5f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(4f)
            close()
            moveTo(3f, 13f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-8f)
            lineTo(3f, 13f)
            close()
            moveTo(9f, 19f)
            lineTo(5f, 19f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(4f)
            close()
            moveTo(13f, 3f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            lineTo(21f, 3f)
            horizontalLineToRelative(-8f)
            close()
            moveTo(19f, 9f)
            horizontalLineToRelative(-4f)
            lineTo(15f, 5f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(4f)
            close()
            moveTo(13f, 13f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-8f)
            horizontalLineToRelative(-8f)
            close()
            moveTo(19f, 19f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(4f)
            close()
        }
    }.build().also { cachedGridView = it }

private var cachedInbox: ImageVector? = null

val Icons.Filled.Inbox: ImageVector
    get() = cachedInbox ?: ImageVector.Builder(
        name = "Filled.Inbox",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(19f, 3f)
            lineTo(4.99f, 3f)
            curveToRelative(-1.11f, 0f, -1.98f, 0.89f, -1.98f, 2f)
            lineTo(3f, 19f)
            curveToRelative(0f, 1.1f, 0.88f, 2f, 1.99f, 2f)
            lineTo(19f, 21f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            lineTo(21f, 5f)
            curveToRelative(0f, -1.11f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(19f, 15f)
            horizontalLineToRelative(-4f)
            curveToRelative(0f, 1.66f, -1.35f, 3f, -3f, 3f)
            reflectiveCurveToRelative(-3f, -1.34f, -3f, -3f)
            lineTo(4.99f, 15f)
            lineTo(4.99f, 5f)
            lineTo(19f, 5f)
            verticalLineToRelative(10f)
            close()
        }
    }.build().also { cachedInbox = it }
