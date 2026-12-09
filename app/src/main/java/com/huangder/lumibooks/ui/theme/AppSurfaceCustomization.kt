package com.huangder.lumibooks.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp

/** Page groups an edition may style separately. Sub-pages inherit their group. */
enum class AppPageGroup(val key: String) {
    GLOBAL("global"), HOME("home"), LIBRARY("library"), STATISTICS("statistics"), SETTINGS("settings");

    companion object {
        val pages = listOf(HOME, LIBRARY, STATISTICS, SETTINGS)
        fun fromKey(key: String?): AppPageGroup? = entries.firstOrNull { it.key == key }
    }
}

val LocalAppPageGroup = staticCompositionLocalOf { AppPageGroup.GLOBAL }

enum class AppThemeControl(val key: String) {
    RoundButton("roundButton"), Back("back"), Search("search"), Settings("settings"), Import("import"), Save("save"),
    NavigationBar("navigationBar"), NavigationSelection("navigationSelection"),
    TagTrack("tagTrack"), TagSelection("tagSelection")
}

enum class AppNavigationIndicator { Default, Capsule, Dot }

enum class AppFeaturedCard(val key: String) { ContinueReading("continueReading"), ReadingGoal("readingGoal") }

data class AppControlDecoration(
    val surface: Modifier = Modifier,
    val ink: Color = Color.Unspecified,
    val outline: Boolean? = null,
    val fill: Color = Color.Unspecified
)

data class AppNavigationIcon(val vector: ImageVector? = null, val image: ImageBitmap? = null)

/**
 * Optional styling of ordinary app surfaces supplied by the build's edition. The public
 * build never provides one, so every component keeps its own look.
 */
@Stable
interface AppSurfaceCustomization {
    /** Background below the page for [group] and appearance, or null for the app's own. */
    @Composable
    fun background(group: AppPageGroup, dark: Boolean): AppSurfaceBackground?

    /** Replacement for a content card's fill, or null to keep the normal card. */
    @Composable
    fun contentCard(group: AppPageGroup, color: Color, shape: Shape): Modifier?

    @Composable
    fun hasCardPhoto(group: AppPageGroup): Boolean = false

    /** Renderer for standard switches, or null to keep the normal switch. */
    @Composable
    fun switchRenderer(): AppSwitchRenderer?

    @Composable
    fun controlDecoration(control: AppThemeControl, shape: Shape): AppControlDecoration? = null

    @Composable
    fun navigationIcon(index: Int, selected: Boolean): AppNavigationIcon? = null

    fun navigationIndicator(): AppNavigationIndicator = AppNavigationIndicator.Default

    @Composable
    fun cardCorner(group: AppPageGroup): Dp? = null

    @Composable
    fun cardEdge(group: AppPageGroup, shape: Shape): Modifier? = null

    @Composable
    fun featuredCardCorner(card: AppFeaturedCard): Dp? = null

    @Composable
    fun featuredCardEdge(card: AppFeaturedCard, shape: Shape): Modifier? = null
}

@Composable
internal fun themedControls(): AppSurfaceCustomization? =
    LocalAppSurfaceCustomization.current.takeUnless { LocalEInkMode.current }

/** A resolved page background. Instances must be stable for the same inputs. */
@Stable
interface AppSurfaceBackground {
    /** True when a photo is drawn; frosted surfaces may then sample it. */
    val hasPhoto: Boolean

    /** Colour for fades and scrims over this background, following its look. */
    val chromeTint: Color

    @Composable
    fun Layer(modifier: Modifier)
}

@Stable
interface AppSwitchRenderer {
    @Composable
    fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean)
}

val LocalAppSurfaceCustomization = staticCompositionLocalOf<AppSurfaceCustomization?> { null }

/** The background drawn by the nearest background host, when it is a customized one. */
val LocalAppSurfaceBackground = staticCompositionLocalOf<AppSurfaceBackground?> { null }
