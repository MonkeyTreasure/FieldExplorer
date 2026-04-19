package com.fieldexplorer.importexport

import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.Report
import com.fieldexplorer.domain.model.ReportPhotoDraft
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.util.toInstant
import com.fieldexplorer.util.toLocalDate
import com.fieldexplorer.util.toStorageString
import java.time.Instant

data class ManifestEntry(
    val reportId: String,
    val markdownPath: String,
    val mediaPaths: List<String>,
)

class ReportMarkdownCodec {

    fun encode(bundle: ImportBundle): String {
        val report = bundle.report
        val frontMatter = buildString {
            appendLine("---")
            appendLine("id: ${report.id}")
            appendLine("blockCode: ${report.blockCode}")
            appendLine("criteria: ${report.criteria}")
            appendLine("findingTitle: ${report.findingTitle}")
            appendLine("status: ${report.status.name}")
            appendLine("latitude: ${report.latitude}")
            appendLine("longitude: ${report.longitude}")
            appendLine("reportDate: ${report.reportDate}")
            appendLine("createdAt: ${report.createdAt}")
            appendLine("updatedAt: ${report.updatedAt}")
            appendLine("inspectorName: ${report.inspectorName}")
            appendLine("photos:")
            bundle.photos.sortedBy { it.kind.name }.forEach { photo ->
                appendLine("  - kind: ${photo.kind.name}")
                appendLine("    relativePath: ${photo.relativePath}")
                appendLine("    source: ${photo.source.name}")
                appendLine("    capturedAt: ${photo.capturedAt}")
            }
            appendLine("---")
        }
        val body = buildString {
            appendLine("# ${report.blockCode}")
            appendLine()
            appendLine("## Kriteria")
            appendLine(report.criteria)
            appendLine()
            appendLine("## Temuan")
            appendLine(report.findingTitle)
            appendLine()
            appendLine("## Action Plan")
            appendLine(report.actionPlan)
        }
        return frontMatter + body
    }

    fun decode(markdown: String): ImportBundle {
        val parts = markdown.split("---")
        require(parts.size >= 3) { "Invalid markdown front matter." }
        val metadataLines = parts[1].trim().lines()
        val map = linkedMapOf<String, String>()
        val photos = mutableListOf<ReportPhotoDraft>()
        var index = 0
        while (index < metadataLines.size) {
            val line = metadataLines[index]
            when {
                line.startsWith("photos:") -> {
                    index++
                    while (index < metadataLines.size && metadataLines[index].trimStart().startsWith("- kind:")) {
                        val kind = metadataLines[index].substringAfter(": ").trim()
                        val relativePath = metadataLines.getOrNull(index + 1)?.substringAfter(": ")?.trim().orEmpty()
                        val source = metadataLines.getOrNull(index + 2)?.substringAfter(": ")?.trim().orEmpty()
                        val capturedAt = metadataLines.getOrNull(index + 3)?.substringAfter(": ")?.trim().orEmpty()
                        photos += ReportPhotoDraft(
                            kind = PhotoKind.valueOf(kind),
                            relativePath = relativePath,
                            source = PhotoSource.valueOf(source),
                            capturedAt = capturedAt.toInstant(),
                        )
                        index += 4
                    }
                    continue
                }

                line.contains(":") -> {
                    val key = line.substringBefore(":").trim()
                    val value = line.substringAfter(":").trim()
                    map[key] = value
                }
            }
            index++
        }
        return ImportBundle(
            report = Report(
                id = map.getValue("id"),
                blockCode = map.getValue("blockCode"),
                criteria = map["criteria"] ?: extractBodySection(markdown, "Kriteria"),
                findingTitle = map.getValue("findingTitle"),
                actionPlan = extractBodySection(markdown, "Action Plan"),
                status = ReportStatus.valueOf(map.getValue("status")),
                latitude = map.getValue("latitude").toDouble(),
                longitude = map.getValue("longitude").toDouble(),
                reportDate = map.getValue("reportDate").toLocalDate(),
                createdAt = map.getValue("createdAt").toInstant(),
                updatedAt = map.getValue("updatedAt").toInstant(),
                inspectorName = map.getValue("inspectorName"),
            ),
            photos = photos,
        )
    }

    private fun extractBodySection(markdown: String, header: String): String {
        val marker = "## $header"
        val after = markdown.substringAfter(marker, "")
        if (after.isBlank()) return ""
        val normalized = after.trimStart()
        val nextHeaderIndex = normalized.indexOf("\n## ")
        val section = if (nextHeaderIndex >= 0) {
            normalized.substring(0, nextHeaderIndex)
        } else {
            normalized
        }
        return section.lineSequence().dropWhile { it.isBlank() }.joinToString("\n").trim()
    }
}
