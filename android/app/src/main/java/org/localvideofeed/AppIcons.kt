package org.localvideofeed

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
 * Bespoke hairline geometric vector iconography (SF Symbols / Lucide aesthetic).
 * Unified 24x24 optical grid, 1.55dp stroke, round caps & joins.
 */
internal object AppIcons {
    private val Ink = SolidColor(Color.White)
    private const val S = 1.55f

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.stroke(
        width: Float = S,
        alpha: Float = 1f,
        pathData: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = Ink,
            strokeAlpha = alpha,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathData
        )
    }

    private fun ImageVector.Builder.filled(
        alpha: Float = 1f,
        pathData: PathBuilder.() -> Unit
    ) {
        path(
            fill = Ink,
            fillAlpha = alpha,
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathData
        )
    }

    val Discover: ImageVector by lazy {
        icon("Discover") {
            stroke {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
            }
            stroke {
                moveTo(10.2f, 8.8f)
                lineTo(15.6f, 12f)
                lineTo(10.2f, 15.2f)
                close()
            }
        }
    }

    val DiscoverActive: ImageVector by lazy {
        icon("DiscoverActive") {
            filled(0.18f) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
            }
            stroke {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
            }
            filled {
                moveTo(10.1f, 8.6f)
                lineTo(15.8f, 12f)
                lineTo(10.1f, 15.4f)
                close()
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        icon("Bookmark") {
            stroke {
                moveTo(6.5f, 4.75f)
                arcTo(1.75f, 1.75f, 0f, false, true, 8.25f, 3f)
                horizontalLineTo(15.75f)
                arcTo(1.75f, 1.75f, 0f, false, true, 17.5f, 4.75f)
                verticalLineTo(20.2f)
                lineTo(12f, 16.6f)
                lineTo(6.5f, 20.2f)
                close()
            }
        }
    }

    val BookmarkActive: ImageVector by lazy {
        icon("BookmarkActive") {
            filled {
                moveTo(6.5f, 4.75f)
                arcTo(1.75f, 1.75f, 0f, false, true, 8.25f, 3f)
                horizontalLineTo(15.75f)
                arcTo(1.75f, 1.75f, 0f, false, true, 17.5f, 4.75f)
                verticalLineTo(20.2f)
                lineTo(12f, 16.6f)
                lineTo(6.5f, 20.2f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            stroke {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 4.2f, 8.7f)
            }
            stroke {
                moveTo(4f, 4.8f)
                verticalLineTo(8.9f)
                horizontalLineTo(8.1f)
            }
            stroke {
                moveTo(12f, 7.8f)
                verticalLineTo(12.2f)
                lineTo(15f, 14f)
            }
        }
    }

    val HistoryActive: ImageVector by lazy {
        icon("HistoryActive") {
            filled(0.16f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
            }
            stroke(1.7f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 4.2f, 8.7f)
            }
            stroke(1.7f) {
                moveTo(4f, 4.8f)
                verticalLineTo(8.9f)
                horizontalLineTo(8.1f)
            }
            stroke(1.7f) {
                moveTo(12f, 7.8f)
                verticalLineTo(12.2f)
                lineTo(15f, 14f)
            }
        }
    }

    val Library: ImageVector by lazy {
        icon("Library") {
            stroke {
                moveTo(4f, 8.5f)
                arcTo(2f, 2f, 0f, false, true, 6f, 6.5f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 8.5f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
            }
            stroke {
                moveTo(7.5f, 3.5f)
                horizontalLineTo(16.5f)
            }
            stroke {
                moveTo(10.5f, 10.7f)
                lineTo(14.8f, 13.25f)
                lineTo(10.5f, 15.8f)
                close()
            }
        }
    }

    val LibraryActive: ImageVector by lazy {
        icon("LibraryActive") {
            filled(0.18f) {
                moveTo(4f, 8.5f)
                arcTo(2f, 2f, 0f, false, true, 6f, 6.5f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 8.5f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
            }
            stroke {
                moveTo(4f, 8.5f)
                arcTo(2f, 2f, 0f, false, true, 6f, 6.5f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 8.5f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
            }
            stroke {
                moveTo(7.5f, 3.5f)
                horizontalLineTo(16.5f)
            }
            filled {
                moveTo(10.3f, 10.5f)
                lineTo(15f, 13.25f)
                lineTo(10.3f, 16f)
                close()
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            filled {
                moveTo(8.2f, 5.6f)
                curveTo(7.4f, 5.15f, 6.5f, 5.72f, 6.5f, 6.65f)
                verticalLineTo(17.35f)
                curveTo(6.5f, 18.28f, 7.4f, 18.85f, 8.2f, 18.4f)
                lineTo(17.7f, 13.05f)
                curveTo(18.5f, 12.6f, 18.5f, 11.4f, 17.7f, 10.95f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            filled {
                moveTo(7.2f, 5.8f)
                arcTo(1.2f, 1.2f, 0f, false, true, 9.6f, 5.8f)
                verticalLineTo(18.2f)
                arcTo(1.2f, 1.2f, 0f, false, true, 7.2f, 18.2f)
                close()
                moveTo(14.4f, 5.8f)
                arcTo(1.2f, 1.2f, 0f, false, true, 16.8f, 5.8f)
                verticalLineTo(18.2f)
                arcTo(1.2f, 1.2f, 0f, false, true, 14.4f, 18.2f)
                close()
            }
        }
    }

    val Heart: ImageVector by lazy {
        icon("Heart") {
            stroke {
                moveTo(12f, 19.6f)
                curveTo(12f, 19.6f, 4.2f, 14.7f, 4.2f, 9.3f)
                curveTo(4.2f, 6.6f, 6.3f, 4.6f, 8.8f, 4.6f)
                curveTo(10.3f, 4.6f, 11.4f, 5.4f, 12f, 6.4f)
                curveTo(12.6f, 5.4f, 13.7f, 4.6f, 15.2f, 4.6f)
                curveTo(17.7f, 4.6f, 19.8f, 6.6f, 19.8f, 9.3f)
                curveTo(19.8f, 14.7f, 12f, 19.6f, 12f, 19.6f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        icon("HeartFilled") {
            filled {
                moveTo(12f, 19.8f)
                curveTo(12f, 19.8f, 4f, 14.8f, 4f, 9.2f)
                curveTo(4f, 6.4f, 6.2f, 4.4f, 8.8f, 4.4f)
                curveTo(10.35f, 4.4f, 11.45f, 5.2f, 12f, 6.25f)
                curveTo(12.55f, 5.2f, 13.65f, 4.4f, 15.2f, 4.4f)
                curveTo(17.8f, 4.4f, 20f, 6.4f, 20f, 9.2f)
                curveTo(20f, 14.8f, 12f, 19.8f, 12f, 19.8f)
                close()
            }
        }
    }

    val More: ImageVector by lazy {
        icon("More") {
            filled {
                moveTo(5.8f, 12f)
                arcTo(1.25f, 1.25f, 0f, true, true, 5.79f, 12f)
                moveTo(12f, 12f)
                arcTo(1.25f, 1.25f, 0f, true, true, 11.99f, 12f)
                moveTo(18.2f, 12f)
                arcTo(1.25f, 1.25f, 0f, true, true, 18.19f, 12f)
            }
        }
    }

    val Rewind: ImageVector by lazy {
        icon("Rewind") {
            stroke {
                moveTo(11.2f, 7.2f)
                lineTo(5.2f, 12f)
                lineTo(11.2f, 16.8f)
            }
            stroke {
                moveTo(17.8f, 7.2f)
                lineTo(11.8f, 12f)
                lineTo(17.8f, 16.8f)
            }
        }
    }

    val Forward: ImageVector by lazy {
        icon("Forward") {
            stroke {
                moveTo(6.2f, 7.2f)
                lineTo(12.2f, 12f)
                lineTo(6.2f, 16.8f)
            }
            stroke {
                moveTo(12.8f, 7.2f)
                lineTo(18.8f, 12f)
                lineTo(12.8f, 16.8f)
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        icon("Fullscreen") {
            stroke {
                moveTo(4.5f, 9f)
                verticalLineTo(5.8f)
                arcTo(1.3f, 1.3f, 0f, false, true, 5.8f, 4.5f)
                horizontalLineTo(9f)
                moveTo(15f, 4.5f)
                horizontalLineTo(18.2f)
                arcTo(1.3f, 1.3f, 0f, false, true, 19.5f, 5.8f)
                verticalLineTo(9f)
                moveTo(19.5f, 15f)
                verticalLineTo(18.2f)
                arcTo(1.3f, 1.3f, 0f, false, true, 18.2f, 19.5f)
                horizontalLineTo(15f)
                moveTo(9f, 19.5f)
                horizontalLineTo(5.8f)
                arcTo(1.3f, 1.3f, 0f, false, true, 4.5f, 18.2f)
                verticalLineTo(15f)
            }
        }
    }

    val FullscreenExit: ImageVector by lazy {
        icon("FullscreenExit") {
            stroke {
                moveTo(9f, 4.5f)
                verticalLineTo(7.7f)
                arcTo(1.3f, 1.3f, 0f, false, true, 7.7f, 9f)
                horizontalLineTo(4.5f)
                moveTo(19.5f, 9f)
                horizontalLineTo(16.3f)
                arcTo(1.3f, 1.3f, 0f, false, true, 15f, 7.7f)
                verticalLineTo(4.5f)
                moveTo(15f, 19.5f)
                verticalLineTo(16.3f)
                arcTo(1.3f, 1.3f, 0f, false, true, 16.3f, 15f)
                horizontalLineTo(19.5f)
                moveTo(4.5f, 15f)
                horizontalLineTo(7.7f)
                arcTo(1.3f, 1.3f, 0f, false, true, 9f, 16.3f)
                verticalLineTo(19.5f)
            }
        }
    }

    val AspectFit: ImageVector by lazy {
        icon("AspectFit") {
            stroke {
                moveTo(3.5f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5.5f, 5f)
                horizontalLineTo(18.5f)
                arcTo(2f, 2f, 0f, false, true, 20.5f, 7f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 18.5f, 19f)
                horizontalLineTo(5.5f)
                arcTo(2f, 2f, 0f, false, true, 3.5f, 17f)
                close()
            }
            stroke {
                moveTo(7.2f, 10.5f)
                verticalLineTo(8.5f)
                horizontalLineTo(9.2f)
                moveTo(16.8f, 13.5f)
                verticalLineTo(15.5f)
                horizontalLineTo(14.8f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        icon("Sliders") {
            stroke {
                moveTo(4f, 8f)
                horizontalLineTo(9f)
                moveTo(13f, 8f)
                horizontalLineTo(20f)
                moveTo(4f, 16f)
                horizontalLineTo(14f)
                moveTo(18f, 16f)
                horizontalLineTo(20f)
            }
            stroke {
                moveTo(11f, 6f)
                arcTo(2f, 2f, 0f, true, true, 10.99f, 6f)
                close()
                moveTo(16f, 14f)
                arcTo(2f, 2f, 0f, true, true, 15.99f, 14f)
                close()
            }
        }
    }

    val Subtitles: ImageVector by lazy {
        icon("Subtitles") {
            stroke {
                moveTo(3.5f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5.5f, 5f)
                horizontalLineTo(18.5f)
                arcTo(2f, 2f, 0f, false, true, 20.5f, 7f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 18.5f, 19f)
                horizontalLineTo(5.5f)
                arcTo(2f, 2f, 0f, false, true, 3.5f, 17f)
                close()
            }
            stroke {
                moveTo(7.5f, 13.2f)
                horizontalLineTo(12.5f)
                moveTo(15f, 13.2f)
                horizontalLineTo(16.5f)
                moveTo(7.5f, 16f)
                horizontalLineTo(10f)
                moveTo(12.5f, 16f)
                horizontalLineTo(16.5f)
            }
        }
    }

    val Pip: ImageVector by lazy {
        icon("Pip") {
            stroke {
                moveTo(3.5f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5.5f, 5f)
                horizontalLineTo(18.5f)
                arcTo(2f, 2f, 0f, false, true, 20.5f, 7f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 18.5f, 19f)
                horizontalLineTo(5.5f)
                arcTo(2f, 2f, 0f, false, true, 3.5f, 17f)
                close()
            }
            stroke {
                moveTo(12f, 12.2f)
                arcTo(1f, 1f, 0f, false, true, 13f, 11.2f)
                horizontalLineTo(16.8f)
                arcTo(1f, 1f, 0f, false, true, 17.8f, 12.2f)
                verticalLineTo(15.2f)
                arcTo(1f, 1f, 0f, false, true, 16.8f, 16.2f)
                horizontalLineTo(13f)
                arcTo(1f, 1f, 0f, false, true, 12f, 15.2f)
                close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            stroke {
                moveTo(6f, 12f)
                arcTo(2f, 2f, 0f, false, true, 8f, 10f)
                horizontalLineTo(16f)
                arcTo(2f, 2f, 0f, false, true, 18f, 12f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 16f, 20f)
                horizontalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 6f, 18f)
                close()
            }
            stroke {
                moveTo(8.5f, 10f)
                verticalLineTo(7.5f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 7.5f)
                verticalLineTo(10f)
            }
        }
    }

    val Unlock: ImageVector by lazy {
        icon("Unlock") {
            stroke {
                moveTo(6f, 12f)
                arcTo(2f, 2f, 0f, false, true, 8f, 10f)
                horizontalLineTo(16f)
                arcTo(2f, 2f, 0f, false, true, 18f, 12f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 16f, 20f)
                horizontalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 6f, 18f)
                close()
            }
            stroke {
                moveTo(8.5f, 10f)
                verticalLineTo(7.5f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.2f, 6.2f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        icon("Eye") {
            stroke {
                moveTo(2.8f, 12f)
                curveTo(4.6f, 8.2f, 8f, 6.2f, 12f, 6.2f)
                curveTo(16f, 6.2f, 19.4f, 8.2f, 21.2f, 12f)
                curveTo(19.4f, 15.8f, 16f, 17.8f, 12f, 17.8f)
                curveTo(8f, 17.8f, 4.6f, 15.8f, 2.8f, 12f)
                close()
            }
            stroke {
                moveTo(12f, 9.5f)
                arcTo(2.5f, 2.5f, 0f, true, true, 11.99f, 9.5f)
                close()
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        icon("EyeOff") {
            stroke {
                moveTo(10.6f, 6.4f)
                curveTo(11.1f, 6.25f, 11.55f, 6.2f, 12f, 6.2f)
                curveTo(16f, 6.2f, 19.4f, 8.2f, 21.2f, 12f)
                curveTo(20.5f, 13.5f, 19.5f, 14.7f, 18.3f, 15.7f)
                moveTo(14.5f, 17.4f)
                curveTo(13.7f, 17.65f, 12.85f, 17.8f, 12f, 17.8f)
                curveTo(8f, 17.8f, 4.6f, 15.8f, 2.8f, 12f)
                curveTo(3.7f, 10.1f, 5.1f, 8.6f, 6.8f, 7.6f)
            }
            stroke {
                moveTo(4f, 4f)
                lineTo(20f, 20f)
            }
        }
    }

    val ArrowLeft: ImageVector by lazy {
        icon("ArrowLeft") {
            stroke {
                moveTo(19f, 12f)
                horizontalLineTo(5.5f)
                moveTo(11f, 6.5f)
                lineTo(5.5f, 12f)
                lineTo(11f, 17.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            stroke {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            stroke {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val ChevronUp: ImageVector by lazy {
        icon("ChevronUp") {
            stroke {
                moveTo(6.5f, 14.5f)
                lineTo(12f, 9f)
                lineTo(17.5f, 14.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            stroke {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            stroke {
                moveTo(19.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, true, 17.3f, 6.7f)
                lineTo(19.5f, 8.9f)
            }
            stroke {
                moveTo(19.5f, 4.8f)
                verticalLineTo(8.9f)
                horizontalLineTo(15.4f)
            }
        }
    }

    val Server: ImageVector by lazy {
        icon("Server") {
            stroke {
                moveTo(4f, 6.5f)
                arcTo(2f, 2f, 0f, false, true, 6f, 4.5f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 6.5f)
                verticalLineTo(9.5f)
                arcTo(2f, 2f, 0f, false, true, 18f, 11.5f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 9.5f)
                close()
            }
            stroke {
                moveTo(4f, 14.5f)
                arcTo(2f, 2f, 0f, false, true, 6f, 12.5f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 14.5f)
                verticalLineTo(17.5f)
                arcTo(2f, 2f, 0f, false, true, 18f, 19.5f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 17.5f)
                close()
            }
            filled {
                moveTo(7.6f, 8f)
                arcTo(0.85f, 0.85f, 0f, true, true, 7.59f, 8f)
                moveTo(7.6f, 16f)
                arcTo(0.85f, 0.85f, 0f, true, true, 7.59f, 16f)
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            stroke {
                moveTo(3.5f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5.5f, 5f)
                horizontalLineTo(9.5f)
                lineTo(11.4f, 7.2f)
                horizontalLineTo(18.5f)
                arcTo(2f, 2f, 0f, false, true, 20.5f, 9.2f)
                verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 18.5f, 19f)
                horizontalLineTo(5.5f)
                arcTo(2f, 2f, 0f, false, true, 3.5f, 17f)
                close()
            }
        }
    }

    val HardDrive: ImageVector by lazy {
        icon("HardDrive") {
            stroke {
                moveTo(3.5f, 14f)
                lineTo(6.2f, 6.6f)
                arcTo(2f, 2f, 0f, false, true, 8.1f, 5.2f)
                horizontalLineTo(15.9f)
                arcTo(2f, 2f, 0f, false, true, 17.8f, 6.6f)
                lineTo(20.5f, 14f)
            }
            stroke {
                moveTo(3.5f, 14f)
                horizontalLineTo(20.5f)
                verticalLineTo(17.2f)
                arcTo(1.8f, 1.8f, 0f, false, true, 18.7f, 19f)
                horizontalLineTo(5.3f)
                arcTo(1.8f, 1.8f, 0f, false, true, 3.5f, 17.2f)
                close()
            }
            filled {
                moveTo(16.6f, 16.5f)
                arcTo(0.85f, 0.85f, 0f, true, true, 16.59f, 16.5f)
            }
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            stroke {
                moveTo(9f, 8.5f)
                arcTo(3.5f, 3.5f, 0f, true, true, 8.99f, 8.5f)
                close()
            }
            stroke {
                moveTo(12.2f, 12f)
                horizontalLineTo(20f)
                moveTo(17f, 12f)
                verticalLineTo(14.8f)
                moveTo(19.6f, 12f)
                verticalLineTo(14.2f)
            }
        }
    }

    val Film: ImageVector by lazy {
        icon("Film") {
            stroke {
                moveTo(4f, 6f)
                arcTo(2f, 2f, 0f, false, true, 6f, 4f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 20f, 6f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
            }
            stroke {
                moveTo(8f, 4f)
                verticalLineTo(20f)
                moveTo(16f, 4f)
                verticalLineTo(20f)
                moveTo(4f, 9f)
                horizontalLineTo(8f)
                moveTo(4f, 15f)
                horizontalLineTo(8f)
                moveTo(16f, 9f)
                horizontalLineTo(20f)
                moveTo(16f, 15f)
                horizontalLineTo(20f)
            }
        }
    }

    val CleanSweep: ImageVector by lazy {
        icon("CleanSweep") {
            stroke {
                moveTo(12f, 3.5f)
                verticalLineTo(6.5f)
                moveTo(12f, 17.5f)
                verticalLineTo(20.5f)
                moveTo(3.5f, 12f)
                horizontalLineTo(6.5f)
                moveTo(17.5f, 12f)
                horizontalLineTo(20.5f)
                moveTo(6.4f, 6.4f)
                lineTo(8.4f, 8.4f)
                moveTo(15.6f, 15.6f)
                lineTo(17.6f, 17.6f)
                moveTo(17.6f, 6.4f)
                lineTo(15.6f, 8.4f)
                moveTo(8.4f, 15.6f)
                lineTo(6.4f, 17.6f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            stroke {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9.5f, 4.2f)
                horizontalLineTo(14.5f)
                moveTo(6.5f, 7f)
                lineTo(7.4f, 18.2f)
                arcTo(1.8f, 1.8f, 0f, false, false, 9.2f, 19.8f)
                horizontalLineTo(14.8f)
                arcTo(1.8f, 1.8f, 0f, false, false, 16.6f, 18.2f)
                lineTo(17.5f, 7f)
            }
        }
    }

    val Haptics: ImageVector by lazy {
        icon("Haptics") {
            stroke {
                moveTo(9f, 6f)
                arcTo(1.5f, 1.5f, 0f, false, true, 10.5f, 4.5f)
                horizontalLineTo(13.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 15f, 6f)
                verticalLineTo(18f)
                arcTo(1.5f, 1.5f, 0f, false, true, 13.5f, 19.5f)
                horizontalLineTo(10.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 9f, 18f)
                close()
            }
            stroke {
                moveTo(5.5f, 8.5f)
                verticalLineTo(15.5f)
                moveTo(18.5f, 8.5f)
                verticalLineTo(15.5f)
                moveTo(3f, 10.5f)
                verticalLineTo(13.5f)
                moveTo(21f, 10.5f)
                verticalLineTo(13.5f)
            }
        }
    }

    val Swap: ImageVector by lazy {
        icon("Swap") {
            stroke {
                moveTo(4.5f, 9f)
                horizontalLineTo(19.5f)
                moveTo(15.8f, 5.5f)
                lineTo(19.5f, 9f)
                lineTo(15.8f, 12.5f)
                moveTo(19.5f, 15f)
                horizontalLineTo(4.5f)
                moveTo(8.2f, 11.5f)
                lineTo(4.5f, 15f)
                lineTo(8.2f, 18.5f)
            }
        }
    }

    val Gesture: ImageVector by lazy {
        icon("Gesture") {
            stroke {
                moveTo(12f, 9.5f)
                arcTo(2.5f, 2.5f, 0f, true, true, 11.99f, 9.5f)
                close()
            }
            stroke(alpha = 0.65f) {
                moveTo(12f, 6f)
                arcTo(6f, 6f, 0f, true, true, 11.99f, 6f)
                close()
            }
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            stroke {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
            }
            stroke {
                moveTo(12f, 11.2f)
                verticalLineTo(16f)
            }
            filled {
                moveTo(12f, 8.4f)
                arcTo(0.85f, 0.85f, 0f, true, true, 11.99f, 8.4f)
            }
        }
    }

    val Alert: ImageVector by lazy {
        icon("Alert") {
            stroke {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                close()
            }
            stroke {
                moveTo(12f, 8.2f)
                verticalLineTo(12.8f)
            }
            filled {
                moveTo(12f, 15.8f)
                arcTo(0.85f, 0.85f, 0f, true, true, 11.99f, 15.8f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            stroke(1.8f) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.8f, 7.5f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        icon("Sun") {
            stroke {
                moveTo(12f, 8.5f)
                arcTo(3.5f, 3.5f, 0f, true, true, 11.99f, 8.5f)
                close()
            }
            stroke {
                moveTo(12f, 3.5f)
                verticalLineTo(5.5f)
                moveTo(12f, 18.5f)
                verticalLineTo(20.5f)
                moveTo(3.5f, 12f)
                horizontalLineTo(5.5f)
                moveTo(18.5f, 12f)
                horizontalLineTo(20.5f)
                moveTo(6f, 6f)
                lineTo(7.4f, 7.4f)
                moveTo(16.6f, 16.6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(16.6f, 7.4f)
                moveTo(7.4f, 16.6f)
                lineTo(6f, 18f)
            }
        }
    }

    val Volume: ImageVector by lazy {
        icon("Volume") {
            stroke {
                moveTo(4.5f, 9.5f)
                horizontalLineTo(8.2f)
                lineTo(13f, 5.5f)
                verticalLineTo(18.5f)
                lineTo(8.2f, 14.5f)
                horizontalLineTo(4.5f)
                close()
            }
            stroke {
                moveTo(16.2f, 9.2f)
                curveTo(17.3f, 10.6f, 17.3f, 13.4f, 16.2f, 14.8f)
                moveTo(18.8f, 6.8f)
                curveTo(20.8f, 9.6f, 20.8f, 14.4f, 18.8f, 17.2f)
            }
        }
    }

    val VolumeMute: ImageVector by lazy {
        icon("VolumeMute") {
            stroke {
                moveTo(4.5f, 9.5f)
                horizontalLineTo(8.2f)
                lineTo(13f, 5.5f)
                verticalLineTo(18.5f)
                lineTo(8.2f, 14.5f)
                horizontalLineTo(4.5f)
                close()
            }
            stroke {
                moveTo(16.5f, 9.5f)
                lineTo(20.5f, 14.5f)
                moveTo(20.5f, 9.5f)
                lineTo(16.5f, 14.5f)
            }
        }
    }

    val AmbientGlow: ImageVector by lazy {
        icon("AmbientGlow") {
            stroke {
                moveTo(12f, 3f)
                curveTo(12.6f, 7.2f, 16.8f, 11.4f, 21f, 12f)
                curveTo(16.8f, 12.6f, 12.6f, 16.8f, 12f, 21f)
                curveTo(11.4f, 16.8f, 7.2f, 12.6f, 3f, 12f)
                curveTo(7.2f, 11.4f, 11.4f, 7.2f, 12f, 3f)
                close()
            }
            filled {
                moveTo(18.5f, 5.5f)
                arcTo(1f, 1f, 0f, true, true, 18.49f, 5.5f)
            }
        }
    }
}
