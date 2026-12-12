# Lumen

[![Linktree](https://img.shields.io/badge/linktree-1de9b6?style=for-the-badge&logo=linktree&logoColor=white)](https://linktr.ee/nicos_nicolaou)
[![Site](https://img.shields.io/badge/Site-blue?style=for-the-badge&label=Web)](https://nicosnicolaou16.github.io/)
[![X](https://img.shields.io/badge/X-%23000000.svg?style=for-the-badge&logo=X&logoColor=white)](https://twitter.com/nicolaou_nicos)
[![LinkedIn](https://img.shields.io/badge/linkedin-%230077B5.svg?style=for-the-badge&logo=linkedin&logoColor=white)](https://linkedin.com/in/nicos-nicolaou-a16720aa)
[![Medium](https://img.shields.io/badge/Medium-12100E?style=for-the-badge&logo=medium&logoColor=white)](https://medium.com/@nicosnicolaou)
[![Mastodon](https://img.shields.io/badge/-MASTODON-%232B90D9?style=for-the-badge&logo=mastodon&logoColor=white)](https://androiddev.social/@nicolaou_nicos)
[![Bluesky](https://img.shields.io/badge/Bluesky-0285FF?style=for-the-badge&logo=Bluesky&logoColor=white)](https://bsky.app/profile/nicolaounicos.bsky.social)
[![Dev.to blog](https://img.shields.io/badge/dev.to-0A0A0A?style=for-the-badge&logo=dev.to&logoColor=white)](https://dev.to/nicosnicolaou16)
[![YouTube](https://img.shields.io/badge/YouTube-%23FF0000.svg?style=for-the-badge&logo=YouTube&logoColor=white)](https://www.youtube.com/@nicosnicolaou16)
[![Google Developer Profile](https://img.shields.io/badge/Developer_Profile-blue?style=for-the-badge&label=Google)](https://g.dev/nicolaou_nicos)

An interactive Android playground that merges **light** and **blur** in Jetpack Compose. A single
draggable light source illuminates a scene of glass cards — and the very same light model decides
what stays in focus. Whatever the light touches is sharp; everything in shadow melts into a
progressive blur.

Built to showcase the new graphics APIs from the
**[Jetpack Compose November '26 release (Compose 1.13)](https://developer.android.com/blog/posts/jetpack-compose-november-2026-release)**.

> [!NOTE]
> Compose 1.13 does not ship a dedicated "lighting" API. The lighting in Lumen is built from
> **AGSL `RuntimeShader`s** plus the **`dropShadow` / `innerShadow`** modifiers, and that same
> light model drives the new **progressive blur** APIs.

## ✨ Features

* **Light-Driven Focus:** The scene is blurred with the new **progressive blur**
  (`Modifier.blur { blurRadiusSpec = ... }`) centred on the light — sharp where it's lit, blurred
  where it's dark.
* **Three Focus Modes:**
    * **Spotlight** – built-in `BlurRadiusSpec.radialGradient` around the light.
    * **Caustic** – a procedural blur map from `BlurRadiusSpec.shader`, driven by the **same AGSL
      light falloff** used for the lighting, with caustic ripples flowing out of the bulb.
    * **Off** – no blur, lighting only.
* **Dynamic Lighting (AGSL):** Ambient darkness, an additive bloom with a hot core and slowly
  turning god-rays, and a **rim light** that glows on the card edge facing the light.
* **Light-Aware Shadows:** Each card casts a `dropShadow` **away** from the light, receives
  coloured **bounce light** toward it, and gets an `innerShadow` highlight on the lit edge and
  occlusion on the far edge.
* **Frosted Light Rig:** A settings dialog using the new **window blur properties**
  (`blurBehindRadius`, `backgroundBlurRadius`, `scrimAlpha`, `windowShape`) with an iridescent
  edge from **`Modifier.border` + `ShaderBrush(RuntimeShader)`**. It falls back to a solid panel
  when `isCrossWindowBlurEnabled` is `false`.
* **Live Controls:** Hue, intensity, reach, max blur and darkness, all adjustable in real time.
* **Gestures:** Drag to move the light, tap to drop it, double-tap to toggle the idle orbit.
* **Zero-Recomposition Animation:** Light position and time are read only in **draw / layout
  phase lambdas**, so moving the light never triggers recomposition.

## 📸 Screenshots & Demos

<p align="left">
  <img src="examples/screenshot_spotlight.png" alt="Spotlight Focus Mode" height="500" width="200">
  <img src="examples/screenshot_caustic.png" alt="Caustic Focus Mode" height="500" width="200">
  <img src="examples/screenshot_light_rig.png" alt="Frosted Light Rig Dialog" height="500" width="200">
  <img src="examples/example_gif1.gif" alt="Dragging the Light" height="500" width="200">
  <img src="examples/example_gif2.gif" alt="Changing Hue and Reach" height="500" width="200">
</p>

## 🛠️ Tech Stack & Libraries

This project is built with **[Kotlin](https://kotlinlang.org/docs/getting-started.html)** and
utilizes the latest Compose graphics APIs:

- **UI:** [Jetpack Compose](https://developer.android.com/develop/ui/compose), [Material 3](https://developer.android.com/develop/ui/compose/designsystems/material3)
- **Blur (Compose 1.13):** [Progressive blur – `BlurRadiusSpec`](https://developer.android.com/develop/ui/compose/graphics/blur/overview) (`radialGradient`, `shader`, `uniform`), [Common blur use cases](https://developer.android.com/develop/ui/compose/graphics/blur/examples)
- **Window Blur (Compose 1.13):** [`DialogProperties`](https://developer.android.com/reference/kotlin/androidx/compose/ui/window/DialogProperties) (`blurBehindRadius`, `backgroundBlurRadius`, `scrimAlpha`, `windowShape`), `LocalWindowInfo.isCrossWindowBlurEnabled`
- **Shaders:** [AGSL `RuntimeShader`](https://developer.android.com/develop/ui/views/graphics/agsl), `ShaderBrush`, `Modifier.border` with runtime shaders
- **Shadows:** [`Modifier.dropShadow` / `Modifier.innerShadow`](https://developer.android.com/develop/ui/compose/graphics/draw/shadows)
- **Layout:** [`FlowRow`](https://developer.android.com/develop/ui/compose/layouts/flow)
- **State & Animation:** Compose snapshot state, `withFrameNanos` frame clock, draw-phase state reads

## 🏗️ Architecture

Lumen is a single-screen showcase, so it keeps the structure intentionally small. A single
`@Stable` **`LightState`** is the source of truth for the light, and every visual layer reads from
it.

### Rendering Pipeline

```
LightState (position, time, hue, intensity, reach, maxBlur, ambient, mode)
     │
     ├──▶ 1. LitScene      – cards + background, blurred by Modifier.blur { BlurRadiusSpec }
     │                       (radialGradient OR shader mask from the shared light falloff)
     ├──▶ 2. LightOverlay  – AGSL darkness + additive bloom / god-rays
     ├──▶ 3. LightOrb      – the bulb, with a coloured dropShadow glow
     └──▶ 4. Hud           – crisp, never-blurred controls
                              └──▶ LightRigDialog (window blur + shader border)
```

### Project Structure

```
├── MainActivity.kt      # Edge-to-edge entry point
├── LightState.kt        # @Stable light state + FocusMode
├── Shaders.kt           # AGSL sources: blur mask, darkness, glow, rim, iridescent
├── LumenScreen.kt       # Scene, lit cards, light overlay, orb, HUD
└── LightRigDialog.kt    # Frosted settings dialog (window blur)
```

### Shared Light Model

All AGSL shaders share one falloff function, so the lighting and the blur always agree:

```glsl
float lightAt(float2 p) {
    float d = distance(p, lightPos) / reach;
    return intensity / (1.0 + 3.0 * d * d);
}
```

## ⚡ Performance Notes

* **No recomposition while animating:** the light position and time are read inside `blur { }`,
  `drawBehind`, `drawWithContent`, shadow blocks and `offset { }` lambdas only.
* **Reused shaders:** every `RuntimeShader` is created once with `remember` and only its uniforms
  change per frame.
* **Bounded shadow cache:** shadow radius and spread stay constant, and offset and alpha are
  quantized, so Compose can reuse cached shadows instead of creating new ones every frame.
* **Emulators:** full-screen progressive blur combined with shaders is GPU-heavy. For the smoothest
  results, test on a **physical Android 13+ device**, or use **Spotlight** mode on the emulator.

## 🔧 Versioning

- **Compose BOM:** **2026.11.01** (Compose 1.13)
- **Compile SDK:** **37.1**
- **Target SDK:** **37**
- **Minimum SDK:** **33** (required by gradient / shader blur and `RuntimeShader`)
- **Kotlin Version:** **2.3.0**
- **AGP Version:** **9.5.0**
- **Gradle Version:** **9.6.0*

## 📚 APIs & References

### Official Documentation

- [What's new in the Jetpack Compose November '26 release](https://developer.android.com/blog/posts/jetpack-compose-november-2026-release)
- [Blurring in Compose](https://developer.android.com/develop/ui/compose/graphics/blur/overview)
- [Common blur use cases](https://developer.android.com/develop/ui/compose/graphics/blur/examples)
- [Add shadows in Compose](https://developer.android.com/develop/ui/compose/graphics/draw/shadows)
- [AGSL: Android Graphics Shading Language](https://developer.android.com/develop/ui/views/graphics/agsl)
- [`androidx.compose.ui.graphics.blur` API reference](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/blur/package-summary)

## 🤖 Built with Claude

[![Built with Claude](https://img.shields.io/badge/Built_with-Claude-D97757?style=for-the-badge&logo=claude&logoColor=white)](https://claude.ai)

Lumen was created in collaboration with **[Claude](https://claude.ai)**, Anthropic's AI assistant.

**Claude helped with:**

* **Research:** reading the Compose November '26 release notes and API references to find the new
  blur and window-blur APIs and their exact signatures.
* **Concept:** the idea of merging both APIs by having **one light model drive both the lighting and
  the focus**.
* **Code:** the initial project setup, the Compose UI, and all of the AGSL shaders (blur mask,
  darkness, bloom, rim light, iridescent border).
* **Debugging:** reading Logcat output to track down a native-memory crash, then fixing it with
  constant shadow radii, quantized shadow values and reused brushes.
* **Docs:** this README.

**What I did:** testing on emulators and devices, running the code, reporting issues, design
decisions and the final review.

> [!NOTE]
> AI-generated code was reviewed and tested before being committed. If you spot something off,
> please open an issue.

## ⭐ Stargazers

If you enjoy this project, please give it a star!
Check out all the stargazers
here: [Stargazers on GitHub](https://github.com/NicosNicolaou16/Lumen/stargazers)

## 🙏 Support & Contributions

This project is actively maintained. Feedback, bug reports, and feature requests are welcome!
Please feel free to **open an issue** or submit a **pull request**.