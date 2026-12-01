package com.lumascan.scanner.data

import com.lumascan.scanner.model.MappedItem

/**
 * Offline CSV catalog importer supporting both simple spreadsheets
 * (`barcode,item_name,category_or_sku,unit_or_price,notes`) and LumaScan exported CSVs.
 */
object MappedItemCsvSerializer {
  fun parseCatalog(csvText: String, nowMs: Long = System.currentTimeMillis()): List<MappedItem> {
    if (csvText.isBlank()) return emptyList()

    val rows = parseCsvRows(csvText).filter { row -> row.any { it.isNotBlank() } }
    if (rows.isEmpty()) return emptyList()

    val firstNormalized = rows.first().map(::normalizeHeader)
    val hasHeader = firstNormalized.any {
      it in setOf("barcode", "code", "ean", "upc", "itemname", "name", "product")
    }

    var codeCol = 0
    var nameCol = 1
    var skuCol = 2
    var unitCol = 3
    var notesCol = 4
    var startIndex = 0

    if (hasHeader) {
      startIndex = 1
      codeCol = firstNormalized.indexOfFirst { it in setOf("barcode", "code", "ean", "upc") }.takeIf { it >= 0 } ?: 0
      nameCol = firstNormalized.indexOfFirst { it in setOf("itemname", "name", "product", "title", "item") }
      skuCol = firstNormalized.indexOfFirst { it in setOf("categoryorsku", "categorysku", "sku", "category", "cat") }
      unitCol = firstNormalized.indexOfFirst { it in setOf("unitorprice", "unitprice", "price", "unit", "rate") }
      notesCol = firstNormalized.indexOfFirst { it in setOf("notes", "note", "description", "desc") }
    }

    val byCode = LinkedHashMap<String, MappedItem>()
    for (i in startIndex until rows.size) {
      val row = rows[i]
      val code = row.getOrNull(codeCol)?.trim().orEmpty()
      if (code.isBlank()) continue

      val name = if (nameCol >= 0) row.getOrNull(nameCol)?.trim().orEmpty() else ""
      val sku = if (skuCol >= 0) row.getOrNull(skuCol)?.trim().orEmpty() else ""
      val unit = if (unitCol >= 0) row.getOrNull(unitCol)?.trim().orEmpty() else ""
      val notes = if (notesCol >= 0) row.getOrNull(notesCol)?.trim().orEmpty() else ""

      if (name.isBlank() && sku.isBlank() && unit.isBlank() && notes.isBlank()) {
        continue
      }

      byCode[code] = MappedItem(
        code = code,
        name = name,
        categoryOrSku = sku,
        unitOrPrice = unit,
        notes = notes,
        updatedAtMs = nowMs,
      )
    }
    return byCode.values.toList()
  }

  private fun normalizeHeader(raw: String): String =
    raw.trim()
      .removePrefix("\uFEFF")
      .lowercase()
      .replace("_", "")
      .replace("-", "")
      .replace("/", "")
      .replace(" ", "")

  private fun parseCsvRows(input: String): List<List<String>> {
    val rows = ArrayList<List<String>>()
    var currentRow = ArrayList<String>()
    val cell = StringBuilder()
    var inQuotes = false
    var i = 0
    val len = input.length

    while (i < len) {
      val ch = input[i]
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < len && input[i + 1] == '"') {
            cell.append('"')
            i++
          } else {
            inQuotes = false
          }
        } else {
          cell.append(ch)
        }
      } else {
        when (ch) {
          '"' -> inQuotes = true
          ',' -> {
            currentRow.add(cell.toString())
            cell.setLength(0)
          }
          '\r' -> {
            if (i + 1 < len && input[i + 1] == '\n') i++
            currentRow.add(cell.toString())
            rows.add(currentRow)
            currentRow = ArrayList()
            cell.setLength(0)
          }
          '\n' -> {
            currentRow.add(cell.toString())
            rows.add(currentRow)
            currentRow = ArrayList()
            cell.setLength(0)
          }
          else -> cell.append(ch)
        }
      }
      i++
    }

    if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
      currentRow.add(cell.toString())
      rows.add(currentRow)
    }
    return rows
  }
}
