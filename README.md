This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

---

## Animation playground

The app is a single scrolling `Column` ([PlaygroundScreen.kt](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/playground/PlaygroundScreen.kt))
showing **4 «wavy neon orb» animations** — `Кольцо` (ring), `Блоб` (blob), `Кольца`
(concentric rings), `Жидкий диск` (liquid noise disc) — each rendered with **4 techniques**.

| Technique | Android | iOS | Where |
|---|---|---|---|
| **Compose Canvas + math** | ✅ | ✅ | commonMain — [CanvasOrb.kt](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/playground/canvas/CanvasOrb.kt) |
| **AGSL / SkSL shader** | ✅ AGSL `RuntimeShader` (API 33+, else Canvas fallback) | ✅ Skia `RuntimeEffect` | expect/actual — [shader/](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/playground/shader) |
| **Custom View + RenderEffect** | ✅ [OrbRenderEffectView](./shared/src/androidMain/kotlin/com/onthecrow/cmp_animation_playground/playground/nativeview/OrbRenderEffectView.kt) | 🚫 placeholder | androidMain only |
| **OpenGL ES (GLSurfaceView)** | ✅ [OrbGlSurfaceView](./shared/src/androidMain/kotlin/com/onthecrow/cmp_animation_playground/playground/nativeview/OrbGlSurfaceView.kt) | 🚫 placeholder | androidMain only |

**Key idea — one shader core, three GPU backends.** [OrbShaderSource.kt](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/playground/shader/OrbShaderSource.kt)
holds one dialect-neutral `orbBody()` (types `float2` / `half4`). AGSL (Android) and SkSL
(iOS) use it verbatim; OpenGL wraps it in a GLSL header with `#define float2 vec2` etc.

Notes / limitations:
- `RenderEffect` and `GLSurfaceView` are Android platform APIs with no CMP/iOS equivalent, so
  on iOS those two cells show an honest "Android only" placeholder.
- `androidx.compose.ui.graphics.Shader` is **not** a typealias to `org.jetbrains.skia.Shader`
  on iOS, so the iOS shader draws straight into the native Skia canvas (`canvas.skiaCanvas`).
- `OrbGlSurfaceView` uses `SurfaceView`; a grid of them inside a scrolling container can show
  compositing quirks on some devices — swap to a `TextureView`-based GL host if that bites.

To add a new animation: add a value to `OrbShape`, a `*_BODY` branch in `OrbShaderSource.kt`,
and a `when` branch in each renderer (`CanvasOrb`, `OrbRenderEffectView`).

## Spiky buttons (second screen)

The app has two tabs (`PrimaryTabRow` in [App.kt](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/App.kt));
the **Кнопки** tab is [SpikyButtonsScreen.kt](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/spiky/SpikyButtonsScreen.kt).

`SpikyButton` is a round `Surface` button with N layers of Bézier "spike" flowers drawn behind
it. The radius of each layer oscillates between valley and peak: `r(θ) = baseR + peakH · pow(0.5+0.5·cos(peakCount·(θ−angle)), expo)`.
Peaks of one layer sit in the valleys of the next (auto phase offset). Layers rotate and their
peak height "breathes" between per-layer bounds.

- **Configurable**: `buttonColor`, `List<SpikeLayer>` (layer count = list size; each layer has
  `color`, `alpha`, `minPeakHeight`/`maxPeakHeight`, `rotationSpeed`, `pulseSpeed`/`pulsePhase`),
  global `peakCount` (density) and `sharpness` (0 round → 1 pointy).
- **4 render variants** (`SpikeEffect`), all cross-platform: `CANVAS` (plain Bézier geometry +
  alpha), and three AGSL/SkSL shaders — `GLOW`, `BLUR`, `HOLO` (iridescent oil-slick + fresnel rim).
- Layer transparency is a first-class param and works in every variant. Shaders composite via
  Compose SrcOver and output premultiplied alpha (`half4(rgb*a, a)`); on Android < 33 they fall
  back to the Canvas variant.

Shared shader wrapper: [shadercore/AgslShader](./shared/src/commonMain/kotlin/com/onthecrow/cmp_animation_playground/shadercore/AgslShader.kt)
(AGSL on Android 33+, Skia `RuntimeEffect` on iOS) — one instance per drawn layer.

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…