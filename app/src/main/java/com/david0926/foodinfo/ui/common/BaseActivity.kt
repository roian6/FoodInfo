package com.david0926.foodinfo.ui.common

import android.os.Bundle
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.databinding.DataBindingUtil
import androidx.databinding.ViewDataBinding

abstract class BaseActivity<D : ViewDataBinding>(@LayoutRes private val layoutResId: Int) :
    AppCompatActivity() {
    protected lateinit var binding: D

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = DataBindingUtil.setContentView(this, layoutResId)
        binding.lifecycleOwner = this@BaseActivity
        applySystemBarInsets()
    }

    private fun applySystemBarInsets() {
        val root = binding.root
        val padding = SystemBarPadding(
            ViewPadding(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
        )

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val adjusted = padding.apply(
                ViewPadding(insets.left, insets.top, insets.right, insets.bottom)
            )
            view.setPadding(adjusted.left, adjusted.top, adjusted.right, adjusted.bottom)
            windowInsets
        }
        ViewCompat.requestApplyInsets(root)
    }
}
