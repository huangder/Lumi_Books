package com.huangder.lumibooks.ui.animation

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.animation.AnimationUtils
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.MotionPreference
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class)
class PagePushWindowTest {
    @Test fun navigationPagesInheritTheSystemWindowAnimations() {
        val application = RuntimeEnvironment.getApplication()
        val attributes = intArrayOf(android.R.attr.windowAnimationStyle, android.R.attr.windowIsTranslucent)
        val base = ContextThemeWrapper(application, R.style.Theme_EBookReader).obtainStyledAttributes(attributes)
        try {
            val animations = base.getResourceId(0, 0)
            assertNotEquals(0, animations)
            for (theme in listOf(R.style.Theme_EBookReader_Page, R.style.Theme_EBookReader_Page_NoPreview)) {
                val page = ContextThemeWrapper(application, theme).obtainStyledAttributes(attributes)
                try {
                    assertEquals(animations, page.getResourceId(0, 0))
                    assertFalse(page.getBoolean(1, false))
                } finally {
                    page.recycle()
                }
            }
        } finally {
            base.recycle()
        }
    }

    private fun activity(page: Boolean = false, restored: Boolean = false): ComponentActivity {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java, Intent()).create().get()
        activity.setTheme(if (page) R.style.Theme_EBookReader_Page_Push else R.style.Theme_EBookReader)
        shadowOf(activity).setIsTaskRoot(!page)
        PagePushTransitions.onActivityCreated(activity, if (restored) Bundle() else null)
        PagePushTransitions.onActivityStarted(activity)
        return activity
    }

    @Test fun openingSharesOneProgressWithItsParentInsteadOfStartingTwoAnimations() {
        val parent = activity()
        PagePushTransitions.onActivityResumed(parent)
        val child = activity(page = true)
        val scene = PagePushTransitions.scene(child)!!
        if (Build.VERSION.SDK_INT >= 30) {
            assertTrue(scene.moving)
            assertEquals(0f, scene.progress, 0f)
            assertSame(scene, PagePushTransitions.scene(parent)!!.coveredBy)
            for (i in 0..100) {
                scene.progress = i / 100f
                assertEquals(1f - i / 100f, pagePushOffset(scene.progress, false), 0.0001f)
                assertEquals(-0.25f * i / 100f, pagePushOffset(scene.progress, true), 0.0001f)
            }
        }
        PagePushTransitions.onActivityDestroyed(child)
        assertNull(PagePushTransitions.scene(parent)!!.coveredBy)
        PagePushTransitions.onActivityDestroyed(parent)
    }

    @Test fun restoredPageDoesNotReplayEntrance() {
        val parent = activity()
        PagePushTransitions.onActivityResumed(parent)
        val child = activity(page = true, restored = true)
        assertFalse(PagePushTransitions.scene(child)!!.moving)
        assertEquals(1f, PagePushTransitions.scene(child)!!.progress, 0f)
        PagePushTransitions.onActivityDestroyed(child)
        PagePushTransitions.onActivityDestroyed(parent)
    }

    @Test fun independentTaskDoesNotUseAnUnrelatedPausedPageAsItsParent() {
        val root = activity()
        assertFalse(PagePushTransitions.scene(root)!!.moving)
        PagePushTransitions.onActivityResumed(root)
        val child = activity(page = true)
        PagePushTransitions.onActivityDestroyed(child)
        PagePushTransitions.onActivityDestroyed(root)
        val next = activity(page = true)
        assertFalse(PagePushTransitions.scene(next)!!.moving)
        PagePushTransitions.onActivityDestroyed(next)
    }

    @Test fun motionPreferenceIsImmediatelyAvailableToOpeningAndClosingHost() {
        val root = activity()
        PagePushTransitions.onActivityResumed(root)
        val child = activity(page = true)
        PagePushTransitions.updateMotion(child, MotionPreference.FAST, false)
        assertEquals(PagePushSpeed.FAST, PagePushTransitions.scene(child)!!.speed)
        PagePushTransitions.updateMotion(child, MotionPreference.STANDARD, true)
        assertEquals(PagePushSpeed.NONE, PagePushTransitions.scene(child)!!.speed)
        PagePushTransitions.onActivityDestroyed(child)
        PagePushTransitions.onActivityDestroyed(root)
    }

    @Test fun allFourDeviceCornersArePreservedIndependently() {
        val corners = PageCorners(50f, 51f, 60f, 61f)
        val outline = corners.createOutline(Size(1000f, 2000f), LayoutDirection.Ltr, Density(1f)) as Outline.Rounded
        assertEquals(50f, outline.roundRect.topLeftCornerRadius.x, 0f)
        assertEquals(51f, outline.roundRect.topRightCornerRadius.x, 0f)
        assertEquals(60f, outline.roundRect.bottomRightCornerRadius.x, 0f)
        assertEquals(61f, outline.roundRect.bottomLeftCornerRadius.x, 0f)
    }

    @Test fun secondaryWindowWithMissingOrZeroCornersInheritsTheDeviceRadius() {
        assertEquals(72f, resolvedPageRadius(0f, 72f, 32f), 0f)
        assertEquals(72f, resolvedPageRadius(null, 72f, 32f), 0f)
        assertEquals(64f, resolvedPageRadius(64f, 72f, 32f), 0f)
        assertEquals(32f, resolvedPageRadius(0f, null, 32f), 0f)
    }

    @Test fun expandedShadowKeepsEachCornerCenteredOnThePageCorner() {
        val corners = PageCorners(50f, 51f, 60f, 61f)
        val spread = 24f
        val shadow = corners.expanded(spread).createOutline(
            Size(1000f + spread * 2, 2000f + spread * 2), LayoutDirection.Ltr, Density(1f)) as Outline.Rounded
        // The shadow is drawn at (-spread, -spread), so its curved corner centers
        // coincide with the page instead of leaving a vertical rectangular strip.
        assertEquals(corners.topLeft, shadow.roundRect.topLeftCornerRadius.x - spread, 0f)
        assertEquals(corners.bottomLeft, shadow.roundRect.bottomLeftCornerRadius.x - spread, 0f)
        assertEquals(corners.topRight, shadow.roundRect.topRightCornerRadius.x - spread, 0f)
        assertEquals(corners.bottomRight, shadow.roundRect.bottomRightCornerRadius.x - spread, 0f)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun cachedShadowHasAFadingEdgeAndRoundCornersWithoutAFullPageBitmap() {
        val corners = PageCorners(30f, 35f, 45f, 40f)
        val shadow = buildPageShadow(Size(250f, 400f), corners, 24f)
        val pixels = shadow.image.toPixelMap()
        val edge = shadow.padding.toInt()
        assertTrue(shadow.image.width < 80)
        assertTrue(pixels[edge - 3, 200].alpha > pixels[edge - 18, 200].alpha)
        assertTrue(pixels[edge - 3, 0].alpha < pixels[edge - 3, 200].alpha)
        assertTrue((edge until shadow.image.width).any { pixels[it, 0].alpha > 0f })
        assertEquals(0f, pixels[edge + 20, 200].alpha, 0f)
    }

    @Test fun predictiveBackReplaysLatestProgressAndThenUpdatesImmediatelyUntilCommit() {
        var position = 1f
        val gesture = PagePushGesture { position = it }
        gesture.start(position)
        gesture.update(0.2f)
        gesture.update(0.4f)
        assertEquals(1f, position, 0f)
        gesture.ready()
        assertEquals(0.6f, position, 0.0001f)
        gesture.update(0.7f)
        assertEquals(0.3f, position, 0.0001f)
        assertTrue(gesture.stop())
        gesture.update(1f)
        assertEquals(0.3f, position, 0.0001f)
    }

    @Test fun cancellingBeforePreparationFinishesIgnoresDelayedReadiness() {
        var position = 1f
        val gesture = PagePushGesture { position = it }
        gesture.start(position)
        gesture.update(0.7f)
        assertFalse(gesture.stop())
        gesture.ready()
        assertEquals(1f, position, 0f)
        gesture.start(position)
        gesture.ready()
        assertEquals(1f, position, 0f)
    }

    @Test fun standardAndFastTimingMatchTheWindowFallback() {
        assertEquals(560, PAGE_PUSH_DURATION)
        assertEquals(380, PAGE_PUSH_FAST_DURATION)
        assertTrue(PagePushEasing.transform(0.25f) < 0.8f)
        assertEquals(1f, PagePushEasing.transform(1f), 0.0001f)
        val root = activity()
        assertEquals(560L, AnimationUtils.loadAnimation(root, R.anim.lumi_push_open_enter).duration)
        assertEquals(380L, AnimationUtils.loadAnimation(root, R.anim.lumi_push_open_enter_fast).duration)
        PagePushTransitions.onActivityDestroyed(root)
    }
}
