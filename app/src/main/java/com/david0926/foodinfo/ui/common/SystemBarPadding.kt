package com.david0926.foodinfo.ui.common

internal data class ViewPadding(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

internal class SystemBarPadding(private val initial: ViewPadding) {
    fun apply(systemBars: ViewPadding) = ViewPadding(
        left = initial.left + systemBars.left,
        top = initial.top + systemBars.top,
        right = initial.right + systemBars.right,
        bottom = initial.bottom + systemBars.bottom,
    )
}
