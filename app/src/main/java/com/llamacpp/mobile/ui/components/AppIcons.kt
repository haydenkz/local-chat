package com.llamacpp.mobile.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight 24dp Lucide-style stroke icons (zero dependency on the 72 MB
 * `material-icons-extended` artifact). Every icon uses a uniform 1.85dp stroke
 * with rounded caps and joins for crisp visual coherence across the app.
 */
object AppIcons {

    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.85f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    private fun fillIcon(
        name: String,
        fillType: PathFillType = PathFillType.NonZero,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = fillType,
            pathBuilder = block,
        )
    }.build()

    val Menu: ImageVector by lazy {
        strokeIcon("Menu") {
            moveTo(4f, 7f); horizontalLineTo(20f)
            moveTo(4f, 12f); horizontalLineTo(20f)
            moveTo(4f, 17f); horizontalLineTo(15f)
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            moveTo(19f, 12f); horizontalLineTo(5f)
            moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            moveTo(12f, 5f); verticalLineTo(19f)
            moveTo(5f, 12f); horizontalLineTo(19f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            moveTo(18f, 6f); lineTo(6f, 18f)
            moveTo(6f, 6f); lineTo(18f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check", strokeWidth = 2.1f) {
            moveTo(20f, 6.5f); lineTo(9.5f, 17f); lineTo(4.5f, 12f)
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle") {
            moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 12f, 3f)
            arcTo(9f, 9f, 0f, false, true, 21f, 12f); close()
            moveTo(8.5f, 12.2f); lineTo(10.8f, 14.5f); lineTo(15.8f, 9.5f)
        }
    }

    val AlertCircle: ImageVector by lazy {
        strokeIcon("AlertCircle") {
            moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 12f, 3f)
            arcTo(9f, 9f, 0f, false, true, 21f, 12f); close()
            moveTo(12f, 8f); verticalLineTo(12.5f)
            moveTo(12f, 16f); horizontalLineTo(12.01f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
        }
    }

    val ArrowUp: ImageVector by lazy {
        strokeIcon("ArrowUp", strokeWidth = 2.1f) {
            moveTo(12f, 19f); verticalLineTo(5f)
            moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
        }
    }

    val ArrowDown: ImageVector by lazy {
        strokeIcon("ArrowDown", strokeWidth = 2.0f) {
            moveTo(12f, 5f); verticalLineTo(19f)
            moveTo(6f, 13f); lineTo(12f, 19f); lineTo(18f, 13f)
        }
    }

    val Stop: ImageVector by lazy {
        fillIcon("Stop") {
            moveTo(7.5f, 6f); horizontalLineTo(16.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18f, 7.5f)
            verticalLineTo(16.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 16.5f, 18f)
            horizontalLineTo(7.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 6f, 16.5f)
            verticalLineTo(7.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 7.5f, 6f); close()
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            moveTo(20f, 11f); arcTo(8f, 8f, 0f, true, false, 18.3f, 16.5f)
            moveTo(20f, 4f); verticalLineTo(11f); horizontalLineTo(13f)
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            moveTo(9f, 9f); horizontalLineTo(19f)
            arcTo(2f, 2f, 0f, false, true, 21f, 11f); verticalLineTo(19f)
            arcTo(2f, 2f, 0f, false, true, 19f, 21f); horizontalLineTo(9f)
            arcTo(2f, 2f, 0f, false, true, 7f, 19f); verticalLineTo(11f)
            arcTo(2f, 2f, 0f, false, true, 9f, 9f); close()
            moveTo(5f, 15f); horizontalLineTo(4f)
            arcTo(2f, 2f, 0f, false, true, 2f, 13f); verticalLineTo(5f)
            arcTo(2f, 2f, 0f, false, true, 4f, 3f); horizontalLineTo(12f)
            arcTo(2f, 2f, 0f, false, true, 14f, 5f); verticalLineTo(6f)
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            moveTo(16.5f, 3.5f); arcTo(2.12f, 2.12f, 0f, false, true, 19.5f, 6.5f)
            lineTo(8.5f, 17.5f); lineTo(4f, 19f); lineTo(5.5f, 14.5f); close()
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            moveTo(4f, 6f); horizontalLineTo(20f)
            moveTo(9f, 6f); verticalLineTo(4f); horizontalLineTo(15f); verticalLineTo(6f)
            moveTo(6f, 6f); lineTo(7f, 19f)
            arcTo(2f, 2f, 0f, false, false, 9f, 21f); horizontalLineTo(15f)
            arcTo(2f, 2f, 0f, false, false, 17f, 19f); lineTo(18f, 6f)
            moveTo(10f, 11f); verticalLineTo(16f)
            moveTo(14f, 11f); verticalLineTo(16f)
        }
    }

    val Share: ImageVector by lazy {
        strokeIcon("Share") {
            moveTo(4f, 12f); verticalLineTo(19f)
            arcTo(2f, 2f, 0f, false, false, 6f, 21f); horizontalLineTo(18f)
            arcTo(2f, 2f, 0f, false, false, 20f, 19f); verticalLineTo(12f)
            moveTo(16f, 7f); lineTo(12f, 3f); lineTo(8f, 7f)
            moveTo(12f, 3f); verticalLineTo(15f)
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            moveTo(18.5f, 11f); arcTo(7.5f, 7.5f, 0f, true, true, 11f, 3.5f)
            arcTo(7.5f, 7.5f, 0f, false, true, 18.5f, 11f); close()
            moveTo(20.5f, 20.5f); lineTo(16.4f, 16.4f)
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            moveTo(4f, 7f); horizontalLineTo(10f)
            moveTo(14f, 7f); horizontalLineTo(20f)
            moveTo(10f, 5f); verticalLineTo(9f)
            moveTo(4f, 12f); horizontalLineTo(14f)
            moveTo(18f, 12f); horizontalLineTo(20f)
            moveTo(14f, 10f); verticalLineTo(14f)
            moveTo(4f, 17f); horizontalLineTo(8f)
            moveTo(12f, 17f); horizontalLineTo(20f)
            moveTo(8f, 15f); verticalLineTo(19f)
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 12f, 9f)
            arcTo(3f, 3f, 0f, false, true, 15f, 12f); close()
            moveTo(19.4f, 15f)
            arcTo(1.65f, 1.65f, 0f, false, false, 19.73f, 16.82f)
            lineTo(19.79f, 16.88f)
            arcTo(2f, 2f, 0f, true, true, 16.96f, 19.71f)
            lineTo(16.9f, 19.65f)
            arcTo(1.65f, 1.65f, 0f, false, false, 15.08f, 19.32f)
            arcTo(1.65f, 1.65f, 0f, false, false, 14.08f, 20.83f)
            verticalLineTo(21f)
            arcTo(2f, 2f, 0f, true, true, 10.08f, 21f)
            verticalLineTo(20.91f)
            arcTo(1.65f, 1.65f, 0f, false, false, 9f, 19.4f)
            arcTo(1.65f, 1.65f, 0f, false, false, 7.18f, 19.73f)
            lineTo(7.12f, 19.79f)
            arcTo(2f, 2f, 0f, true, true, 4.29f, 16.96f)
            lineTo(4.35f, 16.9f)
            arcTo(1.65f, 1.65f, 0f, false, false, 4.68f, 15.08f)
            arcTo(1.65f, 1.65f, 0f, false, false, 3.17f, 14.08f)
            horizontalLineTo(3f)
            arcTo(2f, 2f, 0f, true, true, 3f, 10.08f)
            horizontalLineTo(3.09f)
            arcTo(1.65f, 1.65f, 0f, false, false, 4.6f, 9f)
            arcTo(1.65f, 1.65f, 0f, false, false, 4.27f, 7.18f)
            lineTo(4.21f, 7.12f)
            arcTo(2f, 2f, 0f, true, true, 7.04f, 4.29f)
            lineTo(7.1f, 4.35f)
            arcTo(1.65f, 1.65f, 0f, false, false, 8.92f, 4.68f)
            horizontalLineTo(9f)
            arcTo(1.65f, 1.65f, 0f, false, false, 10f, 3.17f)
            verticalLineTo(3f)
            arcTo(2f, 2f, 0f, true, true, 14f, 3f)
            verticalLineTo(3.09f)
            arcTo(1.65f, 1.65f, 0f, false, false, 15f, 4.6f)
            arcTo(1.65f, 1.65f, 0f, false, false, 16.82f, 4.27f)
            lineTo(16.88f, 4.21f)
            arcTo(2f, 2f, 0f, true, true, 19.71f, 7.04f)
            lineTo(19.65f, 7.1f)
            arcTo(1.65f, 1.65f, 0f, false, false, 19.32f, 8.92f)
            verticalLineTo(9f)
            arcTo(1.65f, 1.65f, 0f, false, false, 20.83f, 10f)
            horizontalLineTo(21f)
            arcTo(2f, 2f, 0f, true, true, 21f, 14f)
            horizontalLineTo(20.91f)
            arcTo(1.65f, 1.65f, 0f, false, false, 19.4f, 15f); close()
        }
    }

    val Server: ImageVector by lazy {
        strokeIcon("Server") {
            moveTo(4f, 4f); horizontalLineTo(20f)
            arcTo(2f, 2f, 0f, false, true, 22f, 6f); verticalLineTo(9f)
            arcTo(2f, 2f, 0f, false, true, 20f, 11f); horizontalLineTo(4f)
            arcTo(2f, 2f, 0f, false, true, 2f, 9f); verticalLineTo(6f)
            arcTo(2f, 2f, 0f, false, true, 4f, 4f); close()
            moveTo(4f, 13f); horizontalLineTo(20f)
            arcTo(2f, 2f, 0f, false, true, 22f, 15f); verticalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 20f, 20f); horizontalLineTo(4f)
            arcTo(2f, 2f, 0f, false, true, 2f, 18f); verticalLineTo(15f)
            arcTo(2f, 2f, 0f, false, true, 4f, 13f); close()
            moveTo(6f, 7.5f); horizontalLineTo(6.01f)
            moveTo(6f, 16.5f); horizontalLineTo(6.01f)
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            moveTo(2f, 12f); curveTo(4.5f, 7.2f, 8f, 5.5f, 12f, 5.5f)
            curveTo(16f, 5.5f, 19.5f, 7.2f, 22f, 12f)
            curveTo(19.5f, 16.8f, 16f, 18.5f, 12f, 18.5f)
            curveTo(8f, 18.5f, 4.5f, 16.8f, 2f, 12f); close()
            moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 12f, 9f)
            arcTo(3f, 3f, 0f, false, true, 15f, 12f); close()
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            moveTo(3f, 3f); lineTo(21f, 21f)
            moveTo(10.5f, 10.6f); arcTo(2.5f, 2.5f, 0f, false, false, 13.4f, 13.5f)
            moveTo(9.9f, 5.8f); curveTo(10.6f, 5.6f, 11.3f, 5.5f, 12f, 5.5f)
            curveTo(16f, 5.5f, 19.5f, 7.2f, 22f, 12f)
            curveTo(21.1f, 13.7f, 19.9f, 15.1f, 18.5f, 16.1f)
            moveTo(6.3f, 7.3f); curveTo(4.6f, 8.5f, 3.2f, 10f, 2f, 12f)
            curveTo(4.5f, 16.8f, 8f, 18.5f, 12f, 18.5f)
            curveTo(13.5f, 18.5f, 15f, 18.1f, 16.3f, 17.5f)
        }
    }

    val Image: ImageVector by lazy {
        strokeIcon("Image") {
            moveTo(5f, 4f); horizontalLineTo(19f)
            arcTo(2f, 2f, 0f, false, true, 21f, 6f); verticalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 19f, 20f); horizontalLineTo(5f)
            arcTo(2f, 2f, 0f, false, true, 3f, 18f); verticalLineTo(6f)
            arcTo(2f, 2f, 0f, false, true, 5f, 4f); close()
            moveTo(9.5f, 9.5f); arcTo(1.2f, 1.2f, 0f, true, true, 8.3f, 8.3f)
            arcTo(1.2f, 1.2f, 0f, false, true, 9.5f, 9.5f); close()
            moveTo(21f, 15.5f); lineTo(16f, 10.5f); lineTo(6f, 20f)
        }
    }

    val Paperclip: ImageVector by lazy {
        strokeIcon("Paperclip") {
            moveTo(21f, 11.5f); lineTo(12.1f, 20.4f)
            arcTo(5.5f, 5.5f, 0f, false, true, 4.3f, 12.6f)
            lineTo(13.2f, 3.7f)
            arcTo(3.7f, 3.7f, 0f, false, true, 18.4f, 8.9f)
            lineTo(9.5f, 17.8f)
            arcTo(1.8f, 1.8f, 0f, false, true, 7f, 15.3f)
            lineTo(15f, 7.3f)
        }
    }

    val Wrench: ImageVector by lazy {
        strokeIcon("Wrench") {
            moveTo(14.7f, 6.3f)
            lineTo(17.7f, 9.3f)
            lineTo(20.6f, 6.4f)
            arcTo(5.5f, 5.5f, 0f, false, true, 13.1f, 13.9f)
            lineTo(6.7f, 20.3f)
            arcTo(2.12f, 2.12f, 0f, false, true, 3.7f, 17.3f)
            lineTo(10.1f, 10.9f)
            arcTo(5.5f, 5.5f, 0f, false, true, 17.6f, 3.4f)
            lineTo(14.7f, 6.3f)
            close()
        }
    }

    val Spark: ImageVector by lazy {
        strokeIcon("Spark") {
            moveTo(12f, 3f); curveTo(12f, 8f, 16f, 12f, 21f, 12f)
            curveTo(16f, 12f, 12f, 16f, 12f, 21f)
            curveTo(12f, 16f, 8f, 12f, 3f, 12f)
            curveTo(8f, 12f, 12f, 8f, 12f, 3f); close()
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("Globe") {
            moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 12f, 3f)
            arcTo(9f, 9f, 0f, false, true, 21f, 12f); close()
            moveTo(3.2f, 12f); horizontalLineTo(20.8f)
            moveTo(12f, 3f); curveTo(14.6f, 5.7f, 16f, 8.8f, 16f, 12f)
            curveTo(16f, 15.2f, 14.6f, 18.3f, 12f, 21f)
            curveTo(9.4f, 18.3f, 8f, 15.2f, 8f, 12f)
            curveTo(8f, 8.8f, 9.4f, 5.7f, 12f, 3f)
        }
    }

    val Terminal: ImageVector by lazy {
        strokeIcon("Terminal") {
            moveTo(5f, 7f); lineTo(10f, 12f); lineTo(5f, 17f)
            moveTo(12f, 17f); horizontalLineTo(19f)
        }
    }

    val FileText: ImageVector by lazy {
        strokeIcon("FileText") {
            moveTo(14f, 3f); horizontalLineTo(7f)
            arcTo(2f, 2f, 0f, false, false, 5f, 5f); verticalLineTo(19f)
            arcTo(2f, 2f, 0f, false, false, 7f, 21f); horizontalLineTo(17f)
            arcTo(2f, 2f, 0f, false, false, 19f, 19f); verticalLineTo(8f); close()
            moveTo(14f, 3f); verticalLineTo(8f); horizontalLineTo(19f)
            moveTo(9f, 13f); horizontalLineTo(15f)
            moveTo(9f, 17f); horizontalLineTo(13f)
        }
    }

    val Cloud: ImageVector by lazy {
        strokeIcon("Cloud") {
            moveTo(17.5f, 19f); horizontalLineTo(7f)
            arcTo(4.5f, 4.5f, 0f, false, true, 6.2f, 10.1f)
            arcTo(6f, 6f, 0f, false, true, 17.8f, 11.2f)
            arcTo(3.9f, 3.9f, 0f, false, true, 17.5f, 19f); close()
        }
    }

    val Book: ImageVector by lazy {
        strokeIcon("Book") {
            moveTo(4f, 5.5f); curveTo(4f, 4.7f, 4.7f, 4f, 5.5f, 4f)
            horizontalLineTo(10f); curveTo(11.1f, 4f, 12f, 4.9f, 12f, 6f)
            verticalLineTo(20f); curveTo(12f, 19.2f, 11.3f, 18.5f, 10.5f, 18.5f)
            horizontalLineTo(4f); close()
            moveTo(20f, 5.5f); curveTo(20f, 4.7f, 19.3f, 4f, 18.5f, 4f)
            horizontalLineTo(14f); curveTo(12.9f, 4f, 12f, 4.9f, 12f, 6f)
            verticalLineTo(20f); curveTo(12f, 19.2f, 12.7f, 18.5f, 13.5f, 18.5f)
            horizontalLineTo(20f); close()
        }
    }

    val Calculator: ImageVector by lazy {
        strokeIcon("Calculator") {
            moveTo(6f, 3f); horizontalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 20f, 5f); verticalLineTo(19f)
            arcTo(2f, 2f, 0f, false, true, 18f, 21f); horizontalLineTo(6f)
            arcTo(2f, 2f, 0f, false, true, 4f, 19f); verticalLineTo(5f)
            arcTo(2f, 2f, 0f, false, true, 6f, 3f); close()
            moveTo(8f, 7f); horizontalLineTo(16f)
            moveTo(8f, 12f); horizontalLineTo(8.01f)
            moveTo(12f, 12f); horizontalLineTo(12.01f)
            moveTo(16f, 12f); horizontalLineTo(16.01f)
            moveTo(8f, 16f); horizontalLineTo(8.01f)
            moveTo(12f, 16f); horizontalLineTo(12.01f)
            moveTo(16f, 16f); horizontalLineTo(16.01f)
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("Clock") {
            moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 12f, 3f)
            arcTo(9f, 9f, 0f, false, true, 21f, 12f); close()
            moveTo(12f, 7f); verticalLineTo(12f); lineTo(15.5f, 14f)
        }
    }

    val Activity: ImageVector by lazy {
        strokeIcon("Activity") {
            moveTo(3f, 12f); horizontalLineTo(7f); lineTo(10f, 5f)
            lineTo(14f, 19f); lineTo(17f, 12f); horizontalLineTo(21f)
        }
    }

    val ExternalLink: ImageVector by lazy {
        strokeIcon("ExternalLink") {
            moveTo(14f, 4f); horizontalLineTo(20f); verticalLineTo(10f)
            moveTo(10f, 14f); lineTo(20f, 4f)
            moveTo(18f, 14f); verticalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 16f, 20f); horizontalLineTo(6f)
            arcTo(2f, 2f, 0f, false, true, 4f, 18f); verticalLineTo(8f)
            arcTo(2f, 2f, 0f, false, true, 6f, 6f); horizontalLineTo(10f)
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            moveTo(12f, 4f); verticalLineTo(15f)
            moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
            moveTo(5f, 20f); horizontalLineTo(19f)
        }
    }
}
