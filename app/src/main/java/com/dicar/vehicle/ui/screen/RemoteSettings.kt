package com.dicar.vehicle.ui.screen

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dicar.vehicle.data.remote.RemoteConnector

@Composable
fun RemoteSettings(remote: RemoteConnector) {
    val state by remote.ui.collectAsState()
    var origin by remember { mutableStateOf(state.origin.ifBlank { "https://dicar.effa.su" }) }
    var confirmPair by remember { mutableStateOf(false) }
    var confirmSharing by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    var confirmRotate by remember { mutableStateOf(false) }
    DisposableEffect(remote) { onDispose { remote.cancelPairing() } }

    Text("Remote access", style = MaterialTheme.typography.titleSmall)
    Text("Read-only sharing is optional. The server operator can see decrypted telemetry and retains the latest snapshot. Remote vehicle controls are disabled.", style = MaterialTheme.typography.bodySmall)
    if (state.paired) {
        Text("Paired server: ${state.origin}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (state.enabled) remote.setEnabled(false) else confirmSharing = true }) {
                Text(if (state.enabled) "Stop sharing" else "Enable sharing")
            }
            TextButton(onClick = { confirmForget = true }) { Text("Remove association") }
        }
        TextButton(onClick = { confirmRotate = true }) { Text("Rotate credential") }
    } else if (state.link == null) {
        OutlinedTextField(value = origin, onValueChange = { origin = it }, label = { Text("HTTPS server origin") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedButton(onClick = { confirmPair = true }) { Text("Pair with server") }
    }
    state.link?.let { link ->
        Text("Open this pairing link on the signed-in phone. Expires: ${state.expires}", style = MaterialTheme.typography.bodySmall)
        val qr = remember(link) {
            runCatching {
                val matrix = MultiFormatWriter().encode(link, BarcodeFormat.QR_CODE, 400, 400)
                Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply {
                    for (y in 0 until 400) for (x in 0 until 400)
                        setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }.asImageBitmap()
            }.getOrNull()
        }
        qr?.let { Image(it, contentDescription = "Pairing QR code", modifier = Modifier.size(200.dp)) }
        SelectionContainer { Text(link, style = MaterialTheme.typography.bodySmall) }
        state.identity?.let { identity ->
            Text("Claimed by $identity on ${state.origin}. Approve only if you recognize this account.")
            OutlinedButton(onClick = remote::approve) { Text("Approve on this head unit") }
        }
        TextButton(onClick = remote::cancelPairing) { Text("Cancel pairing") }
    }
    if (state.message.isNotBlank()) Text(state.message, style = MaterialTheme.typography.bodySmall)
    if (confirmPair) AlertDialog(onDismissRequest = { confirmPair = false }, title = { Text("Confirm server") },
        text = { Text("Start pairing with $origin? Changing servers does not revoke a previous association.") },
        confirmButton = { TextButton(onClick = { confirmPair = false; remote.begin(origin) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { confirmPair = false }) { Text("Cancel") } })
    if (confirmSharing) AlertDialog(onDismissRequest = { confirmSharing = false }, title = { Text("Enable remote sharing?") },
        text = { Text("The operator of ${state.origin} can see decrypted vehicle telemetry and retains the latest snapshot.") },
        confirmButton = { TextButton(onClick = { confirmSharing = false; remote.setEnabled(true) }) { Text("Enable") } },
        dismissButton = { TextButton(onClick = { confirmSharing = false }) { Text("Cancel") } })
    if (confirmRotate) AlertDialog(onDismissRequest = { confirmRotate = false }, title = { Text("Rotate credential?") },
        text = { Text("Sharing will stop. If the response is lost, you must pair again and remove the old vehicle in the owner client.") },
        confirmButton = { TextButton(onClick = { confirmRotate = false; remote.rotate() }) { Text("Rotate") } },
        dismissButton = { TextButton(onClick = { confirmRotate = false }) { Text("Cancel") } })
    if (confirmForget) AlertDialog(onDismissRequest = { confirmForget = false }, title = { Text("Remove local association?") },
        text = { Text("This stops sharing on this device. Revoke the vehicle in the owner client to invalidate its server credential.") },
        confirmButton = { TextButton(onClick = { confirmForget = false; remote.forget() }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancel") } })
}
