package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.storage.SafeAttachmentStorage
import com.example.domain.model.AttachmentRecord
import com.example.ui.i18n.JeebakStrings
import com.example.ui.i18n.p4
import com.example.ui.theme.JeebakTheme

data class DraftAttachment(
    val uriString: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val checksumSha256: String? = null
)

fun resolveDraftAttachment(context: Context, uri: Uri): DraftAttachment? {
    val copied = SafeAttachmentStorage.copyIntoPrivateStorage(context, uri)
    return copied.getOrNull()?.let { stored ->
        DraftAttachment(
            uriString = stored.contentUri,
            fileName = stored.sanitizedFileName,
            mimeType = stored.mimeType,
            sizeBytes = stored.sizeBytes,
            checksumSha256 = stored.checksumSha256
        )
    }
}

fun resolveDraftAttachmentResult(context: Context, uri: Uri): Result<DraftAttachment> {
    return SafeAttachmentStorage.copyIntoPrivateStorage(context, uri).map { stored ->
        DraftAttachment(
            uriString = stored.contentUri,
            fileName = stored.sanitizedFileName,
            mimeType = stored.mimeType,
            sizeBytes = stored.sizeBytes,
            checksumSha256 = stored.checksumSha256
        )
    }
}

fun openAttachmentUri(context: Context, uriString: String, mimeType: String): Boolean {
    if (!SafeAttachmentStorage.isSafeAttachmentUri(context, uriString)) return false
    return try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
        true
    } catch (_: Exception) {
        false
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> "${bytes / (1024L * 1024L)} MB"
    }
}

@Composable
fun rememberDocumentAttachmentLauncher(
    onPicked: (DraftAttachment) -> Unit,
    onRejected: (String) -> Unit = {}
): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            resolveDraftAttachmentResult(context, uri)
                .onSuccess(onPicked)
                .onFailure { err ->
                    onRejected(err.message ?: "Unsupported or unreadable attachment")
                }
        }
    }
    return { launcher.launch(arrayOf("image/*", "application/pdf")) }
}

@Composable
fun DraftAttachmentsCard(
    drafts: List<DraftAttachment>,
    strings: JeebakStrings,
    onAddDraft: (DraftAttachment) -> Unit,
    onRemoveDraft: (DraftAttachment) -> Unit,
    modifier: Modifier = Modifier
) {
    val p4 = strings.p4
    val pickDocument = rememberDocumentAttachmentLauncher(onPicked = onAddDraft)

    TonalCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (drafts.isEmpty()) p4.attachmentsTitle else p4.pendingAttachmentsCount(drafts.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = pickDocument,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pick_attachment_button")
                ) {
                    Text(p4.addAttachmentAction, style = MaterialTheme.typography.labelMedium)
                }
            }

            if (drafts.isNotEmpty()) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                drafts.forEach { draft ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (draft.mimeType.startsWith("image/")) {
                                    Icons.Rounded.Image
                                } else {
                                    Icons.Rounded.Description
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = draft.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFileSize(draft.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onRemoveDraft(draft) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = p4.removeAttachmentDesc,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SavedAttachmentsCard(
    attachments: List<AttachmentRecord>,
    strings: JeebakStrings,
    onAddAttachment: (DraftAttachment) -> Unit,
    onDeleteAttachment: (String) -> Unit,
    onOpenError: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val p4 = strings.p4
    val pickDocument = rememberDocumentAttachmentLauncher(onPicked = onAddAttachment)

    TonalCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${p4.attachmentsTitle} (${attachments.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = pickDocument,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_saved_attachment_button")
                ) {
                    Text(p4.addAttachmentAction, style = MaterialTheme.typography.labelMedium)
                }
            }

            if (attachments.isEmpty()) {
                Text(
                    text = p4.noAttachmentsHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                attachments.forEachIndexed { idx, att ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val opened = openAttachmentUri(context, att.localUri, att.mimeType)
                                if (!opened) onOpenError(p4.attachmentOpenError)
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = JeebakTheme.colors.infoContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    imageVector = if (att.mimeType.startsWith("image/")) {
                                        Icons.Rounded.Image
                                    } else {
                                        Icons.Rounded.Description
                                    },
                                    contentDescription = null,
                                    tint = JeebakTheme.colors.onInfoContainer,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = att.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFileSize(att.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val opened = openAttachmentUri(context, att.localUri, att.mimeType)
                                    if (!opened) onOpenError(p4.attachmentOpenError)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = p4.openAttachmentDesc,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteAttachment(att.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = p4.removeAttachmentDesc,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    if (idx < attachments.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
