// NTE_VISUAL_131
package com.example.ui.components

import androidx.compose.ui.graphics.Brush
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.ui.theme.BrassGold
import com.example.ui.theme.CreamText
import com.example.ui.theme.FeltEmerald
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

@Composable
fun PlayerAvatar(
    photoUrl: String?,
    displayName: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    borderColor: Color = BrassGold,
    borderWidth: Dp = 1.5.dp,
    fallbackColor: Color = FeltEmerald,
    onClick: (() -> Unit)? = null
) {
    val cleanUrl = remember(photoUrl) { safeAvatarPhoto(photoUrl).orEmpty() }
    var decodedBitmap by remember(cleanUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(cleanUrl) {
        if (cleanUrl.startsWith("data:image/")) {
            decodedBitmap = withContext(Dispatchers.IO) { decodeDataUrlToImageBitmap(cleanUrl) }
        }
    }

    val baseModifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(fallbackColor)
        .border(borderWidth,
            Brush.linearGradient(listOf(Color(0xFFFFE1A3), borderColor, Color(0xFF99613B), borderColor)),
            CircleShape)
        .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }

    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center
    ) {
        val bitmap = decodedBitmap
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Foto de perfil de $displayName",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            cleanUrl.startsWith("https://") -> {
                SubcomposeAsyncImage(
                    model = cleanUrl,
                    contentDescription = "Foto de perfil de $displayName",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = {
                        InitialsFallback(displayName = displayName, size = size)
                    },
                    loading = {
                        InitialsFallback(displayName = displayName, size = size)
                    }
                )
            }
            else -> {
                InitialsFallback(displayName = displayName, size = size)
            }
        }
    }
}

@Composable
private fun InitialsFallback(displayName: String, size: Dp) {
    val initial = displayName.trim().firstOrNull()?.uppercase() ?: "J"
    val fontSize = (size.value * 0.42f).coerceIn(11f, 24f).sp
    Text(
        text = initial,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize),
        fontWeight = FontWeight.Bold,
        color = CreamText
    )
}

// Accept existing uploaded avatars (small inline JPEG/PNG/WebP) and Google profile HTTPS URLs.
internal fun safeAvatarPhoto(raw: String?): String? {
    val value = raw?.trim()?.takeIf { it.length in 1..65_000 } ?: return null
    if (value.startsWith("data:image/")) {
        val prefix = value.substringBefore(',') 
        val encoded = value.substringAfter(',', "")
        return value.takeIf { prefix in setOf("data:image/jpeg;base64", "data:image/png;base64", "data:image/webp;base64") &&
            encoded.isNotEmpty() && encoded.all { c -> c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in "+/=" } }
    }
    if (value.length > 2048) return null
    val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    return value.takeIf { uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1,443) &&
        (host == "googleusercontent.com" || host.endsWith(".googleusercontent.com") ||
            host == "ggpht.com" || host.endsWith(".ggpht.com")) }
}

private fun decodeDataUrlToImageBitmap(dataUrl: String): ImageBitmap? {
    return try {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx < 0 || dataUrl.length > 65_000) return null
        val bytes = Base64.decode(dataUrl.substring(commaIdx + 1), Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 256) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

suspend fun compressPickedImageToAvatarDataUrl(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null

            var sampleSize = 1
            while (srcW / sampleSize > 512 || srcH / sampleSize > 512) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val side = min(decoded.width, decoded.height)
            val cropX = (decoded.width - side) / 2
            val cropY = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, cropX, cropY, side, side)
            if (square !== decoded) decoded.recycle()

            val target144 = Bitmap.createScaledBitmap(square, 144, 144, true)
            if (target144 !== square) square.recycle()

            val baos = ByteArrayOutputStream()
            target144.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            var bytes = baos.toByteArray()
            var encoded = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)

            if (encoded.length > 55000) {
                val target96 = Bitmap.createScaledBitmap(target144, 96, 96, true)
                baos.reset()
                target96.compress(Bitmap.CompressFormat.JPEG, 52, baos)
                bytes = baos.toByteArray()
                encoded = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (target96 !== target144) target96.recycle()
            }
            target144.recycle()
            encoded.takeIf { it.length <= 64000 }
        } catch (_: Exception) {
            null
        }
    }
