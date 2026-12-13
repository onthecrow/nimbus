# Nimbus — integration guide

Nimbus draws an animated ring of glowing spikes **around** a Compose composable. It renders
*outside* the node's bounds and changes neither the node's size nor the surrounding layout, so it
can be attached to a button that already exists without touching its layout.

Backend is chosen automatically and looks the same everywhere: Skia SkSL on iOS / Desktop / Web,
AGSL on Android 33+, off-screen GLSL on older Android (zero-copy on API 29–32, `glReadPixels` on
26–28), and a Canvas fallback if GL is unavailable.

**Goal of this document:** attach the effect to buttons that already exist in a project, with the
exact parameters the library was tuned against.

---

## 1. Dependency

Published to Maven Central — no extra repository is needed beyond `mavenCentral()`.

```kotlin
// gradle/libs.versions.toml
[versions]
nimbus = "0.1.3"

[libraries]
nimbus = { module = "io.github.onthecrow:nimbus", version.ref = "nimbus" }
```

```kotlin
// build.gradle.kts — KMP module
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.nimbus)
        }
    }
}

// build.gradle.kts — plain Android module
dependencies {
    implementation(libs.nimbus)
}
```

Gradle module metadata resolves the right variant automatically (`nimbus-android`, `nimbus-jvm`,
`nimbus-iosarm64`, …), so a plain Android project depends on the same coordinate.

### Requirements

| | |
|---|---|
| Android `minSdk` | **26** or higher |
| Compose Multiplatform | built against **1.11.1** |
| Kotlin | built against **2.4.0** |

### ⚠️ `iosX64` is not published

Available targets: `android`, `jvm` (Desktop), `iosArm64`, `iosSimulatorArm64`, `js`, `wasmJs`.

**There is no `iosX64` artifact.** If the target project declares `iosX64()` and puts Nimbus in
`commonMain`, dependency resolution **will fail**. Options:

- drop `iosX64()` if the project only ever runs on Apple Silicon simulators (the usual case), or
- move the dependency out of `commonMain` into the source sets that do have an artifact.

Check this **before** adding the dependency — it is the most likely thing to break the build.

---

## 2. API

One entry point:

```kotlin
fun Modifier.nimbus(
    shape: Shape = RectangleShape,
    active: Boolean = true,
    layers: List<NimbusLayer> = /* library defaults — see the warning below */,
    sharpness: Float = 0.5f,            // 0 = wide rounded domes, 1 = drawn-out points
    collar: Dp = 4.dp,                  // band joining the spikes at their base; never negative
    effect: NimbusEffect = NimbusEffect.GLOW,   // GLOW | BLUR | HOLO
    effectIntensity: Float = 1f,        // 0 = bare geometry, 1 = full style
    countEasing: Easing = FastOutSlowInEasing,
    rotationEasing: Easing = LinearEasing,
    activationSpec: AnimationSpec<Float> = tween(600),
): Modifier
```

```kotlin
data class NimbusLayer(
    val color: Color,
    val minSpikesCount: Int = 4,        // count sweeps between min and max; equal values = fixed
    val maxSpikesCount: Int = 10,       // capped at 20 (shader loop limit)
    val maxPeakHeight: Float = 0.4f,    // fraction of the reference size, see below
    val alpha: Float = 0.85f,
    val spawnSpeed: Float = 0.10f,      // sweeps per second; one sweep = 1/spawnSpeed seconds
    val sizeChangeSpeed: Float = 1.2f,  // rad/s of each spike's own height pulsation
    val motionMode: NimbusMotion = NimbusMotion.RIGID,   // RIGID | INDEPENDENT
    val rotationSpeed: Float = 0.2f,    // rad/s, sign = direction; RIGID only
    val wobbleAmount: Float = 0.30f,    // INDEPENDENT only
    val wobbleSpeed: Float = 0.5f,      // INDEPENDENT only
    val jitter: Float = 0.12f,          // static irregularity, both modes
    val widthFactor: Float = 1.15f,     // >1 spikes merge into a ridge, <1 leaves gaps
)
```

**Reference size** = `min(width, height) / 2` — the radius of the largest circle fitting inside the
composable. `maxPeakHeight` is a fraction of it: on a `140.dp` button the reference size is `70.dp`,
so `maxPeakHeight = 0.2f` means spikes reach up to `14.dp` past the edge.

### ⚠️ Do not omit `layers`

`NimbusLayer.DefaultLayers` (what the `layers` parameter falls back to) is **not** what the sample
uses — its `maxPeakHeight` is `0.42f`/`0.48f` versus the sample's `0.12f`/`0.2f`, i.e. spikes
roughly **three times longer**. Omitting `layers` produces a visibly different, much spikier effect.
Always pass the list from §3.

---

## 3. Drop-in file with the sample's settings

Create this file once; it is the only thing needed to attach the effect to existing buttons.

```kotlin
package <your.package>

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.NimbusMotion
import com.onthecrow.nimbus.nimbus

/** Colour the sample's button takes while the effect is on. */
val NimbusAccent = Color(0xFF4DD0E1)

/** Colour it fades back to once the effect is off. */
val NimbusIdle = Color(0xFF20202C)

/**
 * The two layers the library was tuned against: a cyan ring turning one way and a violet one
 * turning slower the other way.
 */
val NimbusDefaultLayers: List<NimbusLayer> = listOf(
    NimbusLayer(
        color = Color(0xFF4DD0E1),
        minSpikesCount = 5,
        maxSpikesCount = 9,
        maxPeakHeight = 0.12f,
        alpha = 0.80f,
        spawnSpeed = 0.10f,
        sizeChangeSpeed = 1.20f,
        motionMode = NimbusMotion.RIGID,
        rotationSpeed = 0.20f,
        wobbleAmount = 0.30f,
        wobbleSpeed = 0.50f,
        jitter = 0.12f,
        widthFactor = 1.15f,
    ),
    NimbusLayer(
        color = Color(0xFF7C4DFF),
        minSpikesCount = 4,
        maxSpikesCount = 7,
        maxPeakHeight = 0.20f,
        alpha = 0.75f,
        spawnSpeed = 0.10f,
        sizeChangeSpeed = 1.20f,
        motionMode = NimbusMotion.RIGID,
        rotationSpeed = -0.15f,
        wobbleAmount = 0.30f,
        wobbleSpeed = 0.50f,
        jitter = 0.12f,
        widthFactor = 1.15f,
    ),
)

/**
 * `Modifier.nimbus` preconfigured exactly as in the sample.
 *
 * @param active whether the effect is shown; flipping it animates in/out over 700 ms.
 * @param shape MUST be the same shape the button itself is drawn with, or the spikes will not line
 *   up with its edges.
 */
fun Modifier.nimbusDefaults(
    active: Boolean,
    shape: Shape,
): Modifier = nimbus(
    shape = shape,
    active = active,
    layers = NimbusDefaultLayers,
    sharpness = 0.5f,
    collar = 4.dp,
    effect = NimbusEffect.GLOW,
    effectIntensity = 1f,
    countEasing = FastOutSlowInEasing,
    rotationEasing = LinearEasing,
    activationSpec = tween(700),
)
```

---

## 4. Attaching it to an existing button

```kotlin
val shape = CircleShape          // whatever the button already uses
var active by remember { mutableStateOf(false) }

Button(
    onClick = { active = !active },
    shape = shape,
    modifier = Modifier.nimbusDefaults(active = active, shape = shape),
) {
    Text("Go")
}
```

Nothing else changes: no wrapper, no size change, no layout change.

To also reproduce the sample's colour change, drive the button's container colour from the same
flag:

```kotlin
val containerColor by animateColorAsState(if (active) NimbusAccent else NimbusIdle)

Button(
    onClick = { active = !active },
    shape = shape,
    colors = ButtonDefaults.buttonColors(containerColor = containerColor),
    modifier = Modifier.nimbusDefaults(active = active, shape = shape),
) { Text("Go") }
```

`active` is an ordinary state flag — bind it to whatever the app already has (loading, selection,
recording…), not necessarily to a click.

---

## 5. Things that will bite

### The shape must match

Pass the button's own shape to `nimbusDefaults`. A mismatch (e.g. `CircleShape` on the button,
default `RectangleShape` in the modifier) makes the spikes grow from the wrong outline.

### Nothing above it may clip

The effect deliberately draws outside its bounds, so **any clipping ancestor cuts it off**. Watch
for:

- `Modifier.clip(...)` / `Modifier.graphicsLayer(clip = true)` on the button or a parent;
- a `Card`, `Surface` or `Box` with a shape wrapping the button closely;
- `LazyColumn` / `LazyRow` / `Row` / `Column` items, which clip at the item boundary;
- `Modifier.verticalScroll` containers.

Within one chain, a clip applies to everything after it, so `.nimbusDefaults(...)` must come
**before** any `.clip(...)`.

### Reserve room around the button

Spikes need free space or they will be visually cut by neighbouring content. Rough outward extent:

```
extent ≈ maxPeakHeight × min(width, height) / 2 + collar
```

With the settings above (`maxPeakHeight` up to `0.2f`, `collar = 4.dp`) on a `140.dp` button that is
about **18 dp** in every direction. Add padding or item spacing accordingly — padding on the parent,
not `Modifier.padding` between the size and the effect.

### Cost when off

While `active = false` the node is not redrawn at all, so an inactive button costs nothing. It is
safe to attach to many buttons and only switch on the relevant one.

### Layer count

`maxSpikesCount` is capped at **20** by the shader's loop limit. Layers are drawn back to front;
more layers means more shader passes, so keep it to a handful.

---

## 6. Verification checklist

1. Project's `minSdk` ≥ 26.
2. Project does **not** declare `iosX64()`, or Nimbus is kept out of that source set.
3. `implementation(libs.nimbus)` resolves — build once before touching UI code.
4. Same `shape` in the button and in `nimbusDefaults`.
5. No clipping ancestor over the button.
6. Toggle `active` and confirm the ring fades in over ~700 ms rather than popping.
