package com.copper.core.designsystem

import com.copper.core.model.DefaultCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryMappingTest {
    @Test
    fun `every default category has its own style and every style is used`() {
        val styles = DefaultCategory.entries.map { it.style }
        assertEquals(styles.size, styles.toSet().size)
        assertEquals(CategoryStyle.entries.toSet(), styles.toSet())
    }
}
