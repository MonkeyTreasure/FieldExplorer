package com.fieldexplorer.importexport

import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.Report
import java.time.Instant

object ImportMergePolicy {
    fun merge(existing: Report?, incoming: ImportBundle): ImportBundle {
        val mergedReport = incoming.report.copy(
            createdAt = existing?.createdAt ?: incoming.report.createdAt,
            updatedAt = Instant.now(),
        )
        return incoming.copy(report = mergedReport)
    }
}
