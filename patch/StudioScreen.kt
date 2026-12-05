package crescentric.freeprint.otg.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class StudioPage(val uri: Uri, val title: String, val pdfPage: Int?, val rotation: Int = 0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            title = {
                Column {
                    Text("PrintStudio", fontWeight = FontWeight.Bold)
                    Text("Document and image tools", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tab == 0) Button(onClick = { tab = 0 }, modifier = Modifier.weight(1f)) { Text("PDF Studio") }
                else OutlinedButton(onClick = { tab = 0 }, modifier = Modifier.weight(1f)) { Text("PDF Studio") }
                if (tab == 1) Button(onClick = { tab = 1 }, modifier = Modifier.weight(1f)) { Text("Image Studio") }
                else OutlinedButton(onClick = { tab = 1 }, modifier = Modifier.weight(1f)) { Text("Image Studio") }
            }
            Spacer(Modifier.height(12.dp))
            if (tab == 0) PdfEditorContent() else ImageEditorContent()
        }
    }
}

@Composable
private fun PdfEditorContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember { mutableStateListOf<StudioPage>() }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Open one or more PDFs or images to begin.") }
    var showClear by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            status = "Reading documents…"
            try {
                val added = withContext(Dispatchers.IO) { uris.flatMap { discoverPages(context, it) } }
                pages.addAll(added)
                status = "Added ${added.size} page(s). Reorder, rotate or remove pages, then export."
            } catch (e: Exception) {
                status = "Could not open file: ${e.message ?: "unsupported or damaged document"}"
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }, modifier = Modifier.weight(1f), enabled = !busy) {
                Icon(Icons.Default.Add, contentDescription = null); Text(" Add files")
            }
            OutlinedButton(onClick = { showClear = true }, enabled = pages.isNotEmpty() && !busy) {
                Icon(Icons.Default.Delete, contentDescription = null); Text(" Clear")
            }
        }
        Text("${pages.size} page(s) in the document", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("Combine PDFs and images, reorder pages, rotate pages, or remove pages.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(status, style = MaterialTheme.typography.bodySmall)
        } else Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(pages, key = { index, page -> "${page.uri}#${page.pdfPage ?: 0}#${index}" }) { index, page ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (page.pdfPage == null) Icons.Default.ImageIcon else Icons.Default.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Page ${index + 1}", fontWeight = FontWeight.SemiBold)
                            Text(if (page.pdfPage == null) page.title else "${page.title} · source page ${(page.pdfPage ?: 0) + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            if (page.rotation != 0) Text("Rotated ${page.rotation}°", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { if (index > 0) { val p = pages.removeAt(index); pages.add(index - 1, p) } }, enabled = index > 0 && !busy) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move page up") }
                        IconButton(onClick = { if (index < pages.lastIndex) { val p = pages.removeAt(index); pages.add(index + 1, p) } }, enabled = index < pages.lastIndex && !busy) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move page down") }
                        IconButton(onClick = { pages[index] = page.copy(rotation = (page.rotation + 90) % 360) }, enabled = !busy) { Icon(Icons.Default.RotateRight, contentDescription = "Rotate page") }
                        IconButton(onClick = { pages.removeAt(index) }, enabled = !busy) { Icon(Icons.Default.Delete, contentDescription = "Remove page") }
                    }
                }
            }
        }
        Button(
            onClick = {
                val snapshot = pages.toList()
                scope.launch {
                    busy = true
                    status = "Creating PDF…"
                    try {
                        val destination = withContext(Dispatchers.IO) { exportPagesAsPdf(context, snapshot) }
                        status = "Saved PDF: ${destination}"
                    } catch (e: Exception) {
                        status = "Export failed: ${e.message ?: "unknown error"}"
                    } finally { busy = false }
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = pages.isNotEmpty() && !busy,
        ) { Icon(Icons.Default.Save, contentDescription = null); Text("  Export combined PDF") }
    }

    if (showClear) AlertDialog(
        onDismissRequest = { showClear = false },
        title = { Text("Clear document?") },
        text = { Text("Remove all pages from this editing session? Original files will not be changed.") },
        confirmButton = { TextButton(onClick = { pages.clear(); showClear = false; status = "Open one or more PDFs or images to begin." }) { Text("Clear pages") } },
        dismissButton = { TextButton(onClick = { showClear = false }) { Text("Cancel") } },
    )
}

private fun discoverPages(context: Context, uri: Uri): List<StudioPage> {
    val name = queryDisplayName(context, uri) ?: "Imported file"
    val type = context.contentResolver.getType(uri).orEmpty()
    if (type.equals("application/pdf", true) || name.endsWith(".pdf", true)) {
        val fd = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Cannot open PDF")
        fd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer -> return (0 until renderer.pageCount).map { StudioPage(uri, name, it) } }
        }
    }
    if (type.startsWith("image/") || name.substringAfterLast('.', "").lowercase() in listOf("jpg", "jpeg", "png", "webp", "bmp")) {
        return listOf(StudioPage(uri, name, null))
    }
    error("Choose a PDF or image file")
}

private fun queryDisplayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }

private fun renderStudioPage(context: Context, item: StudioPage): Bitmap {
    val source = if (item.pdfPage != null) {
        val fd = context.contentResolver.openFileDescriptor(item.uri, "r") ?: error("Cannot open PDF")
        fd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(item.pdfPage).use { page ->
                    val scale = min(1600f / page.width.toFloat(), 1600f / page.height.toFloat())
                    val width = max(1, (page.width * scale).roundToInt())
                    val height = max(1, (page.height * scale).roundToInt())
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    } else context.contentResolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it) } ?: error("Cannot decode image")
    if (item.rotation == 0) return source
    val matrix = Matrix().apply { postRotate(item.rotation.toFloat()) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).also { source.recycle() }
}

private fun exportPagesAsPdf(context: Context, pages: List<StudioPage>): String {
    val pdf = PdfDocument()
    try {
        pages.forEachIndexed { index, item ->
            val bitmap = renderStudioPage(context, item)
            val landscape = bitmap.width > bitmap.height
            val pageWidth = if (landscape) 842 else 595
            val pageHeight = if (landscape) 595 else 842
            val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
            val page = pdf.startPage(info)
            page.canvas.drawColor(android.graphics.Color.WHITE)
            val scale = min(pageWidth.toFloat() / bitmap.width, pageHeight.toFloat() / bitmap.height)
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            val left = (pageWidth - drawWidth) / 2f
            val top = (pageHeight - drawHeight) / 2f
            page.canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawWidth, top + drawHeight), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)
            bitmap.recycle()
        }
        return writePdfToDownloads(context, pdf)
    } finally { pdf.close() }
}

private fun writePdfToDownloads(context: Context, pdf: PdfDocument): String {
    val name = "PrintStudio_${System.currentTimeMillis()}.pdf"
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PrintStudio")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Could not create file in Downloads")
        try {
            context.contentResolver.openOutputStream(uri)?.use { pdf.writeTo(it) } ?: error("Could not write PDF")
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            return "Downloads/PrintStudio/${name}"
        } catch (e: Exception) { context.contentResolver.delete(uri, null, null); throw e }
    }
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "PrintStudio").apply { mkdirs() }
    val file = File(dir, name)
    FileOutputStream(file).use { pdf.writeTo(it) }
    return file.absolutePath
}

@Composable
private fun ImageEditorContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var rotation by rememberSaveable { mutableIntStateOf(0) }
    var grayscale by rememberSaveable { mutableStateOf(false) }
    var crop by rememberSaveable { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Open a photo to edit it on your phone.") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: error("Cannot open image")
                }
                original = bitmap
                rotation = 0; grayscale = false; crop = false; brightness = 0f
                status = "Image loaded. The original file stays untouched."
            } catch (e: Exception) {
                status = "Could not open image: ${e.message ?: "unsupported file"}"
            } finally { busy = false }
        }
    }

    val edited = remember(original, rotation, grayscale, crop, brightness) {
        original?.let { transformImage(it, rotation, grayscale, crop, brightness) }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
            Icon(Icons.Default.Add, contentDescription = null); Text("  Open image")
        }
        if (edited != null) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Image(bitmap = edited.asImageBitmap(), contentDescription = "Edited image preview",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(8.dp), contentScale = ContentScale.Fit)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { rotation = (rotation + 90) % 360 }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.RotateRight, contentDescription = null); Text(" Rotate")
                }
                OutlinedButton(onClick = { grayscale = !grayscale }, modifier = Modifier.weight(1f)) { Text(if (grayscale) "Restore colour" else "B&W") }
                OutlinedButton(onClick = { crop = !crop }, modifier = Modifier.weight(1f)) { Text(if (crop) "Uncrop" else "Crop") }
            }
            Text("Brightness", style = MaterialTheme.typography.labelLarge)
            Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -0.35f..0.35f)
            Button(
                onClick = {
                    val output = edited
                    scope.launch {
                        busy = true
                        try {
                            val destination = withContext(Dispatchers.IO) { saveImageToDownloads(context, output) }
                            status = "Saved image: ${destination}"
                        } catch (e: Exception) {
                            status = "Save failed: ${e.message ?: "unknown error"}"
                        } finally { busy = false }
                    }
                },
                modifier = Modifier.fillMaxWidth(), enabled = !busy,
            ) { Icon(Icons.Default.Save, contentDescription = null); Text("  Save edited image") }
        } else {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.ImageIcon, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Image editor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Rotate, crop the centre, convert to black and white, adjust brightness and save a new copy.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun transformImage(source: Bitmap, rotation: Int, grayscale: Boolean, crop: Boolean, brightness: Float): Bitmap {
    val rotated = if (rotation == 0) source else {
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
    val cropped = if (crop && rotated.width > 20 && rotated.height > 20) {
        val dx = (rotated.width * 0.05f).roundToInt()
        val dy = (rotated.height * 0.05f).roundToInt()
        Bitmap.createBitmap(rotated, dx, dy, rotated.width - dx * 2, rotated.height - dy * 2)
    } else rotated
    val result = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
    val matrix = ColorMatrix()
    if (grayscale) matrix.setSaturation(0f)
    val offset = brightness * 255f
    matrix.postConcat(ColorMatrix(floatArrayOf(
        1f, 0f, 0f, 0f, offset, 0f, 1f, 0f, 0f, offset,
        0f, 0f, 1f, 0f, offset, 0f, 0f, 0f, 1f, 0f,
    )))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
    Canvas(result).drawBitmap(cropped, 0f, 0f, paint)
    if (rotated !== source && rotated !== cropped) rotated.recycle()
    if (cropped !== source && cropped !== rotated) cropped.recycle()
    return result
}

private fun saveImageToDownloads(context: Context, bitmap: Bitmap): String {
    val name = "PrintStudio_${System.currentTimeMillis()}.jpg"
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PrintStudio")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not create image file")
        try {
            context.contentResolver.openOutputStream(uri)?.use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) error("Image encoding failed")
            } ?: error("Could not write image")
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            return "Pictures/PrintStudio/${name}"
        } catch (e: Exception) { context.contentResolver.delete(uri, null, null); throw e }
    }
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "PrintStudio").apply { mkdirs() }
    val file = File(dir, name)
    FileOutputStream(file).use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) error("Image encoding failed") }
    return file.absolutePath
}
