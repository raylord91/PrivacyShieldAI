package it.privacyshield.ui.screens

import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.privacyshield.R
import it.privacyshield.ui.viewmodel.OcrUiState
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrRedactionDialog(
    state: OcrUiState,
    onDismiss: () -> Unit,
    onToggleBox: (String) -> Unit,
    onAddCustomBox: (RectF) -> Unit,
    onApplyTextToWorkspace: () -> Unit,
    onExportPng: (android.net.Uri) -> Unit,
    onExportFlatPdf: (android.net.Uri) -> Unit
) {
    if (!state.isOpen) return

    val pngSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri -> uri?.let(onExportPng) }

    val pdfSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let(onExportFlatPdf) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.ocr_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ocr_cd_close))
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.ocr_loading))
                        }
                    }
                } else {
                    val analysis = state.analysis
                    if (analysis != null) {
                        Text(
                            text = stringResource(R.string.ocr_instructions),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val aspect = (analysis.bitmap.width.toFloat() / analysis.bitmap.height.coerceAtLeast(1))
                            .coerceIn(0.45f, 2.2f)

                        var dragStart by remember { mutableStateOf<Offset?>(null) }
                        var dragCurrent by remember { mutableStateOf<Offset?>(null) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .background(Color.Black, RoundedCornerShape(12.dp))
                        ) {
                            Image(
                                bitmap = analysis.bitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.ocr_cd_image),
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )

                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(state.boxes) {
                                        detectTapGestures { offset ->
                                            val nx = offset.x / size.width.coerceAtLeast(1)
                                            val ny = offset.y / size.height.coerceAtLeast(1)
                                            val hit = state.boxes.lastOrNull { b ->
                                                nx in b.normalizedRect.left..b.normalizedRect.right &&
                                                    ny in b.normalizedRect.top..b.normalizedRect.bottom
                                            }
                                            if (hit != null) {
                                                onToggleBox(hit.id)
                                            }
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                dragStart = start
                                                dragCurrent = start
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                dragCurrent = change.position
                                            },
                                            onDragEnd = {
                                                val s = dragStart
                                                val e = dragCurrent
                                                if (s != null && e != null && size.width > 0 && size.height > 0) {
                                                    val left = (min(s.x, e.x) / size.width).coerceIn(0f, 1f)
                                                    val top = (min(s.y, e.y) / size.height).coerceIn(0f, 1f)
                                                    val right = (max(s.x, e.x) / size.width).coerceIn(0f, 1f)
                                                    val bottom = (max(s.y, e.y) / size.height).coerceIn(0f, 1f)
                                                    if ((right - left) > 0.02f && (bottom - top) > 0.015f) {
                                                        onAddCustomBox(RectF(left, top, right, bottom))
                                                    }
                                                }
                                                dragStart = null
                                                dragCurrent = null
                                            },
                                            onDragCancel = {
                                                dragStart = null
                                                dragCurrent = null
                                            }
                                        )
                                    }
                            ) {
                                state.boxes.forEach { box ->
                                    val r = box.normalizedRect
                                    val tl = Offset(r.left * size.width, r.top * size.height)
                                    val sz = Size(
                                        (r.right - r.left) * size.width,
                                        (r.bottom - r.top) * size.height
                                    )
                                    if (box.isSelected) {
                                        drawRect(color = Color.Black, topLeft = tl, size = sz)
                                        drawRect(
                                            color = Color(0xFF4BA3FF),
                                            topLeft = tl,
                                            size = sz,
                                            style = Stroke(width = 2f)
                                        )
                                    } else {
                                        drawRect(
                                            color = if (box.isSensitiveSuggestion) Color(0xFFF59E0B) else Color(0x8838BDF8),
                                            topLeft = tl,
                                            size = sz,
                                            style = Stroke(width = 2f)
                                        )
                                    }
                                }

                                val s = dragStart
                                val e = dragCurrent
                                if (s != null && e != null) {
                                    drawRect(
                                        color = Color(0xAA000000),
                                        topLeft = Offset(min(s.x, e.x), min(s.y, e.y)),
                                        size = Size(kotlin.math.abs(e.x - s.x), kotlin.math.abs(e.y - s.y))
                                    )
                                }
                            }
                        }

                        if (!state.statusMessage.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.statusMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        val selectedCount = state.boxes.count { it.isSelected }
                        Text(
                            text = stringResource(R.string.ocr_active_boxes, selectedCount, state.boxes.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pngSaver.launch("redacted_privacyshield.png") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ocr_export_png_button")
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null)
                                Spacer(Modifier.padding(3.dp))
                                Text(stringResource(R.string.ocr_export_png_btn))
                            }
                            OutlinedButton(
                                onClick = { pdfSaver.launch("redacted_flat.pdf") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ocr_export_pdf_button")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.padding(3.dp))
                                Text(stringResource(R.string.ocr_export_pdf_btn))
                            }
                        }

                        Button(
                            onClick = onApplyTextToWorkspace,
                            enabled = analysis.extractedText.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ocr_send_to_workspace_button")
                        ) {
                            Icon(Icons.Default.TextFields, contentDescription = null)
                            Spacer(Modifier.padding(4.dp))
                            Text(stringResource(R.string.ocr_send_workspace_btn))
                        }
                    }
                }
            }
        }
    }
}
