package com.huangder.lumibooks.ui.icons

import com.huangder.lumibooks.ui.icons.LumiSymbols.glyph

/** Matched outline and filled artwork for settings and reading insights. */
internal object LumiPageSymbols {
    val folder = IconPair(LumiSymbols.folder, glyph("FolderFilled",
        "M2 9V7Q2 4 5 4H8Q9 4 10 5L11.3 6.3H19Q22 6.3 22 9ZM2 10.5H22V17Q22 20 19 20H5Q2 20 2 17Z"))
    val tag = IconPair(LumiSymbols.tag, glyph("TagFilled",
        "M2 5Q2 2 5 2H11Q12.7 2 14 3.3L21.3 10.6Q23.2 12.5 21.3 14.4L14.4 21.3Q12.5 23.2 10.6 21.3L3.3 14Q2 12.7 2 11Z M5.5 7.5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"))
    val type = IconPair(glyph("TypeOutline",
        "M1.8 18.8L6.55 5.7Q7.1 4.1 7.7 5.7L12.4 18.8 M3.6 14H10.65 M15.6 11Q21.6 8 21.6 13V18.8 M21.6 14C12.1 13.5 14 19 17.2 19Q20 19 21.6 16.6", 1.8f), LumiSymbols.font)
    val sun = IconPair(LumiSymbols.sun, glyph("SunFilled",
        "M6 12a6 6 0 1 0 12 0a6 6 0 1 0 -12 0",
        detail = "M12 1.9v1.5 M12 20.6v1.5 M1.9 12h1.5 M20.6 12h1.5 M4.85 4.85l1.1 1.1 M18.05 18.05l1.1 1.1 M4.85 19.15l1.1 -1.1 M18.05 5.95l1.1 -1.1", detailWeight = 2.5f))
    val language = IconPair(LumiSymbols.translate, LumiSymbols.translateBold)
    private const val shieldPath = "M12 2Q16 4.5 20 5V10Q20 18 12 22Q4 18 4 10V5Q8 4.5 12 2Z"
    val privacy = IconPair(glyph("Shield", shieldPath, 2f), glyph("ShieldFilled",
        shieldPath + "M10.8 12.5a2.4 2.4 0 1 1 2.4 0V15a1.2 1.2 0 0 1 -2.4 0Z"))
    private const val disk = "M3 6Q3 4 5 4H19Q21 4 21 6V9Q21 11 19 11H5Q3 11 3 9Z M3 15Q3 13 5 13H19Q21 13 21 15V18Q21 20 19 20H5Q3 20 3 18Z"
    val storage = IconPair(glyph("Storage", disk + "M6.5 7.5h.2 M6.5 16.5h.2", 1.9f),
        glyph("StorageFilled", disk + "M5.25 7.5a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0 M5.25 16.5a1.25 1.25 0 1 0 2.5 0a1.25 1.25 0 1 0 -2.5 0"))
    private const val lid = "M2 5.5Q2 3.5 4 3.5H20Q22 3.5 22 5.5V8H2Z"
    val archive = IconPair(glyph("Archive", lid + "M4 8V18Q4 20.5 6.5 20.5H17.5Q20 20.5 20 18V8 M9.5 12H14.5", 2f),
        glyph("ArchiveFilled", lid + "M3.5 9.5H20.5V18Q20.5 21 17.5 21H6.5Q3.5 21 3.5 18Z M9.5 12a1 1 0 0 0 0 2h5a1 1 0 0 0 0 -2Z"))
    val cloud = IconPair(LumiSymbols.cloud, glyph("CloudFilled",
        "M6 19C-.3 19 -.7 10.3 4.9 9.2C6.5 1.8 17.4 2.4 18.6 10C24.7 10.5 24 19 18.4 19Z"))
    private const val circle = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0"
    val info = IconPair(glyph("Info", circle + "M11 11h1v6 M10.6 17h2.8 M12 7v.2", 2.1f),
        glyph("InfoFilled", circle + "M10.5 7.2a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0 M10.5 10Q9 11 10.5 12H11V16H10.5Q9 17 10.5 18H14Q15.5 17 14 16H13.3V11Q13.3 10 12.3 10Z"))
    val heart = IconPair(LumiSymbols.heart, LumiSymbols.solidHeart)
    private const val bugBody = "M6 11a6 6 0 0 1 12 0V15a6 6 0 0 1 -12 0Z"
    private const val legs = "M9 6L7 3 M15 6L17 3 M6 10L3 8 M18 10L21 8 M6 14H2.5 M18 14H21.5 M6.6 18L3.7 20 M17.4 18L20.3 20"
    val bug = IconPair(glyph("Bug", bugBody + legs + "M6 11H18 M12 11V20", 1.9f),
        glyph("BugFilled", bugBody + "M7 10H17V11.8H13V18H11V11.8H7Z", detail = legs, detailWeight = 2.35f))
    private const val clock = "M3.5 13.5a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0"
    private const val crown = "M9.5 2H14.5 M12 2V5 M18.2 7.5L20.3 5.4"
    val timer = IconPair(glyph("Timer", clock + crown + "M12 13.5L15.4 10.1", 2f),
        glyph("TimerFilled", clock + "M11 12.5L15 9.4Q16.8 8.4 16 10.5L13 14.5Q11 16 10.5 14Q10.3 13.2 11 12.5Z", detail = crown, detailWeight = 2.3f))
    val chart = IconPair(glyph("ChartOutline",
        "M3 20V12Q3 11 4 11H5.5Q6.5 11 6.5 12V20Z M10.25 20V4Q10.25 3 11.25 3H12.75Q13.75 3 13.75 4V20Z M17.5 20V9Q17.5 8 18.5 8H20Q21 8 21 9V20Z", 1.8f), LumiSymbols.stats)
    val library = IconPair(glyph("LibraryOutline",
        "M2.5 4H6V20H2.5Z M9 7H13V20H9Z M15.2 4.8L18.6 4L22 19.3L18.6 20Z", 1.8f), LumiSymbols.library)
    private const val bolt = "M14 2L4.8 13.4H11L10 22L19.2 10.6H13Z"
    val flash = IconPair(glyph("Flash", bolt, 2.1f), glyph("FlashFilled", bolt, detail = bolt, detailWeight = 1.5f))
    val check = IconPair(LumiSymbols.outlinedCheck, LumiSymbols.confirmed)
    val audio = IconPair(LumiSymbols.headphones, glyph("HeadphonesFilled",
        "M2 12a10 10 0 1 1 20 0V18Q22 21 19 21H17Q15 21 15 19V13Q15 11 17 11H19.5a7.6 7.6 0 0 0 -15 0H7Q9 11 9 13V19Q9 21 7 21H5Q2 21 2 18Z"))
    val edit = IconPair(LumiSymbols.edit, glyph("EditFilled",
        "M14 3H7Q2 3 2 8V17Q2 22 7 22H16Q21 22 21 17V10L14 17L7 18.5L8.5 11.5Z M9.5 16L10.3 12.5L18 4.8L20.7 7.5L13 15.2Z M19.1 3.7L20.1 2.7Q21.5 1.3 22.8 2.7Q24 4 22.8 5.3L21.8 6.4Z"))
    private const val wave = "M2 12H6L9 4L14 20L17.5 10L19 12H22"
    val pulse = IconPair(glyph("Pulse", wave, 2f), glyph("PulseBold", wave, 3.2f))
    val open = IconPair(LumiSymbols.open, glyph("OpenFilled",
        "M2 5Q6.5 3.5 11 6V20Q6.5 17.5 2 19Z M22 5Q17.5 3.5 13 6V20Q17.5 17.5 22 19Z"))
    val globe = glyph("Globe", circle +
        "M2 12H22 M12 2C6.6 6 6.6 18 12 22C17.4 18 17.4 6 12 2Z", 1.85f)
    val avatar = glyph("Person", circle + "M8.8 9a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0 M5 19Q12 10.5 19 19", 2f)
    val chat = glyph("Chat", "M12 3C-.5 3 -.3 14 5 17L3.8 21L9 19Q22 21 22 11Q22 3 12 3Z", 2f,
        detail = "M7.5 11h.1 M12 11h.1 M16.5 11h.1", detailWeight = 2.6f)
    val photo = glyph("Photo", "M3 8Q3 4 7 4H17Q21 4 21 8V16Q21 20 17 20H7Q3 20 3 16Z M4 18L9 13L12 16L17 11L21 15 M8 9h.2", 2f)
    val photoOff = glyph("PhotoOff", "M3 3L21 21 M3 9V16Q3 20 7 20H15 M9 4H17Q21 4 21 8V15 M4 18L9 13L12 16 M16 12L17 11L21 15", 2f)

    val all = listOf(folder, tag, type, sun, language, privacy, storage, archive, cloud, info,
        heart, bug, timer, chart, library, flash, check, audio, edit, pulse, open)
}
