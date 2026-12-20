package com.huangder.lumibooks.ui.icons

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import com.huangder.lumibooks.domain.model.AppUiIconStyle
import fluent.ui.system.icons.FluentIcons
import fluent.ui.system.icons.filled.*
import fluent.ui.system.icons.regular.*

val LocalAppUiIconStyle = staticCompositionLocalOf { AppUiIconStyle.DEFAULT }

/** A semantic pair used when an icon has a selected and an unselected state. */
data class IconPair(
    val regular: ImageVector,
    val filled: ImageVector
) {
    fun resolve(selected: Boolean): ImageVector = if (selected) filled else regular
}

/** Application-level icon vocabulary. Keep third-party icon names out of screens. */
object AppIcons {
    // Identity registration keeps filled glyphs and unrelated vectors out of control styling.
    private val outlineIcons = java.util.Collections.newSetFromMap(
        java.util.IdentityHashMap<ImageVector, Boolean>()
    )

    private fun outline(icon: ImageVector): ImageVector = icon.also { outlineIcons.add(it) }

    internal fun isOutline(icon: ImageVector): Boolean = outlineIcons.contains(icon)

    private val styleVariantsByIcon: Map<ImageVector, IconPair> = buildMap {
        LumiPageSymbols.all.forEach { pair ->
            put(pair.regular, pair)
            put(pair.filled, pair)
        }
    }

    fun styled(icon: ImageVector, style: AppUiIconStyle): ImageVector {
        return styleVariantsByIcon[icon]?.resolve(style.usesFilledGlyph) ?: icon
    }

    val Plus = LumiSymbols.add
    val PlusFilled = LumiSymbols.add
    val ArrowLeft = LumiSymbols.back
    val ArrowRight = LumiSymbols.forward
    val CaretLeft = LumiSymbols.left
    val CaretRight = LumiSymbols.right
    val CaretUp = LumiSymbols.up
    val CaretDown = LumiSymbols.down
    val AlignTop = outline(FluentIcons.Regular.AlignTop)
    val AlignBottom = outline(FluentIcons.Regular.AlignBottom)

    val House = IconPair(outline(FluentIcons.Regular.Home), FluentIcons.Filled.Home)
    val BooksPair = LumiPageSymbols.library
    val ChartBarPair = LumiPageSymbols.chart
    // Bottom tabs intentionally keep the same filled silhouette across themes in both states.
    val HomeTab = IconPair(LumiSymbols.home, LumiSymbols.home)
    val BookshelfTab = IconPair(LumiSymbols.library, LumiSymbols.library)
    val StatisticsTab = IconPair(LumiSymbols.stats, LumiSymbols.stats)
    val UserCircle = LumiPageSymbols.avatar
    val Book = LumiSymbols.book
    val BookOpen = LumiSymbols.open
    val BookOpenPair = LumiPageSymbols.open
    val BookOpenText = LumiSymbols.open
    val Books = LumiPageSymbols.library.regular
    val File = outline(FluentIcons.Regular.Document)
    val FileText = LumiSymbols.note
    val Folder = LumiSymbols.folder
    val FolderOpen = LumiPageSymbols.folder.regular
    val FolderPlus = outline(FluentIcons.Regular.FolderAdd)
    val FolderSimple = LumiSymbols.folder
    val Image = LumiPageSymbols.photo
    val ImageSquare = LumiPageSymbols.photo
    val ImageBroken = LumiPageSymbols.photoOff
    val Tag = LumiSymbols.tag
    val Link = outline(FluentIcons.Regular.Link)
    val Lock = LumiSymbols.lock
    val LockOpen = outline(FluentIcons.Regular.LockOpen)

    val X = LumiSymbols.close
    val XFilled = LumiSymbols.close
    val Check = LumiSymbols.check
    val CheckFilled = LumiSymbols.check
    val CheckCircle = LumiSymbols.confirmed
    val PencilSimple = LumiSymbols.edit
    val Trash = LumiSymbols.trash
    val TrashSimple = LumiSymbols.trash
    val Heart = LumiPageSymbols.heart
    val Bookmark = IconPair(LumiSymbols.bookmark, LumiSymbols.solidBookmark)
    val PushPin = outline(FluentIcons.Regular.Pin)
    val MagnifyingGlass = LumiSymbols.search
    val Gear = LumiSymbols.settings
    val Info = LumiPageSymbols.info.regular
    val ArrowCounterClockwise = outline(FluentIcons.Regular.ArrowCounterclockwise)
    val ArrowClockwise = LumiSymbols.refresh
    val SortAscending = outline(FluentIcons.Regular.TextSortAscending)
    val DotsThreeVertical = LumiSymbols.more
    val DotsSixVertical = outline(FluentIcons.Regular.ReOrderDotsVertical)
    val ArrowSquareOut = outline(FluentIcons.Regular.Open)
    val ShareNetwork = LumiSymbols.share
    val ArrowsClockwise = LumiSymbols.sync
    val ArrowsLeftRight = outline(FluentIcons.Regular.ArrowBidirectionalLeftRight)
    val ArrowsLeftRightPair = IconPair(
        outline(FluentIcons.Regular.ArrowBidirectionalLeftRight),
        FluentIcons.Filled.ArrowBidirectionalLeftRight
    )
    val ArrowsDownUp = outline(FluentIcons.Regular.ArrowBidirectionalUpDown)
    val ArrowsDownUpPair = IconPair(outline(FluentIcons.Regular.ArrowBidirectionalUpDown), FluentIcons.Filled.ArrowBidirectionalUpDown)

    val DownloadSimple = LumiSymbols.download
    val UploadSimple = LumiSymbols.upload
    val Cloud = LumiSymbols.cloud
    val CloudFilled = LumiPageSymbols.cloud.filled
    val CloudArrowDown = outline(FluentIcons.Regular.CloudArrowDown)
    val CloudArrowUp = outline(FluentIcons.Regular.CloudArrowUp)
    val CloudSlash = outline(FluentIcons.Regular.CloudOff)
    val ArrowCircleDown = outline(FluentIcons.Regular.ArrowCircleDown)

    val List = outline(FluentIcons.Regular.List)
    val ListBullets = LumiSymbols.list
    val SquaresFour = LumiSymbols.grid
    val Rows = outline(FluentIcons.Regular.LayoutRowThree)
    val RowsPair = IconPair(outline(FluentIcons.Regular.LayoutRowThree), FluentIcons.Filled.LayoutRowThree)
    val Cards = outline(FluentIcons.Regular.CardUi)
    val ChartBar = LumiPageSymbols.chart.regular
    val Play = LumiSymbols.play
    val Pause = LumiSymbols.pause
    val Stop = LumiSymbols.stop
    val SkipBack = LumiSymbols.previous
    val SkipForward = LumiSymbols.next
    val PlayFilled = LumiSymbols.play
    val PauseFilled = LumiSymbols.pause
    val SkipBackFilled = LumiSymbols.previous
    val SkipForwardFilled = LumiSymbols.next
    val Headphones = LumiSymbols.headphones
    val PaintBrush = LumiSymbols.marker
    val TextAa = LumiSymbols.font
    val TextB = outline(FluentIcons.Regular.TextBold)
    val TextT = outline(FluentIcons.Regular.TextT)
    val LineSegments = outline(FluentIcons.Regular.TextLineSpacing)
    val FrameCorners = outline(FluentIcons.Regular.BorderOutside)
    val Ruler = outline(FluentIcons.Regular.Ruler)
    val CornersOut = outline(FluentIcons.Regular.ArrowMaximize)
    val Drop = outline(FluentIcons.Regular.Drop)
    val Sun = LumiSymbols.sun
    val SunPair = LumiPageSymbols.sun
    val SunDim = outline(FluentIcons.Regular.WeatherSunnyLow)
    val Moon = LumiSymbols.moon
    val MoonPair = IconPair(LumiSymbols.moon, FluentIcons.Filled.WeatherMoon)
    val MoonStars = LumiSymbols.moon
    val FilmStrip = outline(FluentIcons.Regular.Filmstrip)
    val FilmStripPair = IconPair(outline(FluentIcons.Regular.Filmstrip), FluentIcons.Filled.Filmstrip)
    val Lightning = LumiPageSymbols.flash.regular
    val LightningPair = LumiPageSymbols.flash
    val HandSwipeRight = outline(FluentIcons.Regular.SwipeRight)
    val SpeakerHigh = outline(FluentIcons.Regular.Speaker2)
    val DeviceMobile = outline(FluentIcons.Regular.Phone)

    val Pulse = LumiPageSymbols.pulse.regular
    val Speedometer = outline(FluentIcons.Regular.Gauge)
    val Microphone = outline(FluentIcons.Regular.Mic)
    val MicrophonePair = IconPair(outline(FluentIcons.Regular.Mic), FluentIcons.Filled.Mic)
    val MicrophoneStage = outline(FluentIcons.Regular.MicSparkle)
    val Subtitles = outline(FluentIcons.Regular.Subtitles)
    val Shield = LumiPageSymbols.privacy.regular
    val ShieldCheck = FluentIcons.Filled.ShieldCheckmark
    val Scroll = LumiSymbols.note
    val Globe = LumiPageSymbols.globe
    val Code = outline(FluentIcons.Regular.Code)
    val UsersThree = outline(FluentIcons.Regular.People)
    val ChatCircle = LumiPageSymbols.chat
    val Warning = FluentIcons.Filled.Warning
    val Bug = LumiPageSymbols.bug.regular
    val Archive = LumiPageSymbols.archive.regular
    val Key = outline(FluentIcons.Regular.Key)
    val KeyPair = IconPair(outline(FluentIcons.Regular.Key), FluentIcons.Filled.Key)
    val Palette = LumiSymbols.palette
    val PalettePair = IconPair(LumiSymbols.palette, FluentIcons.Filled.Color)
    val TextAaPair = LumiPageSymbols.type
    val Timer = LumiPageSymbols.timer.regular
    val Translate = LumiSymbols.translate
    val Eye = LumiSymbols.eye
    val EyeSlash = LumiSymbols.hide

    /** Filled glyphs drawn in white on the colored tiles of the settings home page. */
    object Tile {
        val Folders = LumiPageSymbols.folder.filled
        val Tags = LumiPageSymbols.tag.filled
        val Reading = LumiPageSymbols.type.filled
        val Display = LumiPageSymbols.sun.filled
        val Language = LumiPageSymbols.language.filled
        val Privacy = LumiPageSymbols.privacy.filled
        val Storage = LumiPageSymbols.storage.filled
        val Backup = LumiPageSymbols.archive.filled
        val Services = LumiPageSymbols.cloud.filled
        val About = LumiPageSymbols.info.filled
        val Sponsor = LumiSymbols.solidHeart
        val Feedback = LumiPageSymbols.bug.filled
    }
}

/** Resolve a logical start/end icon without relying on Material's auto-mirror metadata. */
@Composable
fun directionalIcon(ltr: ImageVector, rtl: ImageVector): ImageVector =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) rtl else ltr
