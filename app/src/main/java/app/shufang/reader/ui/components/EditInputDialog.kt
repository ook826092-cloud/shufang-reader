package app.shufang.reader.ui.components
import app.shufang.reader.ui.icons.directionalIcon
import app.shufang.reader.ui.icons.AppIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.shufang.reader.R
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppShapes
import app.shufang.reader.ui.theme.AppPresentation
import app.shufang.reader.ui.theme.AppRadius
import app.shufang.reader.ui.theme.AppSpace
import app.shufang.reader.ui.theme.AppType
import app.shufang.reader.ui.theme.KaiTi
import app.shufang.reader.ui.theme.LocalAppTheme
import app.shufang.reader.ui.theme.resolveAppFontFamily

/**
 * Retains the original circular Bezier outline for the Material 3 theme.
 */
private class LegacyEditDialogShape(private val cornerRadius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Outline {
        val w = size.width
        val h = size.height
        val r = cornerRadius.coerceAtMost(minOf(w, h) / 2f)
        // G2 贝塞尔近似系数：切线长度 ≈ 0.5523 * r
        val a = 0.5523f * r

        return Outline.Generic(
            Path().apply {
                // 从左上角圆弧结束后的位置开始，顺时针绘制
                moveTo(0f, r)
                // 左上角
                cubicTo(0f, r - a, r - a, 0f, r, 0f)
                // 上边
                lineTo(w - r, 0f)
                // 右上角
                cubicTo(w - r + a, 0f, w, r - a, w, r)
                // 右边
                lineTo(w, h - r)
                // 右下角
                cubicTo(w, h - r + a, w - r + a, h, w - r, h)
                // 下边
                lineTo(r, h)
                // 左下角
                cubicTo(r - a, h, 0f, h - r + a, 0f, h - r)
                close()
            }
        )
    }
}

/**
 * 通用编辑输入对话框 —— 卡片风格
 *
 * @param title   顶栏标题（如"修改书本信息"、"修改昵称"）
 * @param fields  需要编辑的字段列表，每项为 (标签, 占位符, 初始值)
 * @param onBack  点击返回箭头
 * @param onConfirm 点击确认，参数为新值列表（与 fields 一一对应）
 */
@Composable
fun EditInputDialog(
    title: String,
    fields: List<Triple<String, String, String>>,  // (label, placeholder, initialValue)
    onBack: () -> Unit,
    onConfirm: (List<String>) -> Unit,
    supportingContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    // 每个字段的编辑状态
    val values = fields.mapIndexed { index, (_, _, initial) ->
        remember { mutableStateOf(initial) }
    }

    val density = LocalDensity.current
    val g2Shape = if (LocalAppTheme.current == "material3") {
        remember(density) { LegacyEditDialogShape(with(density) { 36.dp.toPx() }) }
    } else AppRoundedCornerShape(AppPresentation.DialogCorner)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(g2Shape)
            .background(if (isLiquidGlass) androidx.compose.ui.graphics.Color.Transparent else AppColors.CardBg)
            .padding(horizontal = AppSpace.lg, vertical = 22.dp)
    ) {
        AppSheetHeader(title = title, onClose = onBack,
            onConfirm = { onConfirm(values.map { it.value }) })

        Spacer(Modifier.height(18.dp))

        // ── 输入字段列表 ──
        fields.forEachIndexed { index, (label, placeholder, _) ->
            Text(
                text = label,
                fontSize = AppType.Caption,
                color = AppColors.TextSecondary,
                modifier = Modifier.padding(bottom = AppSpace.sm)
            )

            // M2 UI 小尾巴：输入框改为克制 14dp 圆角 + 0.5dp 细线，消除与冷白卡片混搭的旧圆角。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppRoundedCornerShape(14.dp))
                    .background(AppColors.BgGray)
                    .border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(14.dp))
                    .padding(horizontal = AppSpace.md, vertical = 14.dp)
            ) {
                if (values[index].value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = AppType.Body,
                        color = AppColors.TextSecondary
                    )
                }
                // 使用 BasicTextField 实现可编辑但无边框的输入
                androidx.compose.foundation.text.BasicTextField(
                    value = values[index].value,
                    onValueChange = { values[index].value = it },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = AppType.Body,
                        color = AppColors.TextPrimary
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { innerTextField ->
                        Box {
                            if (values[index].value.isEmpty()) {
                                // 占位符已在外部绘制
                            }
                            innerTextField()
                        }
                    }
                )
            }

            if (index < fields.lastIndex) {
                Spacer(Modifier.height(AppSpace.md))
            }
        }

        if (supportingContent != null) {
            supportingContent()
        }
        Spacer(Modifier.height(4.dp))
    }
}
