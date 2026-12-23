package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MediaPostType
import com.example.ui.theme.*

/**
 * Reusable composer modal for uploading Photos (POST), Videos (VIDEO), and vertical Reels (REEL)
 * using zero-permission Android Photo Picker (PickVisualMedia), with live preview before publishing,
 * upload progress, and explicit Firebase Storage / Firestore error banners.
 */
@Composable
fun MediaComposerDialog(
    initialType: MediaPostType = MediaPostType.POST,
    isUploading: Boolean,
    uploadProgress: Float,
    errorBanner: String?,
    onClearError: () -> Unit,
    onPublish: (type: MediaPostType, title: String, description: String, pickedUri: String, isVideo: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<String?>(null) }
    var pickedIsVideo by remember { mutableStateOf(false) }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                val isVid = mime.startsWith("video/") ||
                    uri.toString().lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") || it.endsWith(".mov") }
                pickedUri = uri.toString()
                pickedIsVideo = isVid
                localValidationError = null
                onClearError()
                if (isVid && selectedType == MediaPostType.POST) {
                    selectedType = MediaPostType.VIDEO
                }
            }.onFailure { err ->
                localValidationError = "No se pudo leer el archivo seleccionado: ${err.message ?: err::class.java.simpleName}"
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = PureSurface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nueva publicación",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = GraphiteDeep
                        )
                        Text(
                            text = "Sube foto, video o reel (MP4 / WEBM / MOV / JPG / PNG)",
                            style = MaterialTheme.typography.bodySmall,
                            color = GraphiteMuted
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isUploading,
                        modifier = Modifier.testTag("composer_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = GraphiteDeep)
                    }
                }

                // Type Selector: Publicación | Video | Reel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MediaPostType.entries.forEach { type ->
                        val active = selectedType == type
                        FilterChip(
                            selected = active,
                            enabled = !isUploading,
                            onClick = {
                                selectedType = type
                                localValidationError = null
                            },
                            label = { Text(type.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (type) {
                                        MediaPostType.POST -> Icons.Rounded.Photo
                                        MediaPostType.VIDEO -> Icons.Rounded.Videocam
                                        MediaPostType.REEL -> Icons.Rounded.MovieCreation
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CopperContainer,
                                selectedLabelColor = CopperDark,
                                selectedLeadingIconColor = CopperDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("composer_type_${type.name.lowercase()}")
                        )
                    }
                }

                // File Picker Button
                OutlinedButton(
                    onClick = {
                        localValidationError = null
                        val requestType = when (selectedType) {
                            MediaPostType.POST -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
                            MediaPostType.VIDEO, MediaPostType.REEL -> ActivityResultContracts.PickVisualMedia.VideoOnly
                        }
                        runCatching {
                            mediaPicker.launch(PickVisualMediaRequest(requestType))
                        }.onFailure { err ->
                            localValidationError = "No se pudo abrir la galería: ${err.message ?: err::class.java.simpleName}"
                        }
                    },
                    enabled = !isUploading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("composer_pick_media_button")
                ) {
                    Icon(
                        imageVector = if (selectedType == MediaPostType.POST) Icons.Rounded.AddPhotoAlternate else Icons.Rounded.VideoLibrary,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when {
                            pickedUri != null && pickedIsVideo -> "Video seleccionado · cambiar archivo"
                            pickedUri != null -> "Foto seleccionada · cambiar archivo"
                            selectedType == MediaPostType.REEL -> "Elegir video vertical (máx. 25 MB)"
                            selectedType == MediaPostType.VIDEO -> "Elegir video MP4/WEBM/MOV (máx. 25 MB)"
                            else -> "Elegir foto o video (máx. 8 / 25 MB)"
                        }
                    )
                }

                // Live Preview before publishing
                if (pickedUri != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (selectedType == MediaPostType.REEL) 280.dp else 200.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                            .border(1.dp, SubtleOutline, RoundedCornerShape(14.dp))
                    ) {
                        if (pickedIsVideo) {
                            VideoReelPlayerView(
                                mediaUrl = pickedUri,
                                localPath = null,
                                autoPlay = false,
                                looping = selectedType == MediaPostType.REEL,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            PersistentMediaImage(
                                mediaUrl = pickedUri,
                                localPath = null,
                                contentDescription = "Vista previa de archivo",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        StatusBadge(
                            text = "Vista previa · ${selectedType.label}",
                            containerColor = GraphiteDeep.copy(alpha = 0.8f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        )
                    }
                }

                // Title & Description fields
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(140) },
                    label = { Text("Título de la publicación") },
                    placeholder = { Text("Ej. Colado de losa en San Patricio") },
                    singleLine = true,
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("composer_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    label = { Text("Descripción / detalles de obra") },
                    placeholder = { Text("Cuenta el avance, materiales o zona de Saltillo...") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("composer_description_input")
                )

                // Upload Progress
                if (isUploading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { uploadProgress.coerceIn(0.05f, 1f) },
                            color = CopperPrimary,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Subiendo a Firebase Storage (${(uploadProgress * 100).toInt()}%)...",
                            style = MaterialTheme.typography.labelSmall,
                            color = GraphiteMuted
                        )
                    }
                }

                // Explicit Error Display (validation or Storage/Firestore)
                val visibleErr = localValidationError ?: errorBanner
                if (!visibleErr.isNullOrBlank()) {
                    Surface(
                        color = AlertCrimsonContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                            Text(
                                text = visibleErr,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCrimson
                            )
                        }
                    }
                }

                Text(
                    text = "El archivo se sube a Firebase Storage para guardar su downloadURL permanente en Firestore. Si Storage no está activado aún, verás un aviso y se guardará una copia local para no perder tu publicación.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GraphiteMuted
                )

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            val uri = pickedUri
                            if (uri.isNullOrBlank()) {
                                localValidationError = "Primero selecciona una foto o video desde tu dispositivo."
                                return@Button
                            }
                            if (title.isBlank()) {
                                localValidationError = "Escribe un título corto antes de publicar."
                                return@Button
                            }
                            localValidationError = null
                            onPublish(selectedType, title.trim(), description.trim(), uri, pickedIsVideo)
                        },
                        enabled = !isUploading,
                        colors = ButtonDefaults.buttonColors(containerColor = CopperPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 50.dp)
                            .testTag("composer_publish_button")
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Subiendo...")
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Publicar")
                        }
                    }
                }
            }
        }
    }
}
