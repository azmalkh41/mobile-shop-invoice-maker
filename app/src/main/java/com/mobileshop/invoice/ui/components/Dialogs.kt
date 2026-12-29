package com.mobileshop.invoice.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mobileshop.invoice.models.ImeiConflict
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.StatusPartial
import com.mobileshop.invoice.ui.theme.StatusUnpaid

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    dismissLabel: String = "Cancel"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel,
                    color = if (destructive) StatusUnpaid else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissLabel, color = InkMuted)
            }
        }
    )
}

@Composable
fun ImeiConflictDialog(
    conflicts: List<ImeiConflict>,
    onReview: () -> Unit,
    onSaveAnyway: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onReview,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusPartial, modifier = Modifier.size(28.dp))
        },
        title = { Text("IMEI already on another invoice") },
        text = {
            Column {
                Text(
                    "The same IMEI appears on an existing invoice. Continuing can make warranty and stock records ambiguous.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                conflicts.take(6).forEach { conflict ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = StatusPartial,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Column {
                            Text(
                                conflict.imei,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                "${conflict.invoiceNumber} · ${conflict.customerName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }
                }
                if (conflicts.size > 6) {
                    Text(
                        "+${conflicts.size - 6} more",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSaveAnyway) {
                Text("Save anyway", color = StatusUnpaid, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onReview) {
                Text("Review", color = InkMuted)
            }
        }
    )
}
