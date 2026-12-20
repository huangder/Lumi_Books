package com.huangder.lumibooks.ui.space

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.huangder.lumibooks.R

@Composable
internal fun SpaceWelcome(wave: SpaceWave, ready: Boolean, motion: Boolean, onDone: () -> Unit) {
    var entering by remember(wave) { mutableStateOf(false) }
    val intro = remember(wave) { Animatable(if (motion) 0f else 1f) }
    val canEnter by remember(wave) { derivedStateOf { intro.value >= .55f } }
    val progress = wave.clock
    val origin = wave.origin
    LaunchedEffect(ready, motion) {
        if (!motion) intro.snapTo(1f)
        else if (ready) intro.animateTo(1f, tween(920, easing = LinearEasing))
    }
    BackHandler { if (ready) entering = true }
    val effect = if (entering && motion && Build.VERSION.SDK_INT >= 33)
        remember { runCatching { WaterFront() }.getOrNull() } else null
    if (effect != null && Build.VERSION.SDK_INT >= 33) {
        DisposableEffect(wave, effect) {
            val wake = runCatching { WaterFront(incoming = true) }.getOrNull()
            if (wake != null) wave.incomingLayer = Modifier.graphicsLayer {
                val t = progress.value / SWEEP_MS
                renderEffect = if (t > 0f && t < 1f) wake.frame(wave.origin, size.width, size.height, t) else null
            }
            onDispose { wave.incomingLayer = Modifier }
        }
    }
    LaunchedEffect(entering, motion) {
        if (!entering) return@LaunchedEffect
        if (motion) progress.animateTo(TRANSITION_MS.toFloat(), tween(TRANSITION_MS, easing = LinearEasing))
        onDone()
    }
    // The crest has cleared the viewport. Let the live cards finish their travel.
    val cleared by remember(wave) { derivedStateOf { progress.value >= SWEEP_MS } }
    if (cleared) {
        Box(Modifier.fillMaxSize().zIndex(2f).clickable(interactionSource = null, indication = null) {})
        return
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().zIndex(2f)
            .onGloballyPositioned { wave.root = it.positionInRoot() }
            .onSizeChanged { wave.bounds = Offset(it.width.toFloat(), it.height.toFloat()) }
            .clickable(interactionSource = null, indication = null) {}
            .graphicsLayer {
                val t = progress.value / SWEEP_MS
                compositingStrategy = if (t > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                renderEffect = if (Build.VERSION.SDK_INT >= 33 && effect != null && t > 0f)
                    effect.frame(origin, size.width, size.height, t) else null
            }
            .drawWithContent {
                drawContent()
                val t = progress.value / SWEEP_MS
                if (effect == null && t > 0f) {
                    val radius = waveRadius(origin, size.width, size.height, t)
                    drawCircle(Color.White.copy(alpha = .6f), radius, origin, style = Stroke(14.dp.toPx()))
                    drawCircle(Color(0x809087ff), radius, origin, style = Stroke(5.dp.toPx()))
                    drawCircle(Color.Transparent, radius, origin, blendMode = BlendMode.Clear)
                }
            }.background(Color(0xfffaf9f6))
    ) {
        val unit = minOf(maxWidth, maxHeight * .54f)
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = smoothInterval(intro.value, 0f, .68f) }) {
            fun glow(x: Float, y: Float, color: Color) {
                val at = Offset(size.width*x, size.height*y)
                val r = size.minDimension*.33f
                drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha=0f)), at, r), r, at)
            }
            glow(.2f,.11f,Color(0x220b254e))
            glow(.66f,.115f,Color(0x47ff947d))
            glow(.64f,.32f,Color(0x50668eca))
            glow(.97f,.21f,Color(0x36daa1ff))
            glow(.04f,.74f,Color(0x36cf9cff))
        }
        Column(Modifier.align(Alignment.TopCenter).padding(top = maxHeight*.145f),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.space_discover), color = Color.Black, fontSize = 14.sp,
                modifier = Modifier.arrive(intro, 0f, .44f, 12.dp, .98f))
            Row(Modifier.arrive(intro, .09f, .65f, 24.dp, .91f)) {
                val title = with(androidx.compose.ui.platform.LocalDensity.current) { (unit*.12f).toSp() }
                Text("LUMI", color = Color.Black, fontSize = title, fontWeight = FontWeight.Black)
                Text("SPACE", color = Color.Black, fontSize = title, fontWeight = FontWeight.Light)
            }
        }
        Image(painterResource(R.drawable.space_welcome_phone), null,
            Modifier.align(Alignment.TopCenter).offset(y = maxHeight*.38f).width(unit*.80f)
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .aspectRatio(1291f/2751f)
                .arrive(intro, .16f, .90f, 108.dp, .92f),
            contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter)
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = maxHeight*.07f)
            .width(unit*.49f).height(52.dp)
            .onGloballyPositioned {
                wave.origin = it.positionInRoot() - wave.root + Offset(it.size.width / 2f, it.size.height / 2f)
            }
            .arrive(intro, .50f, 1f, 26.dp, .78f)
            .clip(CircleShape).background(Color.White.copy(alpha=.94f))
            .clickable(enabled = ready && canEnter && !entering, role = Role.Button) {
                entering = true
            },
            contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.space_welcome_go), stringResource(R.string.space_enter),
                Modifier.fillMaxWidth(.94f))
        }
    }
}

private fun Modifier.arrive(
    intro: Animatable<Float, AnimationVector1D>, start: Float, end: Float, rise: Dp, from: Float
): Modifier = graphicsLayer {
    val t = ((intro.value - start) / (end - start)).coerceIn(0f, 1f)
    val remaining = (1f - t) * (1f - t) * (1f - t)
    alpha = smoothInterval(t, 0f, .64f)
    translationY = rise.toPx() * remaining
    scaleX = 1f - (1f - from) * remaining
    scaleY = scaleX
    transformOrigin = TransformOrigin(.5f, .15f)
}

@androidx.annotation.RequiresApi(33)
private class WaterFront(private val incoming: Boolean = false) {
    private val shader = android.graphics.RuntimeShader("""
        uniform shader content;
        uniform float2 origin;
        uniform float radius;
        uniform float band;
        uniform float incoming;
        uniform float strength;
        uniform float2 bounds;
        half4 main(float2 p) {
            float2 v = p - origin;
            float d = length(v);
            float2 ray = v/max(d,1.0);
            float x = (d-radius)/band + 0.32*v.x/bounds.x;
            // Ahead of the crest, bend towards the touch. Behind it, briefly
            // carry the incoming rows downwards before they settle in place.
            if (incoming > 0.5) {
                if (x < -2.4 || x > 0.5) return content.eval(p);
                float lag = max(0.0, -x);
                float wake = exp(-1.1*lag)*cos(3.2*lag)*(1.0-smoothstep(1.6,2.4,lag));
                float2 q = p + (ray*0.28 + float2(0.06,-0.08))*band*wake*strength;
                float2 edge = abs(ray)*band*0.032*(1.0-smoothstep(0.1,1.45,lag))*strength;
                q = clamp(q,edge+0.5,bounds-edge-0.5);
                half4 base = content.eval(q);
                half3 split = half3(content.eval(q+edge).r,base.g,content.eval(q-edge).b);
                return half4(min(split,half3(base.a)),base.a);
            }
            if (x < -1.0) return half4(0);
            if (x > 1.8) return content.eval(p);
            float a = 1.0-smoothstep(0.0,1.0,abs(x));
            float pull = 1.0-smoothstep(0.0,1.8,abs(x));
            float2 q = p + (ray*(0.56*pull+sin(x*5.0)*a*0.13)+float2(-0.10,-0.15)*pull)*band*strength;
            float2 shift = ray*(band*0.055*a);
            q = clamp(q,abs(shift)+0.5,bounds-abs(shift)-0.5);
            half3 rgb = half3(content.eval(q+shift).r,content.eval(q).g,content.eval(q-shift).b);
            half3 tint = half3(0.65+0.33*cos(5.0*x),0.6+0.27*sin(6.0*x),0.97);
            half alpha = half(smoothstep(-0.78,0.25,x));
            return half4(mix(rgb,tint,half(a*0.6))*alpha,alpha);
        }
    """)
    fun frame(o: Offset, w: Float, h: Float, t: Float): RenderEffect {
        shader.setFloatUniform("origin",o.x,o.y)
        shader.setFloatUniform("bounds",w,h)
        shader.setFloatUniform("incoming",if (incoming) 1f else 0f)
        shader.setFloatUniform("strength",minOf(1f,t*9f,(1f-t)*6f))
        shader.setFloatUniform("radius",waveRadius(o,w,h,t))
        shader.setFloatUniform("band",minOf(w,h)*.28f*minOf(1f,t*10f))
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader,"content").asComposeRenderEffect()
    }
}
