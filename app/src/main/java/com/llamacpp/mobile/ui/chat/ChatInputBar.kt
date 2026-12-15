package com.llamacpp.mobile.ui.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.domain.model.AttachedFile
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import com.llamacpp.mobile.ui.util.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMAGES = 4
private const val MAX_FILES = 3
private const val MAX_FILE_BYTES = 100 * 1024

/**
 * Minimal floating pill composer (`24dp` radius, `6dp` symmetric inset around
 * `36dp` circular controls = exact concentric `18dp` inner radius). Uses native
 * [TextFieldState] directly for zero-lag Gboard typing and swipe input.
 */
@Composable
fun ChatInputBar(
    inputState: TextFieldState,
    inputFocusable: Boolean = true,
    generatingHere: Boolean,
    generatingElsewhere: Boolean,
    modelSelected: Boolean,
    supportsVision: Boolean,
    sharedImageUri: Uri? = null,
    onSharedImageConsumed: () -> Unit = {},
    onSubmit: (text: String, images: List<String>, files: List<AttachedFile>) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var images by remember { mutableStateOf(listOf<String>()) }
    var files by remember { mutableStateOf(listOf<AttachedFile>()) }
    var loadingAttachment by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }

    fun ingestImage(uri: Uri) {
        if (images.size >= MAX_IMAGES) return
        scope.launch {
            loadingAttachment = true
            val dataUri = withContext(Dispatchers.IO) { runCatching { encodeAttachment(context, uri) }.getOrNull() }
            loadingAttachment = false
            if (dataUri != null && images.size < MAX_IMAGES) {
                images = images + dataUri
            } else if (dataUri == null) {
                Toast.makeText(context, "Could not load image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(sharedImageUri) {
        if (sharedImageUri != null) {
            ingestImage(sharedImageUri)
            onSharedImageConsumed()
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) ingestImage(uri)
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || files.size >= MAX_FILES) return@rememberLauncherForActivityResult
        scope.launch {
            loadingAttachment = true
            val loaded = withContext(Dispatchers.IO) { readTextAttachment(context, uri) }
            loadingAttachment = false
            loaded.onSuccess { file ->
                if (files.size < MAX_FILES) files = files + file
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Could not read file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val colors = LocalLlamaColors.current
    val textEmpty = inputState.text.isEmpty()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.elevatedSurface,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (images.isNotEmpty() || files.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        images.forEachIndexed { index, uri ->
                            androidx.compose.runtime.key(uri) {
                                Box(Modifier.size(56.dp)) {
                                    DataUriImage(
                                        dataUri = uri,
                                        allowFullscreen = true,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .align(Alignment.BottomStart)
                                            .border(1.dp, colors.border, RoundedCornerShape(10.dp)),
                                    )
                                    RemoveBadge(
                                        onClick = { images = images.filterIndexed { i, _ -> i != index } },
                                        modifier = Modifier.align(Alignment.TopEnd),
                                    )
                                }
                            }
                        }
                        files.forEachIndexed { index, file ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        AppIcons.FileText,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = colors.statusOnline,
                                    )
                                    Text(
                                        text = "${file.name} · ${formatBytes(file.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable { files = files.filterIndexed { i, _ -> i != index } },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            AppIcons.Close,
                                            contentDescription = "Remove file",
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Single crisp concentric row: [ + ]  Ask anything…  [ ↑ ]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(
                                    enabled = !loadingAttachment &&
                                        ((supportsVision && images.size < MAX_IMAGES) || files.size < MAX_FILES),
                                ) {
                                    if (supportsVision) {
                                        showAttachMenu = true
                                    } else {
                                        pickFile.launch(arrayOf("text/*", "application/json", "application/xml", "*/*"))
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loadingAttachment) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 1.8.dp)
                            } else {
                                Icon(
                                    imageVector = AppIcons.Plus,
                                    contentDescription = "Attach",
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false },
                        ) {
                            if (supportsVision) {
                                DropdownMenuItem(
                                    text = { Text("Attach image") },
                                    leadingIcon = { Icon(AppIcons.Image, null, Modifier.size(18.dp)) },
                                    enabled = images.size < MAX_IMAGES,
                                    onClick = {
                                        showAttachMenu = false
                                        pickImage.launch("image/*")
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Attach text / code file") },
                                leadingIcon = { Icon(AppIcons.Paperclip, null, Modifier.size(18.dp)) },
                                enabled = files.size < MAX_FILES,
                                onClick = {
                                    showAttachMenu = false
                                    pickFile.launch(arrayOf("text/*", "application/json", "application/xml", "*/*"))
                                },
                            )
                        }
                    }

                    val composerTextStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 36.dp)
                            .clickable(
                                enabled = inputFocusable,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { focusRequester.requestFocus() }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (textEmpty) {
                            Text(
                                text = when {
                                    generatingElsewhere -> "Generating in another chat…"
                                    !modelSelected -> "Select a model to chat"
                                    else -> "Message"
                                },
                                style = composerTextStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                        BasicTextField(
                            state = inputState,
                            enabled = inputFocusable,
                            textStyle = composerTextStyle,
                            cursorBrush = SolidColor(colors.statusOnline),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties { canFocus = inputFocusable }
                                .focusRequester(focusRequester),
                        )
                    }

                    val hasContent = inputState.text.isNotBlank() || images.isNotEmpty() || files.isNotEmpty()
                    val canSend = modelSelected && !generatingElsewhere && hasContent
                    Surface(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            if (generatingHere) {
                                onStop()
                            } else if (canSend) {
                                val text = inputState.text.toString().trim()
                                inputState.clearText()
                                onSubmit(text, images, files)
                                images = emptyList()
                                files = emptyList()
                            }
                        },
                        enabled = generatingHere || canSend,
                        shape = CircleShape,
                        color = when {
                            generatingHere -> MaterialTheme.colorScheme.error
                            canSend -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = when {
                            generatingHere -> MaterialTheme.colorScheme.onError
                            canSend -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(targetState = generatingHere, label = "sendStop") { isGen ->
                                Icon(
                                    imageVector = if (isGen) AppIcons.Stop else AppIcons.ArrowUp,
                                    contentDescription = if (isGen) "Stop" else "Send",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoveBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AppIcons.Close,
            contentDescription = "Remove",
            tint = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.size(12.dp),
        )
    }
}

private fun readTextAttachment(context: Context, uri: Uri): Result<AttachedFile> = runCatching {
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment.txt"

    val bytes = resolver.openInputStream(uri)?.use { stream ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < MAX_FILE_BYTES) {
            val read = stream.read(buf, 0, minOf(buf.size, MAX_FILE_BYTES - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        out.toByteArray()
    } ?: error("Cannot open file")

    val sampleSize = minOf(bytes.size, 1024)
    val looksBinary = (0 until sampleSize).any { bytes[it] == 0.toByte() }
    if (looksBinary) error("Only plain-text and code files can be attached as documents.")

    val text = String(bytes, Charsets.UTF_8)
    if (text.isBlank()) error("File is empty.")
    AttachedFile(name = name, content = text)
}
