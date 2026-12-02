package com.example.utils

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class XlsxSheetData(
    val name: String,
    val headers: List<String>,
    val rows: List<List<Any?>>,
    val summaryPairs: List<Pair<String, String>> = emptyList(),
    val highlightLastRowAsTotal: Boolean = false
)

object MamoXlsxExporter {

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun generateWorkbookForReport(
        context: Context,
        filePrefix: String,
        sheets: List<XlsxSheetData>,
        storeName: String = "متجر خردوات المامو",
        managerName: String = "أحمد نوار المامو",
        periodLabel: String = ""
    ): File {
        require(sheets.isNotEmpty()) { "يجب وجود ورقة واحدة على الأقل في ملف Excel" }
        val sanitizedSheets = deduplicateSheetNames(sheets)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cleanPrefix = filePrefix.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "mamo_report" }
        val outFile = File(dir, "${cleanPrefix}_${System.currentTimeMillis()}.xlsx")

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", buildContentTypesXml(sanitizedSheets.size))
            writeZipEntry(zos, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zos, "xl/workbook.xml", buildWorkbookXml(sanitizedSheets.map { it.first }))
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sanitizedSheets.size))
            writeZipEntry(zos, "xl/styles.xml", buildStylesXml())

            sanitizedSheets.forEachIndexed { idx, (_, sheet) ->
                val sheetPath = "xl/worksheets/sheet${idx + 1}.xml"
                val xml = buildWorksheetXml(
                    sheet = sheet,
                    storeName = storeName,
                    managerName = managerName,
                    periodLabel = periodLabel
                )
                writeZipEntry(zos, sheetPath, xml)
            }
        }
        return outFile
    }

    private fun writeZipEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun deduplicateSheetNames(sheets: List<XlsxSheetData>): List<Pair<String, XlsxSheetData>> {
        val used = mutableSetOf<String>()
        return sheets.mapIndexed { idx, sheet ->
            var base = sheet.name
                .replace(Regex("""[\\/*?:\[\]]"""), " ")
                .trim()
                .ifBlank { "ورقة_${idx + 1}" }
            if (base.length > 31) base = base.take(31).trim()
            var candidate = base
            var n = 2
            while (candidate in used) {
                val suffix = " $n"
                candidate = base.take((31 - suffix.length).coerceAtLeast(1)) + suffix
                n++
            }
            used.add(candidate)
            candidate to sheet
        }
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        appendLine("""  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        appendLine("""  <Default Extension="xml" ContentType="application/xml"/>""")
        appendLine("""  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        appendLine("""  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            appendLine("""  <Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun buildRootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun buildWorkbookXml(sheetNames: List<String>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        appendLine("""  <sheets>""")
        sheetNames.forEachIndexed { idx, name ->
            val id = idx + 1
            appendLine("""    <sheet name="${escapeXmlAttr(name)}" sheetId="$id" r:id="rId$id"/>""")
        }
        appendLine("""  </sheets>""")
        append("""</workbook>""")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        appendLine("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            appendLine("""  <Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        appendLine("""  <Relationship Id="rIdStyle" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""</Relationships>""")
    }

    private fun buildStylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <numFmts count="1">
            <numFmt numFmtId="164" formatCode="#,##0.00"/>
          </numFmts>
          <fonts count="4">
            <font><sz val="11"/><color rgb="FF111827"/><name val="Arial"/></font>
            <font><b/><sz val="11"/><color rgb="FFE5B84B"/><name val="Arial"/></font>
            <font><b/><sz val="13"/><color rgb="FFD4AF37"/><name val="Arial"/></font>
            <font><b/><sz val="11"/><color rgb="FF111827"/><name val="Arial"/></font>
          </fonts>
          <fills count="5">
            <fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF141820"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
          </fills>
          <borders count="2">
            <border><left/><right/><top/><bottom/><diagonal/></border>
            <border>
              <left style="thin"><color rgb="FFD1D5DB"/></left>
              <right style="thin"><color rgb="FFD1D5DB"/></right>
              <top style="thin"><color rgb="FFD1D5DB"/></top>
              <bottom style="thin"><color rgb="FFD1D5DB"/></bottom>
              <diagonal/>
            </border>
          </borders>
          <cellStyleXfs count="1">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
          </cellStyleXfs>
          <cellXfs count="7">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyAlignment="1" applyBorder="1"><alignment horizontal="right" vertical="center" readingOrder="2" wrapText="1"/></xf>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyAlignment="1" applyBorder="1"><alignment horizontal="center" vertical="center" readingOrder="2" wrapText="1"/></xf>
            <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyAlignment="1" applyBorder="1"><alignment horizontal="right" vertical="center" readingOrder="2"/></xf>
            <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyAlignment="1" applyBorder="1"><alignment horizontal="right" vertical="center" readingOrder="2"/></xf>
            <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyAlignment="1" applyBorder="1"><alignment horizontal="right" vertical="center" readingOrder="2"/></xf>
            <xf numFmtId="164" fontId="3" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyAlignment="1" applyBorder="1"><alignment horizontal="right" vertical="center" readingOrder="2"/></xf>
            <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyAlignment="1" applyBorder="1"><alignment horizontal="right" vertical="center" readingOrder="2"/></xf>
          </cellXfs>
        </styleSheet>
    """.trimIndent()

    private fun buildWorksheetXml(
        sheet: XlsxSheetData,
        storeName: String,
        managerName: String,
        periodLabel: String
    ): String {
        val colCount = maxOf(sheet.headers.size, sheet.rows.maxOfOrNull { it.size } ?: 0, 2)
        val colWidths = DoubleArray(colCount) { 16.0 }

        fun registerWidth(colIdx: Int, text: String) {
            if (colIdx in colWidths.indices) {
                val needed = (text.length + 6).coerceIn(14, 42).toDouble()
                if (needed > colWidths[colIdx]) colWidths[colIdx] = needed
            }
        }

        sheet.headers.forEachIndexed { idx, h -> registerWidth(idx, h) }
        sheet.summaryPairs.forEach { (k, v) ->
            registerWidth(0, k)
            registerWidth(1, v)
        }
        sheet.rows.forEach { row ->
            row.forEachIndexed { idx, v -> registerWidth(idx, v?.toString().orEmpty()) }
        }

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            appendLine("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            appendLine("""  <sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>""")
            appendLine("""  <cols>""")
            colWidths.forEachIndexed { i, w ->
                val c = i + 1
                appendLine("""    <col min="$c" max="$c" width="$w" customWidth="1"/>""")
            }
            appendLine("""  </cols>""")
            appendLine("""  <sheetData>""")

            var rowIndex = 1

            // Row 1: Branded header banner
            appendRow(this, rowIndex++, listOf(
                "$storeName | إدارة: $managerName — ${sheet.name}" to 2,
                (if (periodLabel.isNotBlank()) "الفترة: $periodLabel" else "") to 2
            ))

            // Optional summary pairs
            if (sheet.summaryPairs.isNotEmpty()) {
                sheet.summaryPairs.forEach { (label, value) ->
                    appendRow(this, rowIndex++, listOf(label to 3, value to 0))
                }
                rowIndex++ // Blank separator row
            }

            // Table headers
            if (sheet.headers.isNotEmpty()) {
                appendRow(this, rowIndex++, sheet.headers.map { it to 1 })
            }

            // Table data rows
            val lastDataIdx = sheet.rows.lastIndex
            sheet.rows.forEachIndexed { rIdx, row ->
                val isTotalRow = sheet.highlightLastRowAsTotal && rIdx == lastDataIdx
                appendLine("""    <row r="$rowIndex">""")
                row.forEachIndexed { cIdx, cellVal ->
                    val ref = "${colLetter(cIdx)}$rowIndex"
                    when (cellVal) {
                        is Number -> {
                            val d = cellVal.toDouble()
                            val safe = if (d.isFinite()) d else 0.0
                            val style = if (isTotalRow) 5 else 4
                            appendLine("""      <c r="$ref" s="$style" t="n"><v>$safe</v></c>""")
                        }
                        else -> {
                            val txt = sanitizeXmlText(cellVal?.toString().orEmpty())
                            val style = if (isTotalRow) 6 else 0
                            appendLine("""      <c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">$txt</t></is></c>""")
                        }
                    }
                }
                appendLine("""    </row>""")
                rowIndex++
            }

            appendLine("""  </sheetData>""")
            append("""</worksheet>""")
        }
    }

    private fun appendRow(sb: StringBuilder, rowIndex: Int, cells: List<Pair<String, Int>>) {
        sb.appendLine("""    <row r="$rowIndex">""")
        cells.forEachIndexed { cIdx, (rawText, style) ->
            val ref = "${colLetter(cIdx)}$rowIndex"
            val txt = sanitizeXmlText(rawText)
            sb.appendLine("""      <c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">$txt</t></is></c>""")
        }
        sb.appendLine("""    </row>""")
    }

    private fun colLetter(index0: Int): String {
        var idx = index0
        val sb = StringBuilder()
        do {
            val rem = idx % 26
            sb.insert(0, ('A'.code + rem).toChar())
            idx = (idx / 26) - 1
        } while (idx >= 0)
        return sb.toString()
    }

    private fun escapeXmlAttr(value: String): String =
        sanitizeXmlText(value).replace("\"", "&quot;").replace("'", "&apos;")

    private fun sanitizeXmlText(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            val ok = ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20
            if (!ok) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
