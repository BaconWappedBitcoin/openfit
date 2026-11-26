package com.ofit.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Run | Ride, at the top of the screens that come in a running and a cycling version (user 2026-11-26: "consolidate menus where
 * possible for bike and runs", then "make the run and ride buttons bigger"): one menu entry for each pair, and this switch to cross over.
 */
@Composable
fun RunRideSwitch(ride: Boolean, onRun: () -> Unit, onRide: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchButton("Run", !ride, onRun)
        SwitchButton("Ride", ride, onRide)
    }
}

@Composable
private fun SwitchButton(text: String, on: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.width(96.dp).height(56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (on) accent else Color(0x22FFFFFF))
            .border(1.dp, if (on) accent else Color(0x44FFFFFF), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF111111) else Color.White)
    }
}
