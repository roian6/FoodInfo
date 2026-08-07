package com.david0926.foodinfo.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemBarPaddingTest {
    private val initialPadding = ViewPadding(left = 3, top = 5, right = 7, bottom = 11)
    private val systemBars = ViewPadding(left = 13, top = 17, right = 19, bottom = 23)

    @Test
    fun apply_addsSystemBarsToInitialPadding() {
        // Given initial content padding and system-bar insets
        val padding = SystemBarPadding(initialPadding)

        // When the insets are applied
        val result = padding.apply(systemBars)

        // Then every edge retains its initial padding and avoids the system bar
        assertEquals(ViewPadding(left = 16, top = 22, right = 26, bottom = 34), result)
    }
}
