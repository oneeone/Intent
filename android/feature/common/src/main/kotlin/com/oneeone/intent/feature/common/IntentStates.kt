package com.oneeone.intent.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 页面级加载 / 空 / 错误三态的统一外观。
 *
 * 以前每个页面各写一套：有的只有一行灰字，有的带图标，错误页又各用各的按钮，
 * 演示时同一类状态在不同页面长得不一样。这里收成三个组件，配色跟 [PaletteFlags] 走。
 */

private val BrandIndigo: Color
    get() = Color(PaletteFlags.accentArgb)

private val TextPrimary: Color
    get() = if (PaletteFlags.dark) Color(0xFFEDEFF6) else Color(0xFF161826)

private val TextSecondary: Color
    get() = if (PaletteFlags.dark) Color(0xFF9AA1B4) else Color(0xFF7A8098)

private val AlertOrange = Color(0xFFE8642F)

@Composable
fun IntentLoadingState(
    text: String = "正在加载…",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.5.dp,
            color = BrandIndigo,
        )
        Spacer(Modifier.height(14.dp))
        Text(text, fontSize = 13.sp, color = TextSecondary)
    }
}

@Composable
fun IntentEmptyState(
    title: String,
    detail: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(BrandIndigo.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(1.5.dp, BrandIndigo.copy(alpha = 0.55f), RoundedCornerShape(7.dp)),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        detail?.let {
            Spacer(Modifier.height(6.dp))
            Text(
                it,
                fontSize = 12.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandIndigo,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(50),
            ) {
                Text(actionLabel, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun IntentErrorState(
    title: String,
    message: String,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(AlertOrange.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("!", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AlertOrange)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            fontSize = 12.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (secondaryLabel != null && onSecondary != null) {
                TextButton(onClick = onSecondary) {
                    Text(secondaryLabel, fontSize = 13.sp, color = TextSecondary)
                }
            }
            if (retryLabel != null && onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandIndigo,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(retryLabel, fontSize = 13.sp)
                }
            }
        }
    }
}