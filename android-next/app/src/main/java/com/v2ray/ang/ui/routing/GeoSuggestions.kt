package com.v2ray.ang.ui.routing

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.v2ray.ang.handler.GeoCategories

@Composable
internal fun GeoSuggestions(value: String, prefix: String, available: Set<String>, set: (String) -> Unit) {
    val suggestions = remember(value, prefix, available) { GeoCategories.suggestions(value, prefix, available) }
    if (suggestions.isEmpty()) return
    FlowRow(Modifier.padding(horizontal = 16.dp)) {
        suggestions.forEach { suggestion ->
            SuggestionChip(onClick = {
                val previous = value.substringBeforeLast(',', "")
                set(if (previous.isEmpty()) suggestion else "$previous, $suggestion")
            }, label = { Text(suggestion) })
        }
    }
}
