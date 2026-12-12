package app.cupnlog.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cupnlog.data.ShareCodec

/**
 * The reusable "big QR + share as text + copy link + bare code" block, shared
 * by the phase-3 setup share and the phase-4 ratings / merged-results screens.
 * Falls back to text/link when the encoded URL exceeds the ~2 KB QR guard
 * ([ShareCodec.QR_SAFE_URL_CHARS]). QR rendering, clipboard and the share
 * sheet are platform services ([PlatformQrImage], [rememberShareActions]).
 */
@Composable
fun ShareQrBlock(
    encode: ShareCodec.ShareEncode,
    title: String,
    subtitle: String? = null,
    shareLabel: String = "Share as text",
) {
    val actions = rememberShareActions()
    if (subtitle != null) {
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(modifier = Modifier.height(12.dp))

    if (encode.fitsQr) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PlatformQrImage(
                content = encode.url,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(16.dp),
            )
        }
    } else {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "This is too large for a QR code. Share it as text or copy the link instead.",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            )
        }
    }
    Spacer(modifier = Modifier.height(16.dp))

    Button(
        onClick = { actions.shareText(encode.url, shareLabel) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(shareLabel) }
    Spacer(modifier = Modifier.height(8.dp))

    var copiedLink by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = {
            actions.copyText(encode.url)
            copiedLink = true
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (copiedLink) "Link copied" else "Copy link") }
    Spacer(modifier = Modifier.height(8.dp))

    var copiedCode by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = {
            actions.copyText(encode.code)
            copiedCode = true
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (copiedCode) "Code copied" else "Copy plain code") }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        "Or copy the plain code",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    SelectionContainer {
        Text(
            encode.code,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
