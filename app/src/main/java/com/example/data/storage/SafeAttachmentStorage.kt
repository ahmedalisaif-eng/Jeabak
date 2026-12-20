package com.example.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/**
 * Hardened local attachment storage using app-private files + FileProvider.
 * Never exposes arbitrary file:// paths, blocks path traversal, enforces MIME allowlist,
 * caps file size, and calculates SHA-256 checksums for integrity verification.
 */
object SafeAttachmentStorage {
    private const val ATTACHMENTS_DIR = "attachments"
    private const val MAX_FILE_BYTES = 15L * 1024L * 1024L // 15 MB

    private val ALLOWED_MIME_PREFIXES = listOf("image/")
    private val ALLOWED_EXACT_MIMES = setOf("application/pdf")

    data class StoredAttachment(
        val contentUri: String,
        val sanitizedFileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val checksumSha256: String
    )

    fun isMimeTypeAllowed(mimeType: String): Boolean {
        val normalized = mimeType.trim().lowercase(Locale.US)
        if (normalized in ALLOWED_EXACT_MIMES) return true
        return ALLOWED_MIME_PREFIXES.any { normalized.startsWith(it) }
    }

    fun sanitizeDisplayName(rawName: String, mimeType: String): String {
        val base = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^\\p{L}\\p{N}._\\- ]"), "_")
            .replace("..", "_")
            .trim()
            .take(120)
        if (base.isNotBlank()) return base
        val ext = extensionForMime(mimeType)
        return "attachment_${System.currentTimeMillis()}.$ext"
    }

    fun extensionForMime(mimeType: String): String = when (mimeType.trim().lowercase(Locale.US)) {
        "application/pdf" -> "pdf"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/jpeg", "image/jpg" -> "jpg"
        else -> "bin"
    }

    fun isSafeAttachmentUri(context: Context, uriString: String): Boolean {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        if (!"content".equals(parsed.scheme, ignoreCase = true)) return false
        val authority = parsed.authority.orEmpty()
        if (authority.isBlank()) return false
        // Reject explicit traversal segments inside URI paths
        val decoded = parsed.path.orEmpty()
        if (decoded.contains("..")) return false
        // Allow our own FileProvider or Android SAF/DocumentProvider content URIs
        return authority == "${context.packageName}.fileprovider" || parsed.scheme == "content"
    }

    fun copyIntoPrivateStorage(context: Context, sourceUri: Uri): Result<StoredAttachment> {
        return try {
            if (!"content".equals(sourceUri.scheme, ignoreCase = true)) {
                return Result.failure(SecurityException("Only content:// URIs are permitted"))
            }
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(sourceUri)?.trim()?.lowercase(Locale.US)
                ?: return Result.failure(IllegalArgumentException("Unable to detect file MIME type"))
            if (!isMimeTypeAllowed(detectedMime)) {
                return Result.failure(IllegalArgumentException("Unsupported attachment type: $detectedMime"))
            }

            var displayName = sourceUri.lastPathSegment ?: "document"
            var reportedSize = -1L
            resolver.query(sourceUri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }
            if (reportedSize > MAX_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("Attachment exceeds 15 MB limit"))
            }

            val dir = File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
            val ext = extensionForMime(detectedMime)
            val safeFile = File(dir, "att_${UUID.randomUUID().toString().replace("-", "").take(16)}.$ext")
            val canonicalDir = dir.canonicalFile
            val canonicalTarget = safeFile.canonicalFile
            if (!canonicalTarget.path.startsWith(canonicalDir.path + File.separator)) {
                return Result.failure(SecurityException("Invalid attachment path"))
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            resolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(canonicalTarget).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        if (totalBytes > MAX_FILE_BYTES) {
                            safeFile.delete()
                            return Result.failure(IllegalArgumentException("Attachment exceeds 15 MB limit"))
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return Result.failure(IllegalStateException("Unable to read selected attachment"))

            if (totalBytes <= 0L) {
                safeFile.delete()
                return Result.failure(IllegalArgumentException("Selected attachment is empty"))
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val providerUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                canonicalTarget
            )
            Result.success(
                StoredAttachment(
                    contentUri = providerUri.toString(),
                    sanitizedFileName = sanitizeDisplayName(displayName, detectedMime),
                    mimeType = detectedMime,
                    sizeBytes = totalBytes,
                    checksumSha256 = sha256
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Deletes a private attachment file strictly inside filesDir/attachments/.
     * Ignores external SAF URIs safely.
     */
    fun deletePrivateCopyIfOwned(context: Context, uriString: String) {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        if (parsed.authority != "${context.packageName}.fileprovider") return
        val fileName = parsed.lastPathSegment?.takeIf { !it.contains("..") && !it.contains('/') && !it.contains('\\') } ?: return
        val dir = File(context.filesDir, ATTACHMENTS_DIR)
        val candidate = File(dir, fileName)
        runCatching {
            if (candidate.canonicalFile.path.startsWith(dir.canonicalFile.path + File.separator) && candidate.exists()) {
                candidate.delete()
            }
        }
    }
}
