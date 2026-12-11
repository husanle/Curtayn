package com.filmritual.camera

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PrintStockPicker(value: PrintStock, onChange: (PrintStock) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("print-stock"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PrintStock.entries.forEach { stock ->
            val selected = stock == value
            Column(Modifier.weight(1f).clip(shape).background(deck)
                .border(if (selected) 2.dp else 1.dp, if (selected) brass else line, shape)
                .clickable(role = Role.RadioButton) { onChange(stock) }.padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                InstantPaperRenderer.texture(stock)?.let { paper ->
                    Image(paper.asImageBitmap(), null, Modifier.fillMaxWidth().height(29.dp).clip(shape),
                        contentScale = ContentScale.Crop)
                }
                FilmText(stock.title, color = if (selected) brass else paper, fontSize = 12.sp,
                    maxLines = 1, modifier = Modifier.padding(vertical = 3.dp))
            }
        }
    }
}
