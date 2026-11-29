package com.bhaskar.tangle.presentation.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Precision optical-weight line icons (24x24 viewport, 1.75dp stroke)
 * tuned to Hanken Grotesk proportions.
 */
object TangleIcons {

    private const val STROKE_W = 1.75f

    val Inbox: ImageVector by lazy {
        ImageVector.Builder(
            name = "Inbox",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(22f, 12f)
            horizontalLineTo(16f)
            lineTo(14.5f, 15f)
            horizontalLineTo(9.5f)
            lineTo(8f, 12f)
            horizontalLineTo(2f)
            moveTo(5.45f, 5.11f)
            lineTo(2f, 12f)
            verticalLineTo(18f)
            arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 4.25f, 20.25f)
            horizontalLineTo(19.75f)
            arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 22f, 18f)
            verticalLineTo(12f)
            lineTo(18.55f, 5.11f)
            arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 16.54f, 3.85f)
            horizontalLineTo(7.46f)
            arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 5.45f, 5.11f)
            close()
        }.build()
    }

    val Layers: ImageVector by lazy {
        ImageVector.Builder(
            name = "Layers",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 2f)
            lineTo(2f, 7f)
            lineTo(12f, 12f)
            lineTo(22f, 7f)
            close()
            moveTo(2f, 12f)
            lineTo(12f, 17f)
            lineTo(22f, 12f)
            moveTo(2f, 17f)
            lineTo(12f, 22f)
            lineTo(22f, 17f)
        }.build()
    }

    val Plus: ImageVector by lazy {
        ImageVector.Builder(
            name = "Plus",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 5f)
            verticalLineTo(19f)
            moveTo(5f, 12f)
            horizontalLineTo(19f)
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder(
            name = "Close",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(18f, 6f)
            lineTo(6f, 18f)
            moveTo(6f, 6f)
            lineTo(18f, 18f)
        }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector.Builder(
            name = "Check",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(20f, 6f)
            lineTo(9f, 17f)
            lineTo(4f, 12f)
        }.build()
    }

    val ArrowUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowUp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 19f)
            verticalLineTo(5f)
            moveTo(5f, 12f)
            lineTo(12f, 5f)
            lineTo(19f, 12f)
        }.build()
    }

    val ArrowLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowLeft",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(19f, 12f)
            horizontalLineTo(5f)
            moveTo(12f, 19f)
            lineTo(5f, 12f)
            lineTo(12f, 5f)
        }.build()
    }

    val ArrowUpRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "ArrowUpRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7f, 17f)
            lineTo(17f, 7f)
            moveTo(7f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(17f)
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 18f)
            lineTo(15f, 12f)
            lineTo(9f, 6f)
        }.build()
    }

    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronDown",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6f, 9f)
            lineTo(12f, 15f)
            lineTo(18f, 9f)
        }.build()
    }

    val Paperclip: ImageVector by lazy {
        ImageVector.Builder(
            name = "Paperclip",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(21.44f, 11.05f)
            lineTo(12.25f, 20.24f)
            arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.76f, 11.75f)
            lineTo(12.95f, 2.56f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18.61f, 8.22f)
            lineTo(9.41f, 17.41f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6.59f, 14.59f)
            lineTo(15.07f, 6.1f)
        }.build()
    }

    val MoreHorizontal: ImageVector by lazy {
        ImageVector.Builder(
            name = "MoreHorizontal",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = SolidColor(Color.Black),
            stroke = null
        ) {
            moveTo(12f, 13.4f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 10.6f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12f, 13.4f)
            close()
            moveTo(18.5f, 13.4f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 18.5f, 10.6f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 18.5f, 13.4f)
            close()
            moveTo(5.5f, 13.4f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 5.5f, 10.6f)
            arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 5.5f, 13.4f)
            close()
        }.build()
    }

    val Copy: ImageVector by lazy {
        ImageVector.Builder(
            name = "Copy",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 9f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 11f, 7f)
            horizontalLineTo(19f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 9f)
            verticalLineTo(19f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 21f)
            horizontalLineTo(11f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9f, 19f)
            close()
            moveTo(5f, 15f)
            horizontalLineTo(4f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 13f)
            verticalLineTo(5f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4f, 3f)
            horizontalLineTo(12f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 14f, 5f)
            verticalLineTo(6f)
        }.build()
    }

    val Clipboard: ImageVector by lazy {
        ImageVector.Builder(
            name = "Clipboard",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(16f, 4f)
            horizontalLineTo(18f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20f, 6f)
            verticalLineTo(20f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18f, 22f)
            horizontalLineTo(6f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4f, 20f)
            verticalLineTo(6f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6f, 4f)
            horizontalLineTo(8f)
            moveTo(15f, 2f)
            horizontalLineTo(9f)
            arcTo(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 8f, 3f)
            verticalLineTo(5f)
            arcTo(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 9f, 6f)
            horizontalLineTo(15f)
            arcTo(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 16f, 5f)
            verticalLineTo(3f)
            arcTo(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 15f, 2f)
            close()
        }.build()
    }

    val FileText: ImageVector by lazy {
        ImageVector.Builder(
            name = "FileText",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(14f, 2f)
            horizontalLineTo(6f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 4f, 4f)
            verticalLineTo(20f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6f, 22f)
            horizontalLineTo(18f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 20f, 20f)
            verticalLineTo(8f)
            close()
            moveTo(14f, 2f)
            verticalLineTo(8f)
            horizontalLineTo(20f)
            moveTo(16f, 13f)
            horizontalLineTo(8f)
            moveTo(16f, 17f)
            horizontalLineTo(8f)
            moveTo(10f, 9f)
            horizontalLineTo(8f)
        }.build()
    }

    val MessageSquare: ImageVector by lazy {
        ImageVector.Builder(
            name = "MessageSquare",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(21f, 15f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 17f)
            horizontalLineTo(7f)
            lineTo(3f, 21f)
            verticalLineTo(5f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 3f)
            horizontalLineTo(19f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 5f)
            close()
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder(
            name = "Search",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(10.5f, 3.5f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 10.5f, 17.5f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 10.5f, 3.5f)
            close()
            moveTo(20.5f, 20.5f)
            lineTo(15.45f, 15.45f)
        }.build()
    }

    /**
     * Tangle's bespoke Ask mark: clean conversation frame housing three centered
     * micro-dots, echoing the DotField/DotPulse motif instead of sparkle clichés.
     */
    val Ask: ImageVector by lazy {
        ImageVector.Builder(
            name = "Ask",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(21f, 14f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 18.5f, 16.5f)
            horizontalLineTo(7.5f)
            lineTo(3.5f, 20.5f)
            verticalLineTo(5.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 6f, 3f)
            horizontalLineTo(18.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 5.5f)
            close()
        }.path(
            fill = SolidColor(Color.Black),
            stroke = null
        ) {
            moveTo(8.5f, 10.9f)
            arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 8.5f, 8.7f)
            arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 8.5f, 10.9f)
            close()
            moveTo(12.25f, 10.9f)
            arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12.25f, 8.7f)
            arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12.25f, 10.9f)
            close()
            moveTo(16f, 10.9f)
            arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 16f, 8.7f)
            arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 16f, 10.9f)
            close()
        }.build()
    }

    val SparkleChat: ImageVector get() = Ask

    val Grid: ImageVector by lazy {
        ImageVector.Builder(
            name = "Grid",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            val tiles = listOf(3.25f to 3.25f, 13.75f to 3.25f, 3.25f to 13.75f, 13.75f to 13.75f)
            val size = 7f
            val r = 1.75f
            for ((x, y) in tiles) {
                moveTo(x + r, y)
                horizontalLineTo(x + size - r)
                arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x + size, y + r)
                verticalLineTo(y + size - r)
                arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x + size - r, y + size)
                horizontalLineTo(x + r)
                arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x, y + size - r)
                verticalLineTo(y + r)
                arcTo(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, x + r, y)
                close()
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder(
            name = "Settings",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 15f)
            arcTo(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 9f)
            arcTo(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12f, 15f)
            close()
            moveTo(19.4f, 15f)
            arcTo(1.65f, 1.65f, 0f, false, false, 19.73f, 16.82f)
            lineTo(20f, 17f)
            arcTo(2f, 2f, 0f, false, true, 18.27f, 20f)
            lineTo(18.09f, 19.73f)
            arcTo(1.65f, 1.65f, 0f, false, false, 16.27f, 19.4f)
            arcTo(1.65f, 1.65f, 0f, false, false, 15f, 20.73f)
            verticalLineTo(21f)
            arcTo(2f, 2f, 0f, false, true, 11f, 21f)
            verticalLineTo(20.73f)
            arcTo(1.65f, 1.65f, 0f, false, false, 9.73f, 19.4f)
            arcTo(1.65f, 1.65f, 0f, false, false, 7.91f, 19.73f)
            lineTo(7.73f, 20f)
            arcTo(2f, 2f, 0f, false, true, 6f, 18.27f)
            lineTo(6.27f, 18.09f)
            arcTo(1.65f, 1.65f, 0f, false, false, 6.6f, 16.27f)
            arcTo(1.65f, 1.65f, 0f, false, false, 5.27f, 15f)
            horizontalLineTo(5f)
            arcTo(2f, 2f, 0f, false, true, 5f, 11f)
            horizontalLineTo(5.27f)
            arcTo(1.65f, 1.65f, 0f, false, false, 6.6f, 9.73f)
            arcTo(1.65f, 1.65f, 0f, false, false, 6.27f, 7.91f)
            lineTo(6f, 7.73f)
            arcTo(2f, 2f, 0f, false, true, 7.73f, 6f)
            lineTo(7.91f, 6.27f)
            arcTo(1.65f, 1.65f, 0f, false, false, 9.73f, 6.6f)
            arcTo(1.65f, 1.65f, 0f, false, false, 11f, 5.27f)
            verticalLineTo(5f)
            arcTo(2f, 2f, 0f, false, true, 15f, 5f)
            verticalLineTo(5.27f)
            arcTo(1.65f, 1.65f, 0f, false, false, 16.27f, 6.6f)
            arcTo(1.65f, 1.65f, 0f, false, false, 18.09f, 6.27f)
            lineTo(18.27f, 6f)
            arcTo(2f, 2f, 0f, false, true, 20f, 7.73f)
            lineTo(19.73f, 7.91f)
            arcTo(1.65f, 1.65f, 0f, false, false, 19.4f, 9.73f)
            arcTo(1.65f, 1.65f, 0f, false, false, 20.73f, 11f)
            horizontalLineTo(21f)
            arcTo(2f, 2f, 0f, false, true, 21f, 15f)
            horizontalLineTo(20.73f)
            arcTo(1.65f, 1.65f, 0f, false, false, 19.4f, 15f)
            close()
        }.build()
    }

    val Mic: ImageVector by lazy {
        ImageVector.Builder(
            name = "Mic",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 2f)
            arcTo(3f, 3f, 0f, false, false, 9f, 5f)
            verticalLineTo(11f)
            arcTo(3f, 3f, 0f, false, false, 15f, 11f)
            verticalLineTo(5f)
            arcTo(3f, 3f, 0f, false, false, 12f, 2f)
            close()
            moveTo(19f, 10f)
            verticalLineTo(11f)
            arcTo(7f, 7f, 0f, false, true, 5f, 11f)
            verticalLineTo(10f)
            moveTo(12f, 18f)
            verticalLineTo(22f)
            moveTo(8f, 22f)
            horizontalLineTo(16f)
        }.build()
    }

    val CircleAlert: ImageVector by lazy {
        ImageVector.Builder(
            name = "CircleAlert",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 22f)
            arcTo(10f, 10f, 0f, true, false, 12f, 2f)
            arcTo(10f, 10f, 0f, false, false, 12f, 22f)
            close()
            moveTo(12f, 8f)
            verticalLineTo(12f)
            moveTo(12f, 16f)
            horizontalLineTo(12.01f)
        }.build()
    }

    val Cpu: ImageVector by lazy {
        ImageVector.Builder(
            name = "Cpu",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6f, 4f)
            horizontalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 20f, 6f)
            verticalLineTo(18f)
            arcTo(2f, 2f, 0f, false, true, 18f, 20f)
            horizontalLineTo(6f)
            arcTo(2f, 2f, 0f, false, true, 4f, 18f)
            verticalLineTo(6f)
            arcTo(2f, 2f, 0f, false, true, 6f, 4f)
            close()
            moveTo(9f, 9f)
            horizontalLineTo(15f)
            verticalLineTo(15f)
            horizontalLineTo(9f)
            close()
            moveTo(9f, 2f)
            verticalLineTo(4f)
            moveTo(15f, 2f)
            verticalLineTo(4f)
            moveTo(9f, 20f)
            verticalLineTo(22f)
            moveTo(15f, 20f)
            verticalLineTo(22f)
            moveTo(20f, 9f)
            horizontalLineTo(22f)
            moveTo(20f, 15f)
            horizontalLineTo(22f)
            moveTo(2f, 9f)
            horizontalLineTo(4f)
            moveTo(2f, 15f)
            horizontalLineTo(4f)
        }.build()
    }

    val Wifi: ImageVector by lazy {
        ImageVector.Builder(
            name = "Wifi",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 12.55f)
            arcTo(11f, 11f, 0f, false, true, 19.08f, 12.55f)
            moveTo(1.42f, 9f)
            arcTo(16f, 16f, 0f, false, true, 22.58f, 9f)
            moveTo(8.53f, 16.11f)
            arcTo(6f, 6f, 0f, false, true, 15.48f, 16.11f)
            moveTo(12f, 20f)
            horizontalLineTo(12.01f)
        }.build()
    }

    val ExternalLink: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExternalLink",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(18f, 13f)
            verticalLineTo(19f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 21f)
            horizontalLineTo(5f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 19f)
            verticalLineTo(8f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 6f)
            horizontalLineTo(11f)
            moveTo(15f, 3f)
            horizontalLineTo(21f)
            verticalLineTo(9f)
            moveTo(10f, 14f)
            lineTo(21f, 3f)
        }.build()
    }

    val Globe: ImageVector by lazy {
        ImageVector.Builder(
            name = "Globe",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(22f, 12f)
            arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = true, 2f, 12f)
            arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = true, 22f, 12f)
            close()
            moveTo(2f, 12f)
            horizontalLineTo(22f)
            moveTo(12f, 2f)
            arcTo(12f, 10f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12f, 22f)
            arcTo(12f, 10f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12f, 2f)
        }.build()
    }

    val Calendar: ImageVector by lazy {
        ImageVector.Builder(
            name = "Calendar",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8f, 2f)
            verticalLineTo(6f)
            moveTo(16f, 2f)
            verticalLineTo(6f)
            moveTo(5f, 4f)
            horizontalLineTo(19f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21f, 6f)
            verticalLineTo(20f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 22f)
            horizontalLineTo(5f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 20f)
            verticalLineTo(6f)
            arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 4f)
            close()
            moveTo(3f, 10f)
            horizontalLineTo(21f)
        }.build()
    }

    val Receipt: ImageVector by lazy {
        ImageVector.Builder(
            name = "Receipt",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 2f)
            verticalLineTo(22f)
            lineTo(7f, 20f)
            lineTo(10f, 22f)
            lineTo(13f, 20f)
            lineTo(16f, 22f)
            lineTo(19f, 20f)
            lineTo(20f, 22f)
            verticalLineTo(2f)
            lineTo(17f, 4f)
            lineTo(14f, 2f)
            lineTo(11f, 4f)
            lineTo(8f, 2f)
            lineTo(5f, 4f)
            close()
            moveTo(8f, 8f)
            horizontalLineTo(16f)
            moveTo(8f, 12f)
            horizontalLineTo(16f)
            moveTo(8f, 16f)
            horizontalLineTo(12f)
        }.build()
    }

    val Zap: ImageVector by lazy {
        ImageVector.Builder(
            name = "Zap",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(13f, 2f)
            lineTo(3f, 14f)
            horizontalLineTo(12f)
            lineTo(11f, 22f)
            lineTo(21f, 10f)
            horizontalLineTo(12f)
            close()
        }.build()
    }

    val Clock: ImageVector by lazy {
        ImageVector.Builder(
            name = "Clock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 22f)
            arcTo(10f, 10f, 0f, true, false, 12f, 2f)
            arcTo(10f, 10f, 0f, false, false, 12f, 22f)
            close()
            moveTo(12f, 6f)
            verticalLineTo(12f)
            lineTo(16f, 14f)
        }.build()
    }
}
