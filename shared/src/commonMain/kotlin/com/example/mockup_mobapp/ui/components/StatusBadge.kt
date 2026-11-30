package com.example.mockup_mobapp.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    val (container, content) = statusColors(status)
    val label = status.lowercase()
        .split('_')
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = container
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            color = content,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun statusColors(status: String): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (status.uppercase()) {
        "AVAILABLE", "APPROVED", "RETURNED", "RESOLVED" -> if (dark) {
            Color(0xFF234B32) to Color(0xFFC3E8CC)
        } else {
            Color(0xFFE3F2E7) to Color(0xFF205B32)
        }
        "CLAIM_PENDING", "PENDING", "OPEN" -> if (dark) {
            Color(0xFF5A431D) to Color(0xFFFFDFA3)
        } else {
            Color(0xFFFFF0D2) to Color(0xFF704900)
        }
        "REJECTED", "DISMISSED" -> if (dark) {
            Color(0xFF5C2828) to Color(0xFFFFDAD6)
        } else {
            Color(0xFFFCE8E6) to Color(0xFF8C1D18)
        }
        "DRAFT" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
}
