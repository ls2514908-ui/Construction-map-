package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.data.model.MediaPostType
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed class MediaUploadResult {
    data class CloudSuccess(
        val downloadUrl: String,
        val localPath: String,
        val mimeType: String,
        val fileSizeBytes: Long,
        val mediaType: MediaPostType,
        val isVideo: Boolean
    ) : MediaUploadResult()

    data class LocalFallbackWithError(
        val localPath: String,
        val mimeType: String,
        val fileSizeBytes: Long,
        val mediaType: MediaPostType,
        val isVideo: Boolean,
        val errorMessage: String,
        val isStorageNotConfigured: Boolean = false
    ) : MediaUploadResult()

    data class ValidationError(val errorMessage: String) : MediaUploadResult()
}

class MediaUploadRepository(context: Context) {

    private val appContext = context.applicationContext
    private val mediaDir: File by lazy {
        File(appContext.filesDir, "cm_media").apply {
            if (!exists()) mkdirs()
        }
    }

    private val auth: FirebaseAuth? by lazy {
        runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            FirebaseAuth.getInstance()
        }.getOrNull()
    }

    private val storage: FirebaseStorage? by lazy {
        runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            FirebaseStorage.getInstance()
        }.getOrNull()
    }

    suspend fun uploadProfilePhoto(
        sourceUriString: String,
        onProgress: (Float) -> Unit = {}
    ): MediaUploadResult = uploadMedia(
        sourceUriString = sourceUriString,
        requestedType = MediaPostType.POST,
        folder = "avatars",
        objectId = "avatar_${UUID.randomUUID().toString().take(10)}",
        onProgress = onProgress
    )

    suspend fun uploadPostMedia(
        sourceUriString: String,
        requestedType: MediaPostType,
        postId: String,
        onProgress: (Float) -> Unit = {}
    ): MediaUploadResult = uploadMedia(
        sourceUriString = sourceUriString,
        requestedType = requestedType,
        folder = "posts",
        objectId = postId,
        onProgress = onProgress
    )

    private suspend fun uploadMedia(
        sourceUriString: String,
        requestedType: MediaPostType,
        folder: String,
        objectId: String,
        onProgress: (Float) -> Unit
    ): MediaUploadResult = withContext(Dispatchers.IO) {
        if (sourceUriString.isBlank() || isTemporaryBlobUrl(sourceUriString)) {
            return@withContext MediaUploadResult.ValidationError(
                "No se permite guardar URLs temporales (blob:). Selecciona un archivo real desde tu dispositivo."
            )
        }

        val parsedUri = try {
            Uri.parse(sourceUriString)
        } catch (e: Throwable) {
            return@withContext MediaUploadResult.ValidationError(
                "El archivo seleccionado no tiene una ruta válida."
            )
        }

        // Resolve mime type and display name
        val detectedMime = resolveMimeType(parsedUri)
        val extension = resolveExtension(parsedUri, detectedMime, requestedType)
        val isVideo = detectedMime.startsWith("video/") || extension in VIDEO_EXTENSIONS
        val isImage = detectedMime.startsWith("image/") || extension in IMAGE_EXTENSIONS

        if (!isVideo && !isImage) {
            return@withContext MediaUploadResult.ValidationError(
                "Formato no compatible. Usa imágenes (JPG, PNG, WEBP) o videos (MP4, WEBM, MOV)."
            )
        }

        val maxBytes = if (isVideo) MAX_VIDEO_BYTES else MAX_IMAGE_BYTES
        val declaredSize = queryFileSize(parsedUri)
        if (declaredSize != null && declaredSize > maxBytes) {
            val maxMb = if (isVideo) 25 else 8
            val actualMb = String.format("%.1f", declaredSize / (1024.0 * 1024.0))
            return@withContext MediaUploadResult.ValidationError(
                "El archivo pesa $actualMb MB y supera el límite recomendado de $maxMb MB. Recórtalo o elige uno más ligero."
            )
        }

        val effectiveType = when {
            requestedType == MediaPostType.REEL && isVideo -> MediaPostType.REEL
            requestedType == MediaPostType.VIDEO && isVideo -> MediaPostType.VIDEO
            isVideo -> MediaPostType.VIDEO
            else -> MediaPostType.POST
        }

        // 1) Copy bytes into permanent app-internal storage so local preview survives app reload
        val localFile = File(mediaDir, "${objectId}_${System.currentTimeMillis()}.$extension")
        val copiedSize: Long = try {
            copyUriToFile(parsedUri, localFile, maxBytes)
        } catch (e: FileTooLargeException) {
            runCatching { localFile.delete() }
            val maxMb = if (isVideo) 25 else 8
            return@withContext MediaUploadResult.ValidationError(
                "El archivo supera el límite permitido de $maxMb MB. Elige un archivo más pequeño."
            )
        } catch (e: Throwable) {
            runCatching { localFile.delete() }
            return@withContext MediaUploadResult.ValidationError(
                "No se pudo leer el archivo del dispositivo: ${e.message ?: e::class.java.simpleName}"
            )
        }

        if (copiedSize <= 0L) {
            runCatching { localFile.delete() }
            return@withContext MediaUploadResult.ValidationError("El archivo seleccionado está vacío.")
        }

        val finalMime = if (detectedMime.isNotBlank() && detectedMime != "*/*") {
            detectedMime
        } else if (isVideo) {
            when (extension) {
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                else -> "video/mp4"
            }
        } else {
            when (extension) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
        }

        // 2) Attempt real upload to Firebase Storage when user is authenticated
        val currentUser = runCatching { auth?.currentUser }.getOrNull()
        if (currentUser == null) {
            return@withContext MediaUploadResult.LocalFallbackWithError(
                localPath = localFile.absolutePath,
                mimeType = finalMime,
                fileSizeBytes = copiedSize,
                mediaType = effectiveType,
                isVideo = isVideo,
                errorMessage = "Guardado en tu dispositivo. Inicia sesión con Google para subirlo a Firebase Storage y sincronizarlo en la nube.",
                isStorageNotConfigured = false
            )
        }

        val fbStorage = storage
        if (fbStorage == null) {
            return@withContext MediaUploadResult.LocalFallbackWithError(
                localPath = localFile.absolutePath,
                mimeType = finalMime,
                fileSizeBytes = copiedSize,
                mediaType = effectiveType,
                isVideo = isVideo,
                errorMessage = "Firebase Storage no está disponible en esta compilación. La publicación se conservó localmente.",
                isStorageNotConfigured = true
            )
        }

        val storagePath = "users/${currentUser.uid}/$folder/${localFile.name}"
        return@withContext try {
            val ref = fbStorage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(finalMime)
                .build()
            val uploadTask = ref.putFile(Uri.fromFile(localFile), metadata)
            uploadTask.addOnProgressListener { snap ->
                if (snap.totalByteCount > 0L) {
                    val fraction = snap.bytesTransferred.toFloat() / snap.totalByteCount.toFloat()
                    onProgress(fraction.coerceIn(0f, 1f))
                }
            }
            uploadTask.await()
            val permanentUrl = ref.downloadUrl.await().toString()
            if (isTemporaryBlobUrl(permanentUrl) || !permanentUrl.startsWith("https://")) {
                MediaUploadResult.LocalFallbackWithError(
                    localPath = localFile.absolutePath,
                    mimeType = finalMime,
                    fileSizeBytes = copiedSize,
                    mediaType = effectiveType,
                    isVideo = isVideo,
                    errorMessage = "Firebase Storage no devolvió una URL pública permanente (https://). Se conservó copia local.",
                    isStorageNotConfigured = false
                )
            } else {
                onProgress(1f)
                MediaUploadResult.CloudSuccess(
                    downloadUrl = permanentUrl,
                    localPath = localFile.absolutePath,
                    mimeType = finalMime,
                    fileSizeBytes = copiedSize,
                    mediaType = effectiveType,
                    isVideo = isVideo
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val (friendlyMsg, notConfigured) = describeStorageError(e)
            MediaUploadResult.LocalFallbackWithError(
                localPath = localFile.absolutePath,
                mimeType = finalMime,
                fileSizeBytes = copiedSize,
                mediaType = effectiveType,
                isVideo = isVideo,
                errorMessage = friendlyMsg,
                isStorageNotConfigured = notConfigured
            )
        }
    }

    private fun resolveMimeType(uri: Uri): String = runCatching {
        when (uri.scheme) {
            "content" -> appContext.contentResolver.getType(uri).orEmpty().lowercase()
            "file" -> {
                val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString()).lowercase()
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty().lowercase()
            }
            else -> ""
        }
    }.getOrDefault("")

    private fun resolveExtension(uri: Uri, mimeType: String, requestedType: MediaPostType): String {
        val fromMime = runCatching {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase()
        }.getOrNull()
        if (!fromMime.isNullOrBlank()) {
            return when (fromMime) {
                "qt" -> "mov"
                "jpeg" -> "jpg"
                else -> fromMime
            }
        }
        val path = uri.lastPathSegment.orEmpty().lowercase()
        val rawExt = path.substringAfterLast('.', "").take(5)
        if (rawExt in IMAGE_EXTENSIONS || rawExt in VIDEO_EXTENSIONS) return rawExt
        return if (requestedType == MediaPostType.POST) "jpg" else "mp4"
    }

    private fun queryFileSize(uri: Uri): Long? = runCatching {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: return null)
            return if (f.exists()) f.length() else null
        }
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
            } else null
        }
    }.getOrNull()

    private fun copyUriToFile(uri: Uri, target: File, maxBytes: Long): Long {
        if (uri.scheme == "file") {
            val src = File(uri.path ?: error("Ruta inválida"))
            if (src.absolutePath == target.absolutePath) return src.length()
            if (src.length() > maxBytes) throw FileTooLargeException()
            src.inputStream().use { input ->
                FileOutputStream(target).use { output ->
                    return copyWithLimit(input, output, maxBytes)
                }
            }
        }
        val input = appContext.contentResolver.openInputStream(uri)
            ?: error("No se pudo abrir el selector de archivo")
        input.use { inStream ->
            FileOutputStream(target).use { outStream ->
                return copyWithLimit(inStream, outStream, maxBytes)
            }
        }
    }

    private fun copyWithLimit(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        maxBytes: Long
    ): Long {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw FileTooLargeException()
            output.write(buffer, 0, read)
        }
        output.flush()
        return total
    }

    private fun describeStorageError(error: Throwable): Pair<String, Boolean> {
        if (error is StorageException) {
            return when (error.errorCode) {
                StorageException.ERROR_BUCKET_NOT_FOUND,
                StorageException.ERROR_PROJECT_NOT_FOUND ->
                    "Firebase Storage aún no está activado en tu proyecto de Firebase Console. Se conservó una copia local para que no pierdas tu publicación." to true
                StorageException.ERROR_OBJECT_NOT_FOUND ->
                    "Firebase Storage no está inicializado o el bucket no existe (404). Activa Storage en Firebase Console; tu archivo sigue guardado localmente." to true
                StorageException.ERROR_NOT_AUTHORIZED ->
                    "Permiso denegado en Firebase Storage (403). Revisa las reglas de Storage en Firebase Console; tu publicación sigue guardada localmente." to true
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "Debes iniciar sesión con Google para subir archivos a Firebase Storage. Se guardó una copia local." to false
                StorageException.ERROR_QUOTA_EXCEEDED ->
                    "Se excedió la cuota de Firebase Storage. Tu archivo se conservó localmente." to false
                StorageException.ERROR_RETRY_LIMIT_EXCEEDED ->
                    "Tiempo de espera agotado al subir a Firebase Storage. Verifica tu conexión; tu publicación sigue guardada localmente." to false
                else ->
                    "Error de Firebase Storage (${error.httpResultCode}): ${error.message ?: "No se pudo subir"}. Se guardó copia local para no perderlo." to (error.httpResultCode == 404)
            }
        }
        val msg = error.message.orEmpty()
        val isMissingBucket = msg.contains("404") || msg.contains("not found", ignoreCase = true) || msg.contains("bucket", ignoreCase = true)
        return if (isMissingBucket) {
            "Firebase Storage aún no está activado en Firebase Console. Se conservó una copia local para no perder tu archivo." to true
        } else {
            "No se pudo subir a la nube: ${msg.ifBlank { error::class.java.simpleName }}. Se guardó localmente en el dispositivo." to false
        }
    }

    private class FileTooLargeException : Exception()

    companion object {
        const val MAX_IMAGE_BYTES = 8L * 1024L * 1024L // 8 MB
        const val MAX_VIDEO_BYTES = 25L * 1024L * 1024L // 25 MB
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic")
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "3gp")

        fun isTemporaryBlobUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val trimmed = url.trim().lowercase()
            return trimmed.startsWith("blob:") || trimmed.startsWith("javascript:") || trimmed.startsWith("data:")
        }
    }
}
