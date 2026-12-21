package com.huangder.lumibooks.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Shared 24-unit symbols. Each path has its final optical weight and bypasses Fluent thickening. */
internal object LumiSymbols {
    private val ink = SolidColor(Color.Black)

    private fun ImageVector.Builder.layer(data: String, weight: Float) {
        addPath(
            pathData = PathParser().parsePathString(data).toNodes(),
            pathFillType = PathFillType.EvenOdd,
            fill = ink.takeIf { weight == 0f },
            stroke = ink.takeIf { weight > 0f },
            strokeLineWidth = weight,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }

    // A second path keeps small details independent of the main outline's stroke.
    internal fun glyph(
        name: String,
        data: String,
        weight: Float = 0f,
        detail: String? = null,
        detailWeight: Float = 0f
    ): ImageVector = ImageVector.Builder("Lumi.$name", 24.dp, 24.dp, 24f, 24f).apply {
        layer(data, weight)
        if (detail != null) layer(detail, detailWeight)
    }.build()

    val edit = glyph("Edit",
        "M12 4.25H7.8C4.5 4.25 3.25 5.5 3.25 8.8V16.25C3.25 19.55 4.5 20.8 7.8 20.8H15.25C18.55 20.8 19.8 19.55 19.8 16.25V12.1", 2.65f,
        detail = "M8.5 15.1L9.25 12.5Q9.35 12.15 9.65 11.85L17.15 4.35L19.7 6.9L12.2 14.4Q11.9 14.7 11.55 14.8L8.95 15.55" +
            "Q8.3 15.75 8.5 15.1Z M18.05 3.45L19.25 2.25Q20.2 1.3 21.15 2.25L21.8 2.9Q22.75 3.85 21.8 4.8L20.6 6Z")
    val more = glyph("More", "M4.2 11.9v.2 M12 11.9v.2 M19.8 11.9v.2", 4.5f)
    val search = glyph("Search",
        "M17.3 10.2a7.1 7.1 0 1 1 -14.2 0a7.1 7.1 0 1 1 14.2 0", 2.55f,
        detail = "M15.65 15.65L20.8 20.8", detailWeight = 3.35f)
    val down = glyph("Down", "M5 9L12 15.8L19 9", 2.65f)
    val list = glyph("List",
        "M8.25 5.5H21 M8.25 12H21 M8.25 18.5H18.5", 2.35f,
        detail = "M3.15 5.45v.1 M3.15 11.95v.1 M3.15 18.45v.1", detailWeight = 3.25f)
    val add = glyph("Add", "M3.8 12H20.2 M12 3.8V20.2", 2.35f)

    val home = glyph("Home",
        "M2 10.9Q2 9.35 3.2 8.35L10.35 2.35Q12 .95 13.65 2.35L20.8 8.35Q22 9.35 22 10.9V19.6Q22 22 19.6 22H15.4" +
            "Q14.8 22 14.8 21.4V15.65Q14.8 14.45 13.6 14.45H10.4Q9.2 14.45 9.2 15.65V21.4Q9.2 22 8.6 22H4.4Q2 22 2 19.6Z", 0f)
    // Keep the spine cutouts with the moving book and the leaning book on its own layer.
    val libraryBooks = listOf(
        "M0.9 5.5Q0.9 3.8 2.6 3.8H3.95Q5.65 3.8 5.65 5.5V20Q5.65 21.7 3.95 21.7H2.6Q0.9 21.7 0.9 20Z",
        "M6.55 8.7Q6.55 7.1 8.15 7.1H11.05Q12.65 7.1 12.65 8.7V20.1Q12.65 21.7 11.05 21.7H8.15Q6.55 21.7 6.55 20.1Z M8.75 9.35" +
            "H10.45a.7 .7 0 0 1 0 1.4H8.75a.7 .7 0 0 1 0 -1.4Z M8.75 18.1H10.45a.7 .7 0 0 1 0 1.4H8.75a.7 .7 0 0 1 0 -1.4Z",
        "M13.55 3.4Q13.55 1.8 15.15 1.8H16.7Q18.15 1.8 18.15 3.4V20.1Q18.15 21.7 16.55 21.7H15.15Q13.55 21.7 13.55 20.1Z",
        "M17.9 6.35Q17.7 4.8 19.25 4.6L20.25 4.48Q21.8 4.3 22 5.85L23.7 19.8Q23.9 21.35 22.35 21.55L21.35 21.67" +
            "Q19.8 21.85 19.6 20.3Z"
    )
    val library = glyph("Library", libraryBooks.dropLast(1).joinToString(" "), detail = libraryBooks.last())
    val stats = glyph("Stats",
        "M2 13Q2 11.5 3.5 11.5H6Q7.5 11.5 7.5 13V20Q7.5 21.5 6 21.5H3.5Q2 21.5 2 20Z " +
            "M9.25 4Q9.25 2.5 10.75 2.5H13.25Q14.75 2.5 14.75 4V20Q14.75 21.5 13.25 21.5H10.75Q9.25 21.5 9.25 20Z " +
            "M16.5 9Q16.5 7.5 18 7.5H20.5Q22 7.5 22 9V20Q22 21.5 20.5 21.5H18Q16.5 21.5 16.5 20Z")

    val back = glyph("Back",
        "M21 12H3 M10.8 4.2L3 12L10.8 19.8", 2.3f)
    val forward = glyph("Forward",
        "M3 12H21 M13.2 4.2L21 12L13.2 19.8", 2.3f)
    val left = glyph("Left",
        "M15.5 4L7.5 12L15.5 20", 2.75f)
    val right = glyph("Right",
        "M8.5 4L16.5 12L8.5 20", 2.75f)
    val up = glyph("Up",
        "M5 15L12 8.2L19 15", 2.65f)
    val check = glyph("Check",
        "M3.8 12.5L9.3 18L20.4 5.8", 2.65f)
    val close = glyph("Close",
        "M5 5L19 19 M19 5L5 19", 2.55f)
    val folder = glyph("Folder",
        "M2 7Q2 4 5 4H8.3Q9.4 4 10.2 5L11.5 6.5H19Q22 6.5 22 9.5V17Q22 20 19 20H5Q2 20 2 17Z M2 9.6H22", 2f)
    val book = glyph("Book",
        "M4.6 18.65V6.4Q4.6 2.65 8.35 2.65H17.95Q19.4 2.65 19.4 4.1V15.9H7.65C3.6 15.9 3.6 21.3 7.65 21.3H19.4 M18.15 16.25" +
            "V20.95 M8.6 7.2H15.4", 2.15f)
    val open = glyph("Open",
        "M12 6.1Q8.55 3.45 3.35 4.15Q2.1 4.3 2.1 5.6V17.25Q2.1 18.6 3.45 18.35Q8.7 17.6 12 20Q15.3 17.6 20.55 18.35" +
            "Q21.9 18.6 21.9 17.25V5.6Q21.9 4.3 20.65 4.15Q15.45 3.45 12 6.1V20", 2.1f)
    val bookmark = glyph("Bookmark",
        "M5.2 6Q5.2 3 8.2 3H15.8Q18.8 3 18.8 6V20.2Q18.8 21.5 17.7 20.8L12 16.9L6.3 20.8Q5.2 21.5 5.2 20.2Z", 2.15f)
    val heart = glyph("Heart",
        "M12 20.7C10.6 20 2.2 14.6 2.2 8.9C2.2 3 8.8 1.4 12 6.4C15.2 1.4 21.8 3 21.8 8.9C21.8 14.6 13.4 20 12 20.7Z", 2.1f)
    val note = glyph("Note",
        "M4 6Q4 2.5 7.5 2.5H16.5Q20 2.5 20 6V15L13.5 21.5H7.5Q4 21.5 4 18Z M13.5 21V17.5Q13.5 15 16 15H19.5 M8 7.5H16 M8 11.3H13", 2f)
    val marker = glyph("Marker",
        "M6.3 13L16 3.3Q17.25 2.05 18.5 3.3L20.7 5.5Q21.95 6.75 20.7 8L11 17.7Z", 2.1f,
        detail = "M6.75 13.45L3.05 17.15L6.1 18.95L9.2 15.85Z M3 20H21a1.1 1.1 0 0 1 0 2.2H3a1.1 1.1 0 0 1 0 -2.2Z")
    private fun translation(name: String, weight: Float) = glyph(name,
        "M2.1 5.5H13.25 M7.65 2.7V5.5 M11.15 5.8C10.65 10.1 7.65 13.7 2.45 15.9 M4.35 8.55Q5.8 11.9 9.55 13.95", weight,
        detail = "M11.75 20.8L16.25 9.65Q16.8 8.3 17.35 9.65L21.85 20.8 M13.4 17.35H20.2", detailWeight = weight + .15f)
    val translate = translation("Translate", 2.1f)
    val translateBold = translation("TranslateBold", 2.8f)
    val share = glyph("Share",
        "M7.7 9.1H7.35Q4.6 9.1 4.6 11.85V18.35Q4.6 21.1 7.35 21.1H16.65Q19.4 21.1 19.4 18.35V11.85Q19.4 9.1 16.65 9.1H16.3", 2.55f,
        detail = "M12 14.1V2.3 M8.55 5.75L12 2.3L15.45 5.75", detailWeight = 2.2f)
    val trash = glyph("Trash",
        "M3.5 6H20.5 M9 5.8V4Q9 2.5 10.5 2.5H13.5Q15 2.5 15 4V5.8 M5.5 6L6.4 18.5Q6.6 21.5 9.6 21.5H14.4Q17.4 21.5 17.6 18.5L18.5 6 M10 10L10.3 17.4 M14 10L13.7 17.4", 2f)
    val download = glyph("Download",
        "M12 3V15 M7.2 10.2L12 15L16.8 10.2 M3 15.5V17.8Q3 20.5 5.7 20.5H18.3Q21 20.5 21 17.8V15.5", 2.2f)
    val upload = glyph("Upload",
        "M12 15V3 M7.2 7.8L12 3L16.8 7.8 M3 15.5V17.8Q3 20.5 5.7 20.5H18.3Q21 20.5 21 17.8V15.5", 2.2f)
    val sync = glyph("Sync",
        "M3.2 10C5 2 15.5 1 20.2 8.5 M20.2 3.5V8.5H15.2 M20.8 14C19 22 8.5 23 3.8 15.5 M3.8 20.5V15.5H8.8", 2.15f)
    val cloud = glyph("Cloud",
        "M7.4 19C.4 19 .2 10.5 5.6 9.4C7.5 1.9 17.9 3.5 18.2 10.4C23.8 11.3 23 19 17.4 19Z", 2.05f)
    val refresh = glyph("Refresh",
        "M20.8 9A9 9 0 1 0 20.5 16 M20.8 3.6V9H15.4", 2.25f)
    val grid = glyph("Grid",
        "M3 5Q3 3 5 3H8Q10 3 10 5V8Q10 10 8 10H5Q3 10 3 8Z M14 5Q14 3 16 3H19Q21 3 21 5V8Q21 10 19 10H16Q14 10 14 8Z M3 16Q3 14 5 14H8Q10 14 10 16V19Q10 21 8 21H5Q3 21 3 19Z M14 16Q14 14 16 14H19Q21 14 21 16V19Q21 21 19 21H16Q14 21 14 19Z", 2f)
    val settings = glyph("Settings",
        "M10 2.4Q12 2 14 2.4L14.7 4.8L17 6.1L19.4 5.5Q20.8 7 21.5 9L19.7 10.7V13.3L21.5 15Q20.8 17 19.4 18.5L17 17.9L14.7 19.2L14 21.6Q12 22 10 21.6L9.3 19.2L7 17.9L4.6 18.5Q3.2 17 2.5 15L4.3 13.3V10.7L2.5 9Q3.2 7 4.6 5.5L7 6.1L9.3 4.8Z M15.4 12a3.4 3.4 0 1 1 -6.8 0a3.4 3.4 0 1 1 6.8 0", 1.95f)
    val font = glyph("Font",
        "M1.15 18.1L5.95 5.05Q6.3 4 7.45 4Q8.6 4 8.95 5.05L13.75 18.1C14.3 19.75 12.05 20.35 11.55 18.9L10.35 15.45H4.55" +
            "L3.35 18.9C2.85 20.35 .6 19.75 1.15 18.1Z M5.25 13.4H9.65L7.45 6.9Z", 0f,
        detail = "M14.85 11.1C15.45 8 22.55 7.35 22.55 12.25V18.5Q22.55 19.55 21.5 19.55Q20.45 19.55 20.45 18.45V18.1" +
            "C18.85 20.65 14.1 20.05 14.1 16.65C14.1 14.55 15.7 13.6 18.3 13.45L20.35 13.3V12.5C20.35 10.4 17.6 10.3 16.75 11.85" +
            "C16.1 12.9 14.55 12.45 14.85 11.1Z M20.35 14.95L18.5 15.1C17.05 15.2 16.35 15.65 16.35 16.55" +
            "C16.35 18.7 20.35 18.1 20.35 15.45Z")
    val sun = glyph("Sun",
        "M16.8 12a4.8 4.8 0 1 1 -9.6 0a4.8 4.8 0 1 1 9.6 0 M12 2V4 M12 20V22 M2 12H4 M20 12H22 M5 5L6.4 6.4 M17.6 17.6L19 19 M19 5L17.6 6.4 M6.4 17.6L5 19", 2.05f)
    val moon = glyph("Moon",
        "M10 2.8C.4 4.6 .5 19.3 10.6 21C15.5 21.9 20.3 18.8 21.3 14C14.1 16.7 7.3 10.2 10 2.8Z", 2.1f)
    val palette = glyph("Palette",
        "M12.25 2.75C6.35 2.75 2.15 6.9 2.15 12.35C2.15 17.35 6.15 21.25 10.45 21.25C12.25 21.25 13.25 20.05 12.55 18.45" +
            "C11.55 16.15 13.15 14.65 15.4 15.05C19.3 15.8 21.85 14.15 21.85 10.95C21.85 6.55 17.7 2.75 12.25 2.75Z", 2.2f,
        detail = "M6.25 12.45v.08 M8.35 8.25v.08 M12.8 6.9v.08 M17.1 9.15v.08", detailWeight = 2.95f)
    val lock = glyph("Lock",
        "M4.7 12.5Q4.7 10 7.2 10H16.8Q19.3 10 19.3 12.5V18.5Q19.3 21 16.8 21H7.2Q4.7 21 4.7 18.5Z M7.5 10V7.2C7.5 1 16.5 1 16.5 7.2V10 M12 14.4V16.7", 2.2f)
    val eye = glyph("Eye",
        "M2.25 11.1C7.25 3.25 16.75 3.25 21.75 11.1Q22.3 12 21.75 12.9C16.75 20.75 7.25 20.75 2.25 12.9Q1.7 12 2.25 11.1Z", 2.15f,
        detail = "M15.55 12a3.55 3.55 0 1 1 -7.1 0a3.55 3.55 0 1 1 7.1 0")
    val hide = glyph("Hide",
        "M3.4 3.4L20.6 20.6 M9.1 6Q16.65 3.85 21.75 11.1Q22.3 12 21.75 12.9Q20.8 14.45 19.45 15.55 M6.15 7.55Q3.8 9 2.25 11.1" +
            "Q1.7 12 2.25 12.9Q7.25 20.15 14.9 18", 2.15f,
        detail = "M9.5 9.5A3.55 3.55 0 0 0 14.5 14.5Z")
    val previous = glyph("Previous",
        "M3 5Q3 3.5 4.5 3.5Q6 3.5 6 5V19Q6 20.5 4.5 20.5Q3 20.5 3 19Z M7.3 10.9L18.8 3.9Q21 2.6 21 5.2V18.8Q21 21.4 18.8 20.1L7.3 13.1Q5.6 12 7.3 10.9Z")
    val play = glyph("Play",
        "M5 5.1Q5 2 7.8 3.6L20.1 10.6Q22.5 12 20.1 13.4L7.8 20.4Q5 22 5 18.9Z")
    val pause = glyph("Pause",
        "M4.5 5Q4.5 3 6.5 3H8Q10 3 10 5V19Q10 21 8 21H6.5Q4.5 21 4.5 19Z M14 5Q14 3 16 3H17.5Q19.5 3 19.5 5V19Q19.5 21 17.5 21H16Q14 21 14 19Z")
    val next = glyph("Next",
        "M21 5Q21 3.5 19.5 3.5Q18 3.5 18 5V19Q18 20.5 19.5 20.5Q21 20.5 21 19Z M16.7 10.9L5.2 3.9Q3 2.6 3 5.2V18.8Q3 21.4 5.2 20.1L16.7 13.1Q18.4 12 16.7 10.9Z")
    val headphones = glyph("Headphones",
        "M3 15V11.8C3 -.2 21 -.2 21 11.8V15 M3 15Q3 13 5 13H6Q8 13 8 15V19Q8 21 6 21Q3 21 3 18Z M21 15Q21 13 19 13H18Q16 13 16 15V19Q16 21 18 21Q21 21 21 18Z", 2.2f)
    val stop = glyph("Stop",
        "M4 7Q4 4 7 4H17Q20 4 20 7V17Q20 20 17 20H7Q4 20 4 17Z")
    val confirmed = glyph("Confirmed",
        "M22 12a10 10 0 1 1 -20 0a10 10 0 1 1 20 0 M6.9 12.6Q6.1 11.8 6.9 11Q7.7 10.2 8.5 11L10.7 13.3L15.7 7.8Q16.5 7 17.3 7.8Q18.1 8.6 17.3 9.4L11.5 15.9Q10.7 16.7 9.9 15.9Z")
    val tag = glyph("Tag",
        "M3 5Q3 3 5 3H11.5Q12.8 3 13.7 3.9L21 11.2Q22.3 12.5 21 13.8L13.8 21Q12.5 22.3 11.2 21L3.9 13.7Q3 12.8 3 11.5Z M9.5 8a1.5 1.5 0 1 1 -3 0a1.5 1.5 0 1 1 3 0", 2f)
    val outlinedCheck = glyph("OutlinedCheck",
        "M21.5 12a9.5 9.5 0 1 1 -19 0a9.5 9.5 0 1 1 19 0 M7.5 12L10.7 15.2L16.7 8.7", 2f)
    val solidBookmark = glyph("SolidBookmark",
        "M4.3 5.5Q4.3 2 8 2H16Q19.7 2 19.7 5.5V20.8Q19.7 22.8 18 21.6L12 17.6L6 21.6Q4.3 22.8 4.3 20.8Z")
    val solidHeart = glyph("SolidHeart",
        "M12 21.6C10.2 20.9 1.4 15.3 1.4 8.9C1.4 2.3 8.6 .5 12 5.3C15.4 .5 22.6 2.3 22.6 8.9C22.6 15.3 13.8 20.9 12 21.6Z")
}
