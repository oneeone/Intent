package com.oneeone.intent.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class AvatarStyle(val colors: List<Color>, val icon: ImageVector)

val AvatarStyles = listOf(
    AvatarStyle(listOf(Color(0xFF5B6AD8), Color(0xFF4A5BC4)), Icons.Filled.Person),
    AvatarStyle(listOf(Color(0xFF19B49B), Color(0xFF0E9B7E)), Icons.Filled.Face),
    AvatarStyle(listOf(Color(0xFFF0935D), Color(0xFFE8642F)), Icons.Filled.Star),
    AvatarStyle(listOf(Color(0xFF9A7AC8), Color(0xFF6B4FA8)), Icons.Filled.Favorite),
    AvatarStyle(listOf(Color(0xFF6FAEEA), Color(0xFF3B82C4)), Icons.Filled.CheckCircle),
    AvatarStyle(listOf(Color(0xFF88B096), Color(0xFF4E7A5C)), Icons.Filled.Notifications),
)

@Composable
fun AvatarBadge(
    index: Int,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
    iconSize: Dp = 30.dp,
    showRing: Boolean = true,
) {
    val style = AvatarStyles[index.coerceIn(0, AvatarStyles.lastIndex)]
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(if (index == 0) listOf(BrandIndigo, com.oneeone.intent.ui.BrandDeep) else style.colors))
            .then(
                if (showRing) {
                    Modifier.border(1.5.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** 有相册照片就用照片，否则用预设头像。 */
@Composable
fun UserAvatar(
    index: Int,
    imagePath: String?,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
) {
    val bitmap = remember(imagePath) {
        imagePath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(1.5.dp, Color.White.copy(alpha = 0.4f), CircleShape),
        )
    } else {
        AvatarBadge(index = index, modifier = modifier, size = size, iconSize = size * 0.5f, showRing = false)
    }
}

fun maskPhone(phone: String): String = when {
    phone.length >= 11 -> phone.take(3) + "****" + phone.takeLast(4)
    phone.length >= 7 -> phone.take(3) + "****" + phone.takeLast(2)
    else -> phone
}
