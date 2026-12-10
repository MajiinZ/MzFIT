package com.mlpt.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer

@RunWith(AndroidJUnit4::class)
class TrainerInviteScannerTest {
    private val invite = TrainerSyncAccess("https://sync.example.test", "A".repeat(43))

    private fun scan(payload: String): TrainerSyncAccess? {
        val qr = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 240, 240)
        val rowStride = 272
        val offset = 5
        val frame = ByteBuffer.allocate(offset + rowStride * qr.height)
        for (y in 0 until qr.height) {
            for (x in 0 until qr.width) {
                // Lay the QR in the Y plane as a sideways phone camera frame with padded rows.
                frame.put(offset + y * rowStride + x, if (qr[y, qr.width - 1 - x]) 0 else 255.toByte())
            }
        }
        frame.position(offset)
        return readTrainerInviteFromLuma(frame, qr.width, qr.height, rowStride, 1)
    }

    @Test fun decodesVersionedInviteFromRotatedPaddedCameraFrame() {
        assertEquals(invite, scan(invite.inviteQrPayload()))
    }

    @Test fun ignoresRegularLinksRawCodesAndUnknownInviteVersions() {
        assertNull(scan("https://example.test"))
        assertNull(scan(invite.code()))
        assertNull(scan(invite.inviteQrPayload().replace("v1:", "v2:")))
    }
}
