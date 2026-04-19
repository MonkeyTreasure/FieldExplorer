package com.fieldexplorer.storage

import com.fieldexplorer.domain.model.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoPathBuilderTest {
    @Test
    fun `build creates report scoped path`() {
        val path = PhotoPathBuilder.build("R-2041", PhotoKind.AFTER_DETAIL)

        assertEquals("reports/R-2041/photos/after_detail.jpg", path)
    }
}
