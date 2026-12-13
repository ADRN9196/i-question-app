package com.iquestion.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ModeTabs(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).background(Color.Black)
            .border(width = 0.5.dp, color = Color(0xFF333333)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("CHAT", "PHOTO").forEach { mode ->
            val active = selected == mode
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable { onSelect(mode) }
                    .background(if (active) Color(0xFF202020) else Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (active) "[ $mode ]" else mode,
                    color = if (active) Color.White else Color.Gray,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}
