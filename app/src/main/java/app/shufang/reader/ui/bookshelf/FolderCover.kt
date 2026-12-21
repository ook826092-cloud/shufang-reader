@file:Suppress("FunctionNaming", "TooManyFunctions", "LongMethod", "LongParameterList", "MagicNumber", "MaxLineLength", "UnusedParameter", "UnusedPrivateProperty", "UnusedPrivateMember", "SpreadOperator", "ComplexCondition", "CyclomaticComplexMethod")

package app.shufang.reader.ui.bookshelf

// Modified by 随身书房 (2026-12-21): M2.1 书架层全量重写 —— 极简文件夹封面：冷灰底 + 2×2 书封预览，
// 零阴影、4dp 圆角、无描边噪音。

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.ui.icons.AppIcons
import app.shufang.reader.ui.icons.ControlIcon
import app.shufang.reader.ui.theme.AppColors
import app.shufang.reader.ui.theme.AppRoundedCornerShape
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun FolderCover(
    folder: LibraryFolder,
    cornerRadius: Dp,
    previewBooks: List<Book?> = List(4) { null },
    modifier: Modifier = Modifier
) {
    val coverPath = folder.coverPath
    val hasPreview = coverPath == null && previewBooks.any { it != null }
    var imageLoaded by remember(coverPath) { mutableStateOf(false) }
    val useDarkBadge by produceState<Boolean?>(initialValue = null, coverPath) {
        value = coverPath?.let { path ->
            withContext(Dispatchers.IO) {
                runCatching { FolderCoverLuminance.decodeUsesDarkBadge(path) }.getOrNull()
            }
        }
    }
    val shape = AppRoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(AppColors.BgGray, shape),
        contentAlignment = Alignment.Center
    ) {
        if (hasPreview) {
            FolderBookPreview(
                previewBooks = previewBooks,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            FolderLetterMark(
                contentDescription = folder.name,
                modifier = Modifier.size(28.dp)
            )
        }
        if (coverPath != null) {
            AsyncImage(
                model = coverPath,
                contentDescription = folder.name,
                contentScale = ContentScale.Crop,
                onLoading = { imageLoaded = false },
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (imageLoaded) {
            val iconColor = if (useDarkBadge == true) Color.Black else Color.White
            val backdrop = if (useDarkBadge == true) Color.White.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.34f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(backdrop, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = iconColor
                )
            }
        }
    }
}

@Composable
private fun FolderLetterMark(
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(AppRoundedCornerShape(10.dp))
            .background(AppColors.Accent.copy(alpha = 0.12f), AppRoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.Folder,
            contentDescription = contentDescription,
            modifier = Modifier.size(16.dp),
            tint = AppColors.Accent
        )
    }
}

@Composable
private fun FolderBookPreview(
    previewBooks: List<Book?>,
    modifier: Modifier = Modifier
) {
    val slotShape = AppRoundedCornerShape(4.dp)
    Column(
        modifier = modifier
            .background(AppColors.CardBg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(2) { rowIndex ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(2) { columnIndex ->
                    val slotIndex = rowIndex * 2 + columnIndex
                    val book = previewBooks.getOrNull(slotIndex)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(slotShape)
                            .background(AppColors.BgGray, slotShape),
                        contentAlignment = Alignment.Center
                    ) {
                        val coverPath = book?.coverPath?.takeIf { it.isNotBlank() }
                        if (coverPath != null) {
                            AsyncImage(
                                model = coverPath,
                                contentDescription = book.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (book != null) {
                            Text(
                                text = book.title,
                                color = AppColors.TextPrimary,
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
