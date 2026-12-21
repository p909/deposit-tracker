package ru.nekrasav.deposits.export

import java.time.LocalDate
import ru.nekrasav.deposits.domain.Portfolio

/** Виды выгрузки, доступные пользователю. */
enum class ExportKind(private val filePrefix: String, val extension: String, val mimeType: String) {
    DEPOSITS_CSV("vklady", "csv", "text/csv"),
    ACCRUALS_CSV("nachisleniya", "csv", "text/csv"),
    JSON("vklady", "json", "application/json"),
    ;

    fun fileName(date: LocalDate): String = "${filePrefix}_$date.$extension"

    fun build(portfolio: Portfolio, labels: CsvLabels): String = when (this) {
        DEPOSITS_CSV -> CsvExport.deposits(portfolio, labels)
        ACCRUALS_CSV -> CsvExport.accruals(portfolio)
        JSON -> Json.render(JsonExport.portfolio(portfolio))
    }

    /** BOM нужен только CSV: без него Excel не распознаёт кириллицу; JSON с BOM многие программы не читают. */
    val writesBom: Boolean get() = extension == "csv"
}
