package it.privacyshield.nativefeature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import it.privacyshield.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.coroutines.resume

data class DocxRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false
)

data class DocxParagraph(
    val runs: List<DocxRun>
) {
    fun plainText(): String = runs.joinToString("") { it.text }
}

data class DocxTableRow(
    val cells: List<List<DocxParagraph>>
)

data class DocxTable(
    val rows: List<DocxTableRow>
)

sealed interface DocxBlock {
    data class ParagraphBlock(val paragraph: DocxParagraph) : DocxBlock
    data class TableBlock(val table: DocxTable) : DocxBlock
}

data class ImportedDocument(
    val fileName: String,
    val extension: String,
    val plainText: String,
    val docxBlocks: List<DocxBlock>? = null
)

class DocumentProcessor(private val context: Context) {

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBox() {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }
    }

    suspend fun importDocument(uri: Uri): ImportedDocument = withContext(Dispatchers.IO) {
        val fileName = queryFileName(uri) ?: "documento.txt"
        val ext = fileName.substringAfterLast('.', "txt").lowercase()
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error(context.getString(R.string.err_open_file))

        when (ext) {
            "docx" -> {
                val blocks = parseDocx(ByteArrayInputStream(bytes))
                val plain = renderDocxBlocksToPlainText(blocks)
                ImportedDocument(fileName, ext, plain, blocks)
            }
            "pdf" -> {
                val text = extractPdfTextWithOcrFallback(uri, bytes)
                ImportedDocument(fileName, ext, text, null)
            }
            else -> {
                ImportedDocument(fileName, ext, bytes.toString(Charsets.UTF_8), null)
            }
        }
    }

    suspend fun exportTxt(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: error(context.getString(R.string.err_write_txt))
    }

    suspend fun exportDocx(
        uri: Uri,
        content: String,
        sourceBlocks: List<DocxBlock>? = null,
        replacements: List<Pair<String, String>> = emptyList()
    ) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            if (sourceBlocks != null && replacements.isNotEmpty()) {
                val transformed = applyReplacementsToBlocks(sourceBlocks, replacements)
                writeDocxFromBlocks(out, transformed)
            } else {
                val paragraphs = content.split("\n").map { line ->
                    DocxBlock.ParagraphBlock(DocxParagraph(listOf(DocxRun(line))))
                }
                writeDocxFromBlocks(out, paragraphs)
            }
        } ?: error(context.getString(R.string.err_write_docx))
    }

    suspend fun exportFormattedPdf(
        uri: Uri,
        title: String,
        sessionBadge: String,
        content: String
    ) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            val pdfDoc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 44
            val contentWidth = pageWidth - margin * 2

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 76, 129)
                textSize = 14f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(90, 100, 115)
                textSize = 9.5f
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 11f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }

            val fullLayout = StaticLayout.Builder.obtain(
                content, 0, content.length, bodyPaint, contentWidth
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()

            val totalLines = fullLayout.lineCount
            var currentLine = 0
            var pageNum = 1

            while (currentLine < totalLines || pageNum == 1) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas

                var yCursor = margin.toFloat()
                if (pageNum == 1) {
                    canvas.drawText(title, margin.toFloat(), yCursor + 14f, headerPaint)
                    yCursor += 22f
                    canvas.drawText(context.getString(R.string.pdf_meta_banner, sessionBadge), margin.toFloat(), yCursor + 10f, metaPaint)
                    yCursor += 20f
                }

                val availableHeight = (pageHeight - margin - yCursor).toInt()
                val startTop = if (currentLine < totalLines) fullLayout.getLineTop(currentLine) else 0
                var endLine = currentLine
                while (endLine < totalLines && (fullLayout.getLineBottom(endLine) - startTop) <= availableHeight) {
                    endLine++
                }
                if (endLine == currentLine && currentLine < totalLines) {
                    endLine = currentLine + 1
                }

                if (currentLine < totalLines) {
                    canvas.save()
                    canvas.translate(margin.toFloat(), yCursor - startTop.toFloat())
                    for (line in currentLine until endLine) {
                        val lineStart = fullLayout.getLineStart(line)
                        val lineEnd = fullLayout.getLineEnd(line)
                        val lineText = content.substring(lineStart, lineEnd).trimEnd('\n')
                        val baseline = fullLayout.getLineBaseline(line).toFloat()
                        canvas.drawText(lineText, 0f, baseline, bodyPaint)
                    }
                    canvas.restore()
                }

                canvas.drawText(context.getString(R.string.pdf_footer_page, pageNum), (pageWidth - margin - 45).toFloat(), (pageHeight - 20).toFloat(), metaPaint)
                pdfDoc.finishPage(page)

                currentLine = endLine
                pageNum++
                if (currentLine >= totalLines) break
            }

            pdfDoc.writeTo(out)
            pdfDoc.close()
        } ?: error(context.getString(R.string.err_write_pdf))
    }

    private fun parseDocx(stream: InputStream): List<DocxBlock> {
        var documentXml: ByteArray? = null
        ZipInputStream(stream).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    documentXml = zip.readBytes()
                    break
                }
                entry = zip.nextEntry
            }
        }
        val xmlBytes = documentXml ?: return emptyList()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val bodyList = doc.getElementsByTagNameNS("*", "body")
        if (bodyList.length == 0) return emptyList()
        val body = bodyList.item(0)
        val blocks = mutableListOf<DocxBlock>()

        val children = body.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            when (node.localName) {
                "p" -> blocks += DocxBlock.ParagraphBlock(parseParagraphElement(node))
                "tbl" -> blocks += DocxBlock.TableBlock(parseTableElement(node))
            }
        }
        return blocks
    }

    private fun parseParagraphElement(pElem: Element): DocxParagraph {
        val runs = mutableListOf<DocxRun>()
        val children = pElem.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.localName == "r") {
                var bold = false
                var italic = false
                val textBuilder = StringBuilder()
                val rChildren = node.childNodes
                for (j in 0 until rChildren.length) {
                    val sub = rChildren.item(j) as? Element ?: continue
                    when (sub.localName) {
                        "rPr" -> {
                            val props = sub.childNodes
                            for (k in 0 until props.length) {
                                val prop = props.item(k) as? Element ?: continue
                                if (prop.localName == "b") bold = true
                                if (prop.localName == "i") italic = true
                            }
                        }
                        "t" -> textBuilder.append(sub.textContent ?: "")
                        "tab" -> textBuilder.append("\t")
                        "br" -> textBuilder.append("\n")
                    }
                }
                if (textBuilder.isNotEmpty()) {
                    runs += DocxRun(textBuilder.toString(), bold = bold, italic = italic)
                }
            }
        }
        return DocxParagraph(runs)
    }

    private fun parseTableElement(tblElem: Element): DocxTable {
        val rows = mutableListOf<DocxTableRow>()
        val rowNodes = tblElem.childNodes
        for (i in 0 until rowNodes.length) {
            val tr = rowNodes.item(i) as? Element ?: continue
            if (tr.localName != "tr") continue
            val cells = mutableListOf<List<DocxParagraph>>()
            val trChildren = tr.childNodes
            for (j in 0 until trChildren.length) {
                val tc = trChildren.item(j) as? Element ?: continue
                if (tc.localName != "tc") continue
                val cellParagraphs = mutableListOf<DocxParagraph>()
                val tcChildren = tc.childNodes
                for (k in 0 until tcChildren.length) {
                    val p = tcChildren.item(k) as? Element ?: continue
                    if (p.localName == "p") {
                        cellParagraphs += parseParagraphElement(p)
                    }
                }
                cells += cellParagraphs
            }
            if (cells.isNotEmpty()) rows += DocxTableRow(cells)
        }
        return DocxTable(rows)
    }

    private fun renderDocxBlocksToPlainText(blocks: List<DocxBlock>): String {
        return blocks.joinToString("\n") { block ->
            when (block) {
                is DocxBlock.ParagraphBlock -> block.paragraph.plainText()
                is DocxBlock.TableBlock -> block.table.rows.joinToString("\n") { row ->
                    row.cells.joinToString(" | ") { cell ->
                        cell.joinToString(" ") { it.plainText() }
                    }
                }
            }
        }
    }

    private fun applyReplacementsToBlocks(
        blocks: List<DocxBlock>,
        replacements: List<Pair<String, String>>
    ): List<DocxBlock> {
        fun replaceText(input: String): String {
            var out = input
            for ((orig, repl) in replacements) {
                if (orig.isNotEmpty()) {
                    out = out.replace(orig, repl)
                }
            }
            return out
        }

        return blocks.map { block ->
            when (block) {
                is DocxBlock.ParagraphBlock -> DocxBlock.ParagraphBlock(
                    DocxParagraph(block.paragraph.runs.map { it.copy(text = replaceText(it.text)) })
                )
                is DocxBlock.TableBlock -> DocxBlock.TableBlock(
                    DocxTable(
                        block.table.rows.map { row ->
                            DocxTableRow(
                                row.cells.map { cell ->
                                    cell.map { p -> DocxParagraph(p.runs.map { it.copy(text = replaceText(it.text)) }) }
                                }
                            )
                        }
                    )
                )
            }
        }
    }

    private fun writeDocxFromBlocks(out: OutputStream, blocks: List<DocxBlock>) {
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val docXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            for (block in blocks) {
                when (block) {
                    is DocxBlock.ParagraphBlock -> appendParagraphXml(this, block.paragraph)
                    is DocxBlock.TableBlock -> {
                        append("<w:tbl>")
                        for (row in block.table.rows) {
                            append("<w:tr>")
                            for (cell in row.cells) {
                                append("<w:tc>")
                                if (cell.isEmpty()) {
                                    append("<w:p/>")
                                } else {
                                    cell.forEach { appendParagraphXml(this, it) }
                                }
                                append("</w:tc>")
                            }
                            append("</w:tr>")
                        }
                        append("</w:tbl>")
                    }
                }
            }
            append("""<w:sectPr/></w:body></w:document>""")
        }

        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(contentTypes.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(rels.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(docXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    private fun appendParagraphXml(sb: StringBuilder, paragraph: DocxParagraph) {
        sb.append("<w:p>")
        for (run in paragraph.runs) {
            sb.append("<w:r>")
            if (run.bold || run.italic) {
                sb.append("<w:rPr>")
                if (run.bold) sb.append("<w:b/>")
                if (run.italic) sb.append("<w:i/>")
                sb.append("</w:rPr>")
            }
            sb.append("""<w:t xml:space="preserve">""")
            sb.append(escapeXml(run.text))
            sb.append("</w:t></w:r>")
        }
        sb.append("</w:p>")
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private suspend fun extractPdfTextWithOcrFallback(uri: Uri, pdfBytes: ByteArray): String {
        ensurePdfBox()
        val extracted = runCatching {
            PDDocument.load(ByteArrayInputStream(pdfBytes)).use { doc ->
                PDFTextStripper().getText(doc).trim()
            }
        }.getOrDefault("")

        if (extracted.length >= 20) return extracted

        // Fallback: render PDF pages to Bitmap and run offline ML Kit OCR
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return extracted
        val ocrRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val sb = StringBuilder()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageLimit = minOf(renderer.pageCount, 10)
                for (i in 0 until pageLimit) {
                    renderer.openPage(i).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val pageText = runMlKitOcr(ocrRecognizer, bitmap)
                        bitmap.recycle()
                        if (pageText.isNotBlank()) {
                            if (sb.isNotEmpty()) sb.append("\n\n")
                            sb.append(pageText)
                        }
                    }
                }
            }
        }
        return sb.toString().ifBlank { extracted }
    }

    private suspend fun runMlKitOcr(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        bitmap: Bitmap
    ): String = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result -> cont.resume(result.text) }
            .addOnFailureListener { cont.resume("") }
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }
}
