package com.versesaver.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.versesaver.app.importer.ImportDraft
import com.versesaver.app.importer.TextImport
import java.io.File
import kotlinx.coroutines.launch

/** Actions a screen can trigger. Dialogs (progress, errors, camera-denied) are shown by [rememberNoteImporter]. */
class NoteImporter(val pickPdf: () -> Unit, val scan: () -> Unit)

/**
 * Handles "Upload a PDF" and "Scan with camera". When reading finishes, [onDraft] receives the
 * result so the screen can open the editable preview.
 */
@Composable
fun rememberNoteImporter(onDraft: (ImportDraft) -> Unit): NoteImporter {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDenied by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    fun runImport(work: suspend () -> ImportDraft?) {
        busy = true
        scope.launch {
            val draft = try { work() } catch (e: Exception) { null }
            busy = false
            if (draft == null) {
                error = "Couldn't find any text. Try a clearer photo or a different file."
            } else {
                onDraft(draft)
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport { TextImport.fromPdf(context, uri) }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runImport { TextImport.fromImage(context, uri) }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = photoUri
        if (saved && uri != null) runImport { TextImport.fromImage(context, uri) }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "scans").apply { mkdirs() }
        val file = File.createTempFile("scan_", ".jpg", dir)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        photoUri = uri
        cameraLauncher.launch(uri)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else showDenied = true
    }

    if (busy) {
        AlertDialog(
            onDismissRequest = {},
            shape = CardShape,
            title = { Text("Reading your notes") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text("This can take a few seconds.")
                }
            },
            confirmButton = {}
        )
    }
    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            shape = CardShape,
            title = { Text("Nothing imported") },
            text = { Text(message) },
            confirmButton = {
                TextButton(colors = accentTextButtonColors(), onClick = { error = null }) { Text("OK") }
            }
        )
    }
    if (showDenied) {
        AlertDialog(
            onDismissRequest = { showDenied = false },
            shape = CardShape,
            title = { Text("Camera is off") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Verse Saver needs camera permission to scan. You can choose a photo from your gallery instead, or allow the camera in system settings.")
                    Spacer(Modifier.height(4.dp))
                    TextButton(colors = accentTextButtonColors(), onClick = { showDenied = false; openAppSettings(context) }) {
                        Text("Open settings")
                    }
                }
            },
            confirmButton = {
                TextButton(colors = accentTextButtonColors(), onClick = { showDenied = false; galleryLauncher.launch("image/*") }) {
                    Text("Choose photo")
                }
            },
            dismissButton = {
                TextButton(colors = accentTextButtonColors(), onClick = { showDenied = false }) { Text("Cancel") }
            }
        )
    }

    return NoteImporter(
        pickPdf = { pdfLauncher.launch(arrayOf("application/pdf")) },
        scan = {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (granted) launchCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    )
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    context.startActivity(intent)
}
