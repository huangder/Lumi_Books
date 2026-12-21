package com.huangder.lumibooks.ui.components

// Pixel coordinates are in the sampled backdrop, including its halo. Each horizontal
// capsule is a line segment dilated by a circle. xy = outward gradient, z = distance.
internal const val GlassFusionShader = """
uniform shader content;
uniform float4 leftCap;
uniform float4 rightCap;
uniform float4 optics; // sampled dp, progress, pressed side, drag toward neighbour
uniform float4 material; // left and right opacity, dark mode, edge lighting
uniform float2 lens;
layout(color) uniform half4 leftTint;
layout(color) uniform half4 rightTint;

float3 capsule(float2 p, float4 box) {
    float2 c = box.xy;
    c.x += clamp(p.x - c.x, -box.z, box.z);
    float2 v = p - c;
    float r = length(v);
    return float3(v / max(0.001, r), r - box.w);
}

half4 main(float2 p) {
    float dp = optics.x;
    float t = optics.y;
    float gap = max(0.0, (rightCap.x - rightCap.z - rightCap.w) - (leftCap.x + leftCap.z + leftCap.w));
    float4 pressed = mix(leftCap, rightCap, optics.z);
    // Lift the touched shell first. Expanding the radius keeps a long capsule
    // from growing in proportion to its full width. Leave the other shell still.
    float roundness = 1.0 - smoothstep(0.0, pressed.w, pressed.z);
    float lift = 1.0 - (1.0 - t) * (1.0 - t);
    float growth = min(gap * 0.74, pressed.w * mix(0.14, 0.22, roundness)) * lift;
    float4 left = leftCap;
    float4 right = rightCap;
    left.w += growth * (1.0 - optics.z);
    right.w += growth * optics.z;
    float3 a = capsule(p, left);
    float3 b = capsule(p, right);
    // Bridge only the remaining distance. On release the neck clears while
    // the button is still raised. No blending across the gap on light taps.
    float bridge = smoothstep(0.50, 1.0, t);
    float waist = min(leftCap.w, rightCap.w) * (0.036 + 0.014 * optics.w);
    float k = max(0.001, (2.0 * (gap - growth) + 4.0 * waist) * bridge);
    float h = clamp(0.5 + 0.5 * (b.z - a.z) / k, 0.0, 1.0);
    float d = mix(b.z, a.z, h) - k * h * (1.0 - h);
    float aa = max(0.6, dp * 0.24);
    float shade = 0.043 * exp(-max(d, 0.0) / (3.0 * dp));
    if (d > aa) return half4(0.0, 0.0, 0.0, shade);
    float2 grad = mix(b.xy, a.xy, h);
    float magnitude = length(grad);
    float2 n = grad / max(magnitude, 0.001);
    float depth = max(-d, 0.0);
    float u = max(0.0, 1.0 - depth / lens.x);
    float displacement = lens.y * (1.0 - sqrt(max(0.0, 1.0 - u * u)));
    // Vanishing gradient at the neck must not flip a full-strength refraction.
    float2 sampleAt = p - grad * displacement;
    half4 base = content.eval(sampleAt);
    float dark = material.z;
    float y = mix((p.y - right.y) / right.w, (p.y - left.y) / left.w, h);
    float wash = mix(material.y, material.x, h) + max(0.0, -y - 0.16) * 0.065 + max(0.0, y + 0.16) * 0.022;
    float3 tint = mix(float3(1.0), float3(0.145, 0.145, 0.157) + max(-y, 0.0) * 0.07, dark);
    float4 color = mix(float4(base), float4(tint, 1.0), clamp(wash, 0.0, 1.0));
    // Preserve accent and destructive fills, blending only through the neck.
    half4 fill = mix(rightTint, leftTint, h);
    color.rgb = mix(color.rgb, float3(fill.rgb), 0.82 * fill.a);
    float unit = max(dp, 1.0);
    float rim = 1.0 - smoothstep(0.0, 0.48 * unit + aa, depth);
    float spec = max(0.0, dot(n, float2(0.55, -0.835)));
    float glow = (0.04 + 0.31 * n.y * n.y + 0.11 * pow(spec, 8.0)) * material.w;
    float light = glow * exp(-depth / (0.66 * unit)) * smoothstep(0.0, 0.4, magnitude);
    color.rgb *= 1.0 - rim * (0.073 + 0.095 * n.x * n.x) * material.w;
    color.rgb = mix(color.rgb, float3(color.a), light);
    return half4(mix(color, float4(0.0, 0.0, 0.0, shade), smoothstep(-aa, aa, d)));
}
"""
