package com.mobileshop.invoice.pdf

import android.content.Context
import android.graphics.Typeface

/**
 * Static (non-variable) fonts bundled in assets/fonts. Using bundled fonts
 * keeps word spacing, glyph coverage (₹) and measurement stable across
 * devices and avoids the broken spacing seen with variable/system fonts.
 */
internal class PdfTypefaces(
    val regular: Typeface,
    val bold: Typeface,
    val serifBold: Typeface
) {
    companion object {
        fun from(context: Context): PdfTypefaces {
            val am = context.assets
            val regular = Typeface.createFromAsset(am, "fonts/NotoSans-Regular.ttf")
            val bold = Typeface.createFromAsset(am, "fonts/NotoSans-Bold.ttf")
            val serifBold = Typeface.createFromAsset(am, "fonts/NotoSerif-Bold.ttf")
            return PdfTypefaces(regular = regular, bold = bold, serifBold = serifBold)
        }
    }
}
