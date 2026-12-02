package com.huangder.lumibooks.ui.reader.engine

import com.huangder.lumibooks.domain.model.ReaderEdgeTapMode
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderWritingMode

data class ReaderLayoutConfig(
    val fontSizePx: Float,
    val theme: String,
    val chapterCount: Int,
    val startChapter: Int,
    val startPage: Int,
    val lineHeightMult: Float,
    val letterSpacingDp: Float,
    val textAlignment: ReaderTextAlignment,
    val fontType: String,
    val customFontPath: String?,
    val marginLeftDp: Float,
    val marginRightDp: Float,
    val marginTopDp: Float,
    val marginBottomDp: Float,
    val paragraphSpacingDp: Float,
    val firstLineIndent: Float,
    val bodyFontWeight: Float,
    val bionicReadingEnabled: Boolean,
    val useDisplayDensityForSpans: Boolean,
    val writingMode: ReaderWritingMode,
    val twoPageSpread: Boolean,
    /** 整页正文对齐到同一条下边线（会微调行距）；不改变分页。 */
    val pageBottomAligned: Boolean = false,
    val typographyPreviewActive: Boolean = false,
    /** Foreign-language mode: height reserved under every line for glosses; affects pagination. */
    val glossBandPx: Float = 0f
)

data class ReaderBackgroundConfig(
    val color: Int,
    val textColor: Int,
    val imagePath: String?,
    val imageOpacity: Float,
    val imageBlurDp: Float
)

/** Immutable bridge from Compose state to the paged Android renderer. */
data class ReaderRenderConfig(
    val layout: ReaderLayoutConfig,
    val background: ReaderBackgroundConfig,
    val chineseMode: String,
    val pageTransition: String,
    val pageTransitionDurationMs: Int,
    val edgeTapMode: ReaderEdgeTapMode,
    val paginationContentIdentity: String = "",
    /** 笔记高亮/划线几何；只影响绘制，不参与分页。 */
    val annotationStyle: ReaderAnnotationStyle = ReaderAnnotationStyle.DEFAULT,
    /** Gloss text appearance; display only (the band is [ReaderLayoutConfig.glossBandPx]). */
    val glossStyle: ReaderGlossStyle = ReaderGlossStyle.NONE
)
