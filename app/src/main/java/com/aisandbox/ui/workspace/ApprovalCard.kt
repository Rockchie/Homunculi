package com.aisandbox.ui.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aisandbox.agent.PendingApproval
import design.forge.forgeColors

/* The approval gate's UI: one card per outstanding PendingApproval, pinned
   above the composer by ChatPane. While a card is up the run is SUSPENDED, not
   stopped — isRunning is still true — so the two buttons must never be disabled
   by the run state, and the card deliberately lives outside the message list so
   the "Thinking…" row cannot hide it and the scroll logic is untouched. */
@Composable
fun ApprovalCard(
    pending: PendingApproval,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val c = forgeColors
    Surface(
        color = c.warningSoft,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = c.warningText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Approval needed",
                    style = MaterialTheme.typography.title,
                    color = c.warningText,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    pending.toolId,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                pending.reason,
                style = MaterialTheme.typography.bodySmall,
                color = c.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (pending.argsJson.isNotBlank() && pending.argsJson != "{}") {
                Spacer(Modifier.height(6.dp))
                Text(
                    pending.argsJson,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = c.textMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "The agent is paused until you answer.",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = onDeny) { Text("Deny", color = c.text) }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onApprove,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary,
                    ),
                ) { Text("Approve") }
            }
        }
    }
}
