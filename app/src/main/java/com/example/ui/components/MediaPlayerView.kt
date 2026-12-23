package com.example.ui.components

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.util.LruCache
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.MediaPostType
import com.example.data.model.SyncState
import com.example.data.model.UserMediaPost
import com.example.data.remote.MediaUploadRepository
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private object RemoteImageCache {
    private val cache = LruCache<String, ImageBitmap>(40)
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

/**
 * Displays an image from:
 * 1) permanent https:// URL (Firebase Storage downloadUrl) with bounded in-memory cache
 * 2) permanent local app-internal file path (/data/.../cm_media/...)
 * 3) content:// preview URI (before publish only)
 * 4) bundled drawable resKey fallback
 * Rejects temporary blob: URLs automatically.
 */
@Composable
fun PersistentMediaImage(
    mediaUrl: String?,
    localPath: String? = null,
    resKey: String = "masonry",
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val resolvedSource = remember(mediaUrl, localPath) {
        when {
            !localPath.isNullOrBlank() && File(localPath).exists() -> localPath
            !mediaUrl.isNullOrBlank() && !MediaUploadRepository.isTemporaryBlobUrl(mediaUrl) -> mediaUrl
            else -> null
        }
    }

    var bitmap by remember(resolvedSource) {
        mutableStateOf(resolvedSource?.let { RemoteImageCache.get(it) })
    }

    LaunchedEffect(resolvedSource) {
        if (resolvedSource.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        RemoteImageCache.get(resolvedSource)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val loaded = when {
                    resolvedSource.startsWith("https://") || resolvedSource.startsWith("http://") -> {
                        val conn = (URL(resolvedSource).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 8000
                            readTimeout = 10000
                            instanceFollowRedirects = true
                        }
                        try {
                            conn.inputStream.use { stream ->
                                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                                BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                            }
                        } finally {
                            conn.disconnect()
                        }
                    }
                    resolvedSource.startsWith("/") -> {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeFile(resolvedSource, opts)?.asImageBitmap()
                    }
                    resolvedSource.startsWith("content://") || resolvedSource.startsWith("file://") -> {
                        context.contentResolver.openInputStream(Uri.parse(resolvedSource))?.use { stream ->
                            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                            BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                        }
                    }
                    else -> null
                }
                if (loaded != null) {
                    RemoteImageCache.put(resolvedSource, loaded)
                }
                loaded
            }.getOrNull()
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        val drawableRes = when (resKey) {
            "masonry" -> R.drawable.img_work_masonry
            "interior" -> R.drawable.img_work_interior
            "plumbing" -> R.drawable.img_reel_site
            "architect" -> R.drawable.img_architect_plan
            else -> R.drawable.img_work_masonry
        }
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

/**
 * Functional native Video & Reel player with Play/Pause and Mute/Volume controls,
 * loading indicator, and graceful error fallback. Zero extra dependencies.
 */
@Composable
fun VideoReelPlayerView(
    mediaUrl: String?,
    localPath: String? = null,
    autoPlay: Boolean = true,
    looping: Boolean = true,
    modifier: Modifier = Modifier
) {
    val sourceUri = remember(mediaUrl, localPath) {
        when {
            !localPath.isNullOrBlank() && File(localPath).exists() -> Uri.fromFile(File(localPath))
            !mediaUrl.isNullOrBlank() && !MediaUploadRepository.isTemporaryBlobUrl(mediaUrl) -> {
                if (mediaUrl.startsWith("/")) Uri.fromFile(File(mediaUrl)) else Uri.parse(mediaUrl)
            }
            else -> null
        }
    }

    var isPlaying by remember(sourceUri) { mutableStateOf(autoPlay) }
    var isMuted by remember { mutableStateOf(false) }
    var isLoading by remember(sourceUri) { mutableStateOf(sourceUri != null) }
    var errorText by remember(sourceUri) { mutableStateOf<String?>(null) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var retryCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(isMuted, mediaPlayerRef) {
        runCatching {
            val vol = if (isMuted) 0f else 1f
            mediaPlayerRef?.setVolume(vol, vol)
        }
    }

    DisposableEffect(sourceUri, retryCounter) {
        onDispose {
            runCatching {
                videoViewRef?.stopPlayback()
            }
            mediaPlayerRef = null
            videoViewRef = null
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable {
                val vv = videoViewRef
                if (vv != null && errorText == null) {
                    runCatching {
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        } else {
                            vv.start()
                            isPlaying = true
                        }
                    }
                }
            }
    ) {
        if (sourceUri == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.VideocamOff, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(34.dp))
                Text(
                    text = "Video no disponible localmente ni en Storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        } else {
            key(sourceUri, retryCounter) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            videoViewRef = this
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                isLoading = false
                                errorText = null
                                runCatching {
                                    mp.isLooping = looping
                                    val vol = if (isMuted) 0f else 1f
                                    mp.setVolume(vol, vol)
                                    if (isPlaying) start() else seekTo(100)
                                }
                            }
                            setOnErrorListener { _, what, extra ->
                                isLoading = false
                                isPlaying = false
                                errorText = "No se pudo reproducir el video (código $what/$extra)."
                                true
                            }
                            setOnCompletionListener {
                                if (!looping) isPlaying = false
                            }
                            runCatching {
                                setVideoURI(sourceUri)
                            }.onFailure { err ->
                                isLoading = false
                                errorText = "Error cargando video: ${err.message ?: err::class.java.simpleName}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isLoading) {
                CircularProgressIndicator(
                    color = CopperPrimary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (errorText != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AmberHighlight, modifier = Modifier.size(28.dp))
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                    Button(
                        onClick = {
                            errorText = null
                            isLoading = true
                            isPlaying = true
                            retryCounter++
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Reintentar")
                    }
                }
            } else {
                // Bottom control overlay: Play/Pause + Mute/Volume
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val vv = videoViewRef
                            if (vv != null) {
                                runCatching {
                                    if (vv.isPlaying) {
                                        vv.pause()
                                        isPlaying = false
                                    } else {
                                        vv.start()
                                        isPlaying = true
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar video" else "Reproducir video",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.testTag("video_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Activar sonido" else "Silenciar video",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaPostViewerDialog(
    post: UserMediaPost,
    canDelete: Boolean,
    onDelete: (UserMediaPost) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = GraphiteDeep,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(CopperPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = post.authorName.ifBlank { "Mi Perfil" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${post.type.label} · ${post.zoneName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFC4CCD6)
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = { onDelete(post) },
                            modifier = Modifier.testTag("viewer_delete_post_button")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar publicación", tint = AlertCrimsonContainer)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("viewer_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar visor", tint = Color.White)
                    }
                }

                // Media area
                val aspectHeight = if (post.type == MediaPostType.REEL) 380.dp else 280.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(aspectHeight)
                        .background(Color.Black)
                ) {
                    if (post.isVideo) {
                        VideoReelPlayerView(
                            mediaUrl = post.mediaUrl,
                            localPath = post.localPath,
                            autoPlay = true,
                            looping = post.type == MediaPostType.REEL,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        PersistentMediaImage(
                            mediaUrl = post.mediaUrl,
                            localPath = post.localPath,
                            resKey = post.resKey,
                            contentDescription = post.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Details & Sync State
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = post.title.ifBlank { "Publicación de obra" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(
                            text = when (post.syncState) {
                                SyncState.SYNCED -> "En la nube"
                                SyncState.PENDING_SYNC -> "Local / Pend."
                                SyncState.LOCAL_ONLY -> "Solo local"
                            },
                            containerColor = if (post.syncState == SyncState.SYNCED) EmeraldVerified else WarningAmber,
                            contentColor = Color.White
                        )
                    }
                    if (post.description.isNotBlank()) {
                        Text(
                            text = post.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD6DCE3)
                        )
                    }
                    if (!post.uploadError.isNullOrBlank()) {
                        Surface(
                            color = AlertCrimsonContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = post.uploadError,
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertCrimson,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
