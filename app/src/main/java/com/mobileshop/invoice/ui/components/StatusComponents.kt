package com.mobileshop.invoice.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mobileshop.invoice.models.PaymentStatus
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.StatusPaid
import com.mobileshop.invoice.ui.theme.StatusPaidBg
import com.mobileshop.invoice.ui.theme.StatusPartial
import com.mobileshop.invoice.ui.theme.StatusPartialBg
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.ui.theme.StatusUnpaidBg

@Composable
fun PaymentStatusChip(status: PaymentStatus, modifier: Modifier = Modifier) {
    val (fg, bg, label) = when (status) {
        PaymentStatus.PAID -> Triple(StatusPaid, StatusPaidBg, "Paid")
        PaymentStatus.PARTIAL -> Triple(StatusPartial, StatusPartialBg, "Partial")
        PaymentStatus.UNPAID -> Triple(StatusUnpaid, StatusUnpaidBg, "Unpaid")
    }
    Row(
        modifier = modifier
            .background(bg, CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .size(5.dp)
                .background(fg, CircleShape)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = fg
        )
    }
}

@Composable
fun EditedTag(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(Icons.Rounded.Edit, contentDescription = null, tint = InkMuted, modifier = Modifier.size(10.dp))
        Text("Edited", style = MaterialTheme.typography.labelSmall, color = InkMuted)
    }
}

@Composable
fun NeutralChip(text: String, modifier: Modifier = Modifier, foreground: Color = InkMuted) {
    Text(
        text,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = foreground
    )
}
