package app.shufang.reader.shufang.feature.markdowneditor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** 工具栏自绘线性图标（与 AppIcons 的 Fluent 细线风格一致）：斜体、引用、任务清单。 */
internal object MarkdownEditorIcons {

    private const val STROKE_WIDTH = 1.7f

    val Italic: ImageVector = ImageVector.Builder(
        name = "MarkdownItalic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = PathParser().parsePathString(
            "M10,5 L18,5 M14.5,5 L9.5,19 M6,19 L14,19"
        ).toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE_WIDTH,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()

    val Quote: ImageVector = ImageVector.Builder(
        name = "MarkdownQuote",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = PathParser().parsePathString(
            "M9.8,5.4 C6.8,6.8 5,9.3 5,12.4 L5,18.6 L11,18.6 L11,12.6 L7.9,12.6 " +
                "C7.9,10.8 8.7,9.4 10.3,8.4 Z " +
                "M19.1,5.4 C16.1,6.8 14.3,9.3 14.3,12.4 L14.3,18.6 L20.3,18.6 L20.3,12.6 L17.2,12.6 " +
                "C17.2,10.8 18,9.4 19.6,8.4 Z"
        ).toNodes(),
        fill = SolidColor(Color.Black)
    ).build()

    val TaskList: ImageVector = ImageVector.Builder(
        name = "MarkdownTaskList",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = PathParser().parsePathString(
            "M4.5,6.2 L9.5,6.2 L9.5,11.2 L4.5,11.2 Z " +
                "M6,8.7 L7.3,10 L9.2,7.5 " +
                "M12.5,7.2 L20,7.2 M12.5,10.4 L20,10.4 " +
                "M4.5,16.8 L20,16.8"
        ).toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE_WIDTH,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()
}
