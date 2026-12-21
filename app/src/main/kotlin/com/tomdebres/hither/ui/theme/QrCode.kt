package com.tomdebres.hither.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** The modules of white round a QR code, as its standard asks. */
private const val QUIET = 4

/**
 * [link] as a QR code to scan from the sofa (tvOS's `QRCode`): black on white whatever the page, its white edge
 * included in [side] at most, every module the same whole number of pixels, so none is wider than its neighbour. The
 * lowest error correction: a screen is not torn or smudged, and fewer, larger modules read from further away.
 * [description] is what TalkBack says for it.
 */
@Composable
fun QrCode(link: String, description: String, side: Dp, modifier: Modifier = Modifier) {
    val code = remember(link) { Encoder.encode(link, ErrorCorrectionLevel.L).matrix }
    val across = code.width + 2 * QUIET
    val module = with(LocalDensity.current) { side.roundToPx() } / across
    val whole = with(LocalDensity.current) { (module * across).toDp() }
    Box(
        modifier
            .background(Tokens.CodeGround, RoundedCornerShape(Metrics.ImageRadius))
            .semantics {
                contentDescription = description
                role = Role.Image
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(whole)) {
            for (y in 0 until code.height) for (x in 0 until code.width) {
                if (code.get(x, y).toInt() == 1) {
                    drawRect(
                        Tokens.CodeMark,
                        topLeft = Offset(((x + QUIET) * module).toFloat(), ((y + QUIET) * module).toFloat()),
                        size = Size(module.toFloat(), module.toFloat()),
                    )
                }
            }
        }
    }
}
