#version 330
uniform float Time;
uniform vec2 Resolution;
uniform vec2 Mouse;
uniform int Mode;      // Активный шейдер фона (0..3)
uniform int ActiveTab; // Активная вкладка слева (0..3 модули, 4 = THEMES)

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
        mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

// Процедурные '0' и '1' для фоновой матрицы
float drawBit(vec2 uv, float bit) {
    vec2 p = uv - 0.5;
    if (bit > 0.5) {
        float stem = step(abs(p.x), 0.05) * step(abs(p.y), 0.30);
        float serif = step(abs(p.x + 0.065), 0.065) * step(abs(p.y - 0.22), 0.04);
        return clamp(stem + serif, 0.0, 1.0);
    } else {
        float d = abs(length(p * vec2(1.4, 1.0)) - 0.27);
        return 1.0 - smoothstep(0.045, 0.075, d);
    }
}

float rectMask(vec2 p, vec2 bMin, vec2 bMax) {
    vec2 s = step(bMin, p) * step(p, bMax);
    return s.x * s.y;
}

float rectBorder(vec2 p, vec2 bMin, vec2 bMax) {
    return rectMask(p, bMin, bMax) - rectMask(p, bMin + 1.0, bMax - 1.0);
}

// Расстояние до отрезка AB (векторная скелетная отрисовка без лесенок)
float segDist(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

// Скелетные символы из словаря SKELETONS [0..4] x [0..6]
float ch_A(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(2.0, 6.0)));
    d = min(d, segDist(p, vec2(2.0, 6.0), vec2(4.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 2.0), vec2(3.0, 2.0)));
    return d;
}
float ch_B(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(0.0, 0.0)));
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(4.0, 5.0)));
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(3.0, 3.0)));
    d = min(d, segDist(p, vec2(3.0, 3.0), vec2(0.0, 3.0)));
    d = min(d, segDist(p, vec2(3.0, 3.0), vec2(4.0, 2.0)));
    d = min(d, segDist(p, vec2(4.0, 2.0), vec2(4.0, 1.0)));
    d = min(d, segDist(p, vec2(4.0, 1.0), vec2(3.0, 0.0)));
    d = min(d, segDist(p, vec2(3.0, 0.0), vec2(0.0, 0.0)));
    return d;
}
float ch_C(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(1.0, 6.0)));
    d = min(d, segDist(p, vec2(1.0, 6.0), vec2(0.0, 5.0)));
    d = min(d, segDist(p, vec2(0.0, 5.0), vec2(0.0, 1.0)));
    d = min(d, segDist(p, vec2(0.0, 1.0), vec2(1.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 0.0), vec2(3.0, 0.0)));
    d = min(d, segDist(p, vec2(3.0, 0.0), vec2(4.0, 1.0)));
    return d;
}
float ch_D(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(0.0, 0.0)));
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(2.0, 0.0)));
    d = min(d, segDist(p, vec2(2.0, 0.0), vec2(4.0, 2.0)));
    d = min(d, segDist(p, vec2(4.0, 2.0), vec2(4.0, 4.0)));
    d = min(d, segDist(p, vec2(4.0, 4.0), vec2(2.0, 6.0)));
    d = min(d, segDist(p, vec2(2.0, 6.0), vec2(0.0, 6.0)));
    return d;
}
float ch_E(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(4.0, 6.0), vec2(0.0, 6.0)));
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(0.0, 0.0)));
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(4.0, 0.0)));
    d = min(d, segDist(p, vec2(0.0, 3.0), vec2(3.0, 3.0)));
    return d;
}
float ch_G(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(1.0, 6.0)));
    d = min(d, segDist(p, vec2(1.0, 6.0), vec2(0.0, 5.0)));
    d = min(d, segDist(p, vec2(0.0, 5.0), vec2(0.0, 1.0)));
    d = min(d, segDist(p, vec2(0.0, 1.0), vec2(1.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 0.0), vec2(3.0, 0.0)));
    d = min(d, segDist(p, vec2(3.0, 0.0), vec2(4.0, 1.0)));
    d = min(d, segDist(p, vec2(4.0, 1.0), vec2(4.0, 3.0)));
    d = min(d, segDist(p, vec2(4.0, 3.0), vec2(2.0, 3.0)));
    return d;
}
float ch_H(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(0.0, 0.0)));
    d = min(d, segDist(p, vec2(4.0, 6.0), vec2(4.0, 0.0)));
    d = min(d, segDist(p, vec2(0.0, 3.0), vec2(4.0, 3.0)));
    return d;
}
float ch_I(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(1.0, 6.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(2.0, 6.0), vec2(2.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 0.0), vec2(3.0, 0.0)));
    return d;
}
float ch_M(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(0.0, 6.0)));
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(2.0, 3.0)));
    d = min(d, segDist(p, vec2(2.0, 3.0), vec2(4.0, 6.0)));
    d = min(d, segDist(p, vec2(4.0, 6.0), vec2(4.0, 0.0)));
    return d;
}
float ch_N(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(0.0, 6.0)));
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(4.0, 0.0)));
    d = min(d, segDist(p, vec2(4.0, 0.0), vec2(4.0, 6.0)));
    return d;
}
float ch_O(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(1.0, 6.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(4.0, 5.0)));
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(4.0, 1.0)));
    d = min(d, segDist(p, vec2(4.0, 1.0), vec2(3.0, 0.0)));
    d = min(d, segDist(p, vec2(3.0, 0.0), vec2(1.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 0.0), vec2(0.0, 1.0)));
    d = min(d, segDist(p, vec2(0.0, 1.0), vec2(0.0, 5.0)));
    d = min(d, segDist(p, vec2(0.0, 5.0), vec2(1.0, 6.0)));
    return d;
}
float ch_P(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(0.0, 6.0)));
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(4.0, 5.0)));
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(4.0, 4.0)));
    d = min(d, segDist(p, vec2(4.0, 4.0), vec2(3.0, 3.0)));
    d = min(d, segDist(p, vec2(3.0, 3.0), vec2(0.0, 3.0)));
    return d;
}
float ch_R(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(0.0, 6.0)));
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(4.0, 5.0)));
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(4.0, 4.0)));
    d = min(d, segDist(p, vec2(4.0, 4.0), vec2(3.0, 3.0)));
    d = min(d, segDist(p, vec2(3.0, 3.0), vec2(0.0, 3.0)));
    d = min(d, segDist(p, vec2(2.0, 3.0), vec2(4.0, 0.0)));
    return d;
}
float ch_S(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(4.0, 5.0), vec2(3.0, 6.0)));
    d = min(d, segDist(p, vec2(3.0, 6.0), vec2(1.0, 6.0)));
    d = min(d, segDist(p, vec2(1.0, 6.0), vec2(0.0, 5.0)));
    d = min(d, segDist(p, vec2(0.0, 5.0), vec2(0.0, 4.0)));
    d = min(d, segDist(p, vec2(0.0, 4.0), vec2(4.0, 2.0)));
    d = min(d, segDist(p, vec2(4.0, 2.0), vec2(4.0, 1.0)));
    d = min(d, segDist(p, vec2(4.0, 1.0), vec2(3.0, 0.0)));
    d = min(d, segDist(p, vec2(3.0, 0.0), vec2(1.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 0.0), vec2(0.0, 1.0)));
    return d;
}
float ch_T(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(4.0, 6.0)));
    d = min(d, segDist(p, vec2(2.0, 6.0), vec2(2.0, 0.0)));
    return d;
}
float ch_L(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(0.0, 0.0)));
    d = min(d, segDist(p, vec2(0.0, 0.0), vec2(4.0, 0.0)));
    return d;
}
float ch_U(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(0.0, 1.0)));
    d = min(d, segDist(p, vec2(0.0, 1.0), vec2(1.0, 0.0)));
    d = min(d, segDist(p, vec2(1.0, 0.0), vec2(3.0, 0.0)));
    d = min(d, segDist(p, vec2(3.0, 0.0), vec2(4.0, 1.0)));
    d = min(d, segDist(p, vec2(4.0, 1.0), vec2(4.0, 6.0)));
    return d;
}
float ch_V(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(2.0, 0.0)));
    d = min(d, segDist(p, vec2(2.0, 0.0), vec2(4.0, 6.0)));
    return d;
}
float ch_X(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(4.0, 0.0)));
    d = min(d, segDist(p, vec2(4.0, 6.0), vec2(0.0, 0.0)));
    return d;
}
float ch_Y(vec2 p) {
    float d = 1e5;
    d = min(d, segDist(p, vec2(0.0, 6.0), vec2(2.0, 3.0)));
    d = min(d, segDist(p, vec2(4.0, 6.0), vec2(2.0, 3.0)));
    d = min(d, segDist(p, vec2(2.0, 3.0), vec2(2.0, 0.0)));
    return d;
}

// Названия вкладок слева (0: COMBAT, 1: RENDER, 2: MOVEMENT, 3: MISC, 4: THEMES)
float drawTabLabel(vec2 p, vec2 pos, float scale, int idx) {
    float d = 1e5;
    if (idx == 0) { // COMBAT
        float s = scale * 0.65;
        float stepX = s * 5.6;
        d = min(d, ch_C((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_M((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_B((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_A((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_T((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
    } else if (idx == 1) { // RENDER
        float s = scale * 0.65;
        float stepX = s * 5.6;
        d = min(d, ch_R((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_N((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_D((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_R((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
    } else if (idx == 2) { // MOVEMENT
        float s = scale * 0.52;
        float stepX = s * 5.5;
        d = min(d, ch_M((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_V((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_M((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
        d = min(d, ch_N((p - (pos + vec2(stepX * 6.0, 0.0))) / s) * s);
        d = min(d, ch_T((p - (pos + vec2(stepX * 7.0, 0.0))) / s) * s);
    } else if (idx == 3) { // MISC
        float s = scale * 0.65;
        float stepX = s * 5.6;
        d = min(d, ch_M((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_I((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_S((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_C((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
    } else if (idx == 4) { // VISUAL
        float s = scale * 0.65;
        float stepX = s * 5.6;
        d = min(d, ch_V((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_I((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_S((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_U((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_A((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_L((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
    } else if (idx == 5) { // PROMOCODE
        float s = scale * 0.46;
        float stepX = s * 5.4;
        d = min(d, ch_P((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_R((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_M((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_C((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 6.0, 0.0))) / s) * s);
        d = min(d, ch_D((p - (pos + vec2(stepX * 7.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 8.0, 0.0))) / s) * s);
    } else { // THEMES
        float s = scale * 0.65;
        float stepX = s * 5.6;
        d = min(d, ch_T((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_H((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_M((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_E((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_S((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
    }
    return 1.0 - smoothstep(0.65, 1.35, d);
}

// Названия карточек тем справа (0: TOPOGRAPHY, 1: RADAR, 2: XOR, 3: MATRIX)
float drawThemeLabel(vec2 p, vec2 pos, float scale, int idx) {
    float s = scale * 0.65;
    float stepX = s * 5.6;
    float d = 1e5;
    if (idx == 0) { // TOPOGRAPHY
        d = min(d, ch_T((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_P((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_G((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_R((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
        d = min(d, ch_A((p - (pos + vec2(stepX * 6.0, 0.0))) / s) * s);
        d = min(d, ch_P((p - (pos + vec2(stepX * 7.0, 0.0))) / s) * s);
        d = min(d, ch_H((p - (pos + vec2(stepX * 8.0, 0.0))) / s) * s);
        d = min(d, ch_Y((p - (pos + vec2(stepX * 9.0, 0.0))) / s) * s);
    } else if (idx == 1) { // RADAR
        d = min(d, ch_R((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_A((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_D((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_A((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_R((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
    } else if (idx == 2) { // XOR
        d = min(d, ch_X((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_O((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_R((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
    } else { // MATRIX
        d = min(d, ch_M((p - (pos + vec2(stepX * 0.0, 0.0))) / s) * s);
        d = min(d, ch_A((p - (pos + vec2(stepX * 1.0, 0.0))) / s) * s);
        d = min(d, ch_T((p - (pos + vec2(stepX * 2.0, 0.0))) / s) * s);
        d = min(d, ch_R((p - (pos + vec2(stepX * 3.0, 0.0))) / s) * s);
        d = min(d, ch_I((p - (pos + vec2(stepX * 4.0, 0.0))) / s) * s);
        d = min(d, ch_X((p - (pos + vec2(stepX * 5.0, 0.0))) / s) * s);
    }
    return 1.0 - smoothstep(0.65, 1.35, d);
}

void main() {
    vec2 uv = gl_FragCoord.xy / Resolution;
    vec2 aspectUv = gl_FragCoord.xy / Resolution.y;
    float vignette = 1.0 - length(uv - 0.5) * 0.55;
    
    vec3 bg = vec3(0.055, 0.055, 0.068) * vignette;
    vec3 grey = vec3(0.115, 0.115, 0.135);
    vec3 red = vec3(0.88, 0.10, 0.15);
    vec3 coral = vec3(0.92, 0.42, 0.40);

    float dist = length(gl_FragCoord.xy - Mouse);
    float glow = exp(-dist * 0.004);

    vec3 col = bg;

    // --- 1. ЖИВОЙ ФОН (ВЫБРАННЫЙ В ВКЛАДКЕ THEMES) ---
    if (Mode == 0) {
        float st = Time * 0.16;
        float h = noise(aspectUv * 3.0 + vec2(st, -st * 0.6)) * 0.65
                + noise(aspectUv * 6.0 - vec2(st * 0.5, st * 0.8)) * 0.35;
        float levels = h * 9.0;
        float distMain = min(fract(levels), 1.0 - fract(levels)) / fwidth(levels);
        float mainLine = 1.0 - smoothstep(0.6, 1.5, distMain);

        float halfLevels = levels + 0.5;
        float distDash = min(fract(halfLevels), 1.0 - fract(halfLevels)) / fwidth(halfLevels);
        float dashMask = step(0.15, sin((aspectUv.x + aspectUv.y) * 95.0 + h * 15.0));
        float dashLine = (1.0 - smoothstep(0.4, 1.1, distDash)) * dashMask * 0.55;

        float colorMix = smoothstep(0.25, 0.75, noise(aspectUv * 2.5 - st * 0.4));
        vec3 lineCol = mix(red, coral, colorMix);
        col = mix(bg, lineCol, clamp(mainLine + dashLine, 0.0, 1.0) * (0.65 + 0.35 * glow));
    }
    else if (Mode == 1) {
        vec2 center = Resolution * 0.5;
        vec2 d = gl_FragCoord.xy - center;
        float rDist = length(d);
        float angle = atan(d.y, d.x);

        float rings = 1.0 - smoothstep(0.6, 1.6, abs(mod(rDist, 130.0) - 65.0));
        float axes = step(abs(d.x), 0.75) + step(abs(d.y), 0.75);
        float radarGrid = clamp(rings * 0.55 + axes * 0.35, 0.0, 1.0);

        float sweep = mod(angle + Time * 1.15, 6.28318);
        float beam = smoothstep(1.35, 0.0, sweep);

        col = bg + grey * radarGrid;
        col += red * (beam * 0.25 + rings * beam * 0.65 + glow * 0.06);
    }
    else if (Mode == 2) {
        ivec2 p = ivec2((gl_FragCoord.xy + vec2(Time * 28.0, Time * 14.0)) * 0.35);
        int val = abs((p.x + p.y) ^ (p.x - p.y)) % 11;
        if (val == 0) col = mix(grey, red, 0.14 + 0.86 * glow);
        else if (val == 1) col = mix(bg, grey, 0.4);
    }
    else if (Mode == 3) {
        vec2 cellSize = vec2(22.0, 30.0);
        vec2 grid = floor(gl_FragCoord.xy / cellSize);
        vec2 cellUv = fract(gl_FragCoord.xy / cellSize);

        float r1 = hash(grid);
        float r2 = hash(grid + vec2(37.2, 91.7));

        float bitTime = Time * (0.4 + r1 * 1.8) + r2 * 50.0;
        float bit = step(0.5, hash(grid + floor(bitTime)));
        float glyph = drawBit(cellUv, bit);

        float flashTime = Time * (0.6 + r2 * 2.2) + r1 * 30.0;
        float flashSeed = hash(grid + floor(flashTime) * 1.7);
        float flashFade = 1.0 - fract(flashTime);
        float randomRed = step(0.84, flashSeed) * smoothstep(0.0, 0.7, flashFade);

        vec3 textColor = mix(grey, red, clamp(randomRed + glow, 0.0, 1.0));
        col = mix(bg, textColor, glyph);
    }

    // --- 2. ГЛАВНОЕ ОКНО МЕНЮ (90% ЭКРАНА) ---
    vec2 margin = Resolution * 0.05;
    vec2 winMin = margin;
    vec2 winMax = Resolution - margin;
    if (rectMask(gl_FragCoord.xy, winMin, winMax) < 0.5) discard;
    float headerY = winMax.y - 44.0;
    float sidebarX = winMin.x + 170.0;

    if (rectMask(gl_FragCoord.xy, winMin, winMax) > 0.5) {
        col = mix(col, vec3(0.04, 0.04, 0.05), 0.55);

        if (gl_FragCoord.x < sidebarX && gl_FragCoord.y < headerY) {
            col = mix(col, vec3(0.03, 0.03, 0.04), 0.45);
        }

        col = mix(col, vec3(0.20, 0.20, 0.24), rectBorder(gl_FragCoord.xy, winMin, winMax));
        col = mix(col, red, step(abs(gl_FragCoord.y - headerY), 1.0));
        if (gl_FragCoord.y < headerY) {
            col = mix(col, vec3(0.18, 0.18, 0.22), step(abs(gl_FragCoord.x - sidebarX), 0.8));
        }

        // --- 3. ЛЕВАЯ ПАНЕЛЬ ВКЛАДОК ---
        float tabH = 42.0;
        for (int i = 0; i < 7; i++) {
            float yTop = headerY - 12.0 - float(i) * (tabH + 6.0);
            if (i == 5) {
                yTop = winMin.y + 12.0 + tabH * 2.0 + 6.0;
            } else if (i == 6) {
                yTop = winMin.y + 12.0 + tabH;
            }
            float yBot = yTop - tabH;
            vec2 tMin = vec2(winMin.x + 10.0, yBot);
            vec2 tMax = vec2(sidebarX - 10.0, yTop);

            if (rectMask(gl_FragCoord.xy, tMin, tMax) > 0.5) {
                bool isActive = (ActiveTab == i);
                float isHover = rectMask(Mouse, tMin, tMax);

                vec3 tabFill = isActive ? vec3(0.16, 0.065, 0.08) : mix(vec3(0.075, 0.075, 0.09), vec3(0.11, 0.11, 0.135), isHover);
                col = mix(col, tabFill, 0.88);
                col = mix(col, isActive ? red : vec3(0.18, 0.18, 0.22), rectBorder(gl_FragCoord.xy, tMin, tMax));

                if (isActive && gl_FragCoord.x < tMin.x + 3.5) col = red;

                float lbl = drawTabLabel(gl_FragCoord.xy, vec2(tMin.x + 16.0, tMin.y + 14.0), 3.2, i);
                col = mix(col, isActive ? vec3(1.0) : vec3(0.75, 0.75, 0.80), lbl);
            }
        }

        // --- 4. ПРАВОЕ ПРОСТРАНСТВО КОНТЕНТА ---
        vec2 contentMin = vec2(sidebarX + 24.0, winMin.y + 24.0);
        vec2 contentMax = vec2(winMax.x - 24.0, headerY - 24.0);

        if (ActiveTab == 6) {
            float itemH = 46.0;
            float gap = 10.0;
            float listW = 340.0;

            for (int c = 0; c < 4; c++) {
                float yTop = contentMax.y - float(c) * (itemH + gap);
                vec2 cMin = vec2(contentMin.x, yTop - itemH);
                vec2 cMax = vec2(contentMin.x + listW, yTop);

                if (rectMask(gl_FragCoord.xy, cMin, cMax) > 0.5) {
                    bool isSelected = (Mode == c);
                    float isHover = rectMask(Mouse, cMin, cMax);

                    vec3 itemFill = isSelected ? vec3(0.16, 0.065, 0.08) : mix(vec3(0.07, 0.07, 0.085), vec3(0.10, 0.10, 0.125), isHover);
                    col = mix(col, itemFill, 0.86);
                    col = mix(col, isSelected ? red : vec3(0.20, 0.20, 0.24), rectBorder(gl_FragCoord.xy, cMin, cMax));

                    if (isSelected && gl_FragCoord.x < cMin.x + 3.5) col = red;

                    vec2 dotPos = vec2(cMax.x - 22.0, (cMin.y + cMax.y) * 0.5);
                    if (length(gl_FragCoord.xy - dotPos) < 5.5) {
                        col = isSelected ? red : vec3(0.16, 0.16, 0.20);
                    }

                    float tLbl = drawThemeLabel(gl_FragCoord.xy, vec2(cMin.x + 18.0, cMin.y + 15.0), 3.1, c);
                    col = mix(col, isSelected ? vec3(1.0) : vec3(0.78, 0.78, 0.83), tLbl);
                }
            }
        }
    }

    fragColor = vec4(col, 0.95);
}
