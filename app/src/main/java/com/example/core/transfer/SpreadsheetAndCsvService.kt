package com.example.core.transfer

import android.util.Xml
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.xmlpull.v1.XmlPullParser

/**
 * Pure-Kotlin RFC-4180 CSV and OOXML (.xlsx) reader & writer.
 * Requires zero heavy external Apache POI dependencies and works 100% offline.
 */
object SpreadsheetAndCsvService {

  fun exportCsv(file: File, headers: List<String>, rows: List<List<String>>): File {
    file.parentFile?.mkdirs()
    file.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
      writer.appendLine(headers.joinToString(",") { escapeCsv(it) })
      rows.forEach { row ->
        writer.appendLine(row.joinToString(",") { escapeCsv(it) })
      }
    }
    return file
  }

  fun parseCsv(inputStream: InputStream): List<List<String>> {
    val text = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).readText()
    val result = mutableListOf<List<String>>()
    val currentRow = mutableListOf<String>()
    val currentField = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < text.length) {
      val ch = text[i]
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < text.length && text[i + 1] == '"') {
            currentField.append('"')
            i++
          } else {
            inQuotes = false
          }
        } else {
          currentField.append(ch)
        }
      } else {
        when (ch) {
          '"' -> inQuotes = true
          ',' -> {
            currentRow += currentField.toString()
            currentField.clear()
          }
          '\r' -> {
            if (i + 1 < text.length && text[i + 1] == '\n') i++
            currentRow += currentField.toString()
            currentField.clear()
            if (currentRow.any { it.isNotEmpty() }) {
              result += currentRow.toList()
            }
            currentRow.clear()
          }
          '\n' -> {
            currentRow += currentField.toString()
            currentField.clear()
            if (currentRow.any { it.isNotEmpty() }) {
              result += currentRow.toList()
            }
            currentRow.clear()
          }
          else -> currentField.append(ch)
        }
      }
      i++
    }
    if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
      currentRow += currentField.toString()
      if (currentRow.any { it.isNotEmpty() }) {
        result += currentRow.toList()
      }
    }
    return result
  }

  fun exportXlsx(
    file: File,
    sheetName: String,
    headers: List<String>,
    rows: List<List<String>>,
  ): File {
    file.parentFile?.mkdirs()
    val cleanSheetName =
      sheetName.replace(Regex("[\\\\/*?:\\[\\]]"), " ").trim().take(31).ifEmpty { "Sheet1" }
    val allRows = listOf(headers) + rows

    val sheetXml = buildString {
      append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
      append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
      allRows.forEachIndexed { rowIdx, row ->
        val rNum = rowIdx + 1
        append("""<row r="$rNum">""")
        row.forEachIndexed { colIdx, cellValue ->
          val colRef = "${columnLetters(colIdx)}$rNum"
          val escaped = escapeXml(cellValue)
          val styleAttr = if (rowIdx == 0) """ s="1"""" else ""
          append("""<c r="$colRef" t="inlineStr"$styleAttr><is><t xml:space="preserve">$escaped</t></is></c>""")
        }
        append("""</row>""")
      }
      append("""</sheetData></worksheet>""")
    }

    ZipOutputStream(file.outputStream()).use { zip ->
      writeZipEntry(
        zip,
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""",
      )
      writeZipEntry(
        zip,
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""",
      )
      writeZipEntry(
        zip,
        "xl/workbook.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="${escapeXml(cleanSheetName)}" sheetId="1" r:id="rId1"/></sheets>
</workbook>""",
      )
      writeZipEntry(
        zip,
        "xl/_rels/workbook.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""",
      )
      writeZipEntry(
        zip,
        "xl/styles.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
  <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0"/></cellXfs>
</styleSheet>""",
      )
      writeZipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml)
    }
    return file
  }

  fun parseXlsx(inputStream: InputStream): List<List<String>> {
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(inputStream).use { zip ->
      var entry: ZipEntry? = zip.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          entries[entry.name] = zip.readBytes()
        }
        entry = zip.nextEntry
      }
    }
    val sharedStrings =
      entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
    val sheetBytes =
      entries["xl/worksheets/sheet1.xml"]
        ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }?.value
        ?: return emptyList()
    return parseWorksheetXml(sheetBytes, sharedStrings)
  }

  private fun parseSharedStrings(bytes: ByteArray): List<String> {
    val strings = mutableListOf<String>()
    val parser = Xml.newPullParser()
    parser.setInput(bytes.inputStream(), "UTF-8")
    var inSi = false
    val sb = StringBuilder()
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          if (parser.name == "si") {
            inSi = true
            sb.clear()
          } else if (inSi && parser.name == "t") {
            sb.append(parser.nextText())
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.name == "si") {
            strings += sb.toString()
            inSi = false
          }
        }
      }
      event = parser.next()
    }
    return strings
  }

  private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val parser = Xml.newPullParser()
    parser.setInput(bytes.inputStream(), "UTF-8")
    var currentRow = mutableMapOf<Int, String>()
    var currentColIdx = -1
    var currentCellType = ""
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (parser.name) {
            "row" -> currentRow = mutableMapOf()
            "c" -> {
              val ref = parser.getAttributeValue(null, "r").orEmpty()
              currentColIdx = columnIndexFromRef(ref)
              currentCellType = parser.getAttributeValue(null, "t").orEmpty()
            }
            "v" -> {
              val raw = parser.nextText()
              if (currentColIdx >= 0) {
                val resolved =
                  if (currentCellType == "s") {
                    sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                  } else {
                    raw
                  }
                currentRow[currentColIdx] = resolved
              }
            }
            "t" -> {
              if (currentCellType == "inlineStr" && currentColIdx >= 0) {
                currentRow[currentColIdx] = parser.nextText()
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.name == "row" && currentRow.isNotEmpty()) {
            val maxCol = currentRow.keys.maxOrNull() ?: 0
            val list = (0..maxCol).map { currentRow[it].orEmpty() }
            if (list.any { it.isNotEmpty() }) {
              rows += list
            }
          }
        }
      }
      event = parser.next()
    }
    return rows
  }

  private fun columnIndexFromRef(ref: String): Int {
    val letters = ref.takeWhile { it.isLetter() }.uppercase()
    if (letters.isEmpty()) return 0
    var idx = 0
    for (ch in letters) {
      idx = idx * 26 + (ch - 'A' + 1)
    }
    return idx - 1
  }

  private fun columnLetters(index: Int): String {
    var i = index
    val sb = StringBuilder()
    while (i >= 0) {
      sb.append(('A' + (i % 26)))
      i = (i / 26) - 1
    }
    return sb.reverse().toString()
  }

  private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
    zip.putNextEntry(ZipEntry(name))
    zip.write(content.toByteArray(StandardCharsets.UTF_8))
    zip.closeEntry()
  }

  private fun escapeCsv(value: String): String {
    val clean = value.replace("\u0000", "")
    return if (clean.contains(',') || clean.contains('"') || clean.contains('\n') || clean.contains('\r')) {
      "\"${clean.replace("\"", "\"\"")}\""
    } else {
      clean
    }
  }

  private fun escapeXml(value: String): String {
    return value
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
  }
}
