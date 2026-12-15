package com.example.medibill.domain

import com.example.medibill.data.local.ProductEntity

data class SkippedCsvRow(
    val rowNumber: Int,
    val rawLine: String,
    val reason: String
)

data class CsvProductRow(
    val name: String,
    val strength: String,
    val genericName: String,
    val manufacturer: String,
    val defaultUnit: String,
    val defaultPricePaisa: Long?
)

data class CsvImportResult(
    val imported: List<CsvProductRow>,
    val skipped: List<SkippedCsvRow>
)

object CsvProductCodec {
    private const val HEADER = "name,strength,generic,manufacturer,unit,price"

    fun exportProductsToCsv(products: List<ProductEntity>): String {
        val sb = StringBuilder()
        sb.appendLine(HEADER)
        for (product in products) {
            val priceStr = MoneyCalculator.formatPaisaForInput(product.defaultPricePaisa)
            val fields = listOf(
                product.name,
                product.strength,
                product.genericName,
                product.manufacturer,
                product.defaultUnit,
                priceStr
            ).joinToString(",") { escapeCsv(it) }
            sb.appendLine(fields)
        }
        return sb.toString()
    }

    fun parseProductsCsv(csvText: String): CsvImportResult {
        val cleanedText = csvText.removePrefix("\uFEFF")
        val lines = splitCsvLines(cleanedText)
        if (lines.isEmpty()) {
            return CsvImportResult(emptyList(), emptyList())
        }

        val imported = mutableListOf<CsvProductRow>()
        val skipped = mutableListOf<SkippedCsvRow>()

        var startIndex = 0
        val firstCells = parseCsvLine(lines.first())
        if (firstCells.isNotEmpty() && firstCells[0].trim().equals("name", ignoreCase = true)) {
            startIndex = 1
        }

        for (index in startIndex until lines.size) {
            val rowNumber = index + 1
            val rawLine = lines[index]
            if (rawLine.isBlank()) continue

            val cells = parseCsvLine(rawLine)
            val name = cells.getOrNull(0)?.trim().orEmpty()
            if (name.isEmpty()) {
                skipped.add(SkippedCsvRow(rowNumber, rawLine, "Missing product name"))
                continue
            }

            val strength = cells.getOrNull(1)?.trim().orEmpty()
            val generic = cells.getOrNull(2)?.trim().orEmpty()
            val manufacturer = cells.getOrNull(3)?.trim().orEmpty()
            val unit = cells.getOrNull(4)?.trim().orEmpty().ifEmpty { "Strip" }
            val priceRaw = cells.getOrNull(5)?.trim().orEmpty()

            val pricePaisa = if (priceRaw.isEmpty()) {
                null
            } else {
                val parsed = MoneyCalculator.parseTakaToPaisa(priceRaw)
                if (parsed == null) {
                    skipped.add(SkippedCsvRow(rowNumber, rawLine, "Invalid price '$priceRaw'"))
                    continue
                }
                parsed
            }

            imported.add(
                CsvProductRow(
                    name = name,
                    strength = strength,
                    genericName = generic,
                    manufacturer = manufacturer,
                    defaultUnit = unit,
                    defaultPricePaisa = pricePaisa
                )
            )
        }

        return CsvImportResult(imported = imported, skipped = skipped)
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    private fun splitCsvLines(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    current.append(ch)
                }
                !inQuotes && (ch == '\n' || ch == '\r') -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        if (current.isNotEmpty()) {
            result.add(current.toString())
        }
        return result
    }

    private fun parseCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    cells.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        cells.add(current.toString())
        return cells
    }
}
