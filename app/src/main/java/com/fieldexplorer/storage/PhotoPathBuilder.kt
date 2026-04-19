package com.fieldexplorer.storage

import com.fieldexplorer.domain.model.PhotoKind

object PhotoPathBuilder {
    fun build(reportId: String, kind: PhotoKind): String = "reports/$reportId/photos/${kind.fileName}"
}
