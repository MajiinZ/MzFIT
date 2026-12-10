package com.mlpt.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.floor

internal fun trainerInviteQr(invite: TrainerSyncAccess): BitMatrix =
    QRCodeWriter().encode(invite.inviteQrPayload(), BarcodeFormat.QR_CODE, 0, 0, mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 4,
    ))

@Composable
internal fun TrainerInviteQrDialog(clientName: String, invite: TrainerSyncAccess, onClose: () -> Unit) {
    val qr = remember(invite) { trainerInviteQr(invite) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Invite $clientName") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("On Android, open Train → Trainer pilot inbox → Scan invite.")
                Canvas(Modifier.size(276.dp).semantics { contentDescription = "One-time MzFit client invitation QR code" }) {
                    drawRect(Color.White)
                    val module = floor(size.minDimension / qr.width).coerceAtLeast(1f)
                    val left = floor((size.width - qr.width * module) / 2)
                    val top = floor((size.height - qr.height * module) / 2)
                    val pixel = Size(module, module)
                    for (y in 0 until qr.height) {
                        for (x in 0 until qr.width) {
                            if (qr[x, y]) drawRect(Color.Black, Offset(left + x * module, top + y * module), pixel)
                        }
                    }
                }
                Text("This private invitation works once. Share it only with this client.")
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}
