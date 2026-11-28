# CubeKestrel

**CubeKestrel** is a lightweight, high-performance Fabric client mod for **Minecraft 1.21** featuring a custom GLSL shader menu with vector typography, 4 animated themes, BedWars & PvP utilities, anticheat auto-calibration, and an instant Self-Destruct mode.

Official [website](0xh00k-dev.github.io/cheats/CubeKestrel)

---

## Features

- **Custom GLSL Shader GUI (`Right Shift`)**: Crisp vector typography rendered inside a fragment shader with 4 live background themes (**Topography**, **Radar**, **XOR**, **Matrix**) and zero FPS drop.
- **Combat**:
  - **KillAura**: Smooth rotations, hitbox prediction, W-Tap, ignore invisibles, friend protection, and anti-bridge-fall lock on narrow bridges.
  - **BowAimbot** & **ArrowDodge**: Trajectory prediction and automatic sidestep evasion from incoming arrows.
- **BedWars & Movement**:
  - **BedRadar**: 360° directional indicators, defense layer scanner, and shortest break-path renderer.
  - **Scaffold (Telly Bridge)** & **BlockClutch**: Legit sprint-jumping bridge builder with MoveFix and automatic void-catch clutch.
  - **AutoCalibrate**, **Speed**, **HighJump**, **AutoWaterDrop**: Automatic server movement limit detection and safe fall recovery.
- **Visuals & Misc**:
  - **X-Ray** (with searchable block filter), **PlayerESP**, **ItemESP** (with 2D item icons), **FullBright**, **Freecam**, **Cosmetics**, and **HUD** arraylist.
  - **Self-Destruct (Panic Mode)**: Instantly disables all modules, clears the HUD, locks the menu, and hides the mod from **ModMenu** with a single hotkey. Pressing the hotkey again restores everything.

---

## Installation (Pre-built `.jar`)

1. Install **Fabric Loader** for **Minecraft 1.21** and download the matching **Fabric API**.
2. Download the latest release (`ck-v4.8.2-1.21.jar`) from [GitHub Releases]((https://github.com/0xH00k-dev/CubeKestrel/release)) or the [official website](0xh00k-dev.github.io/cheats/CubeKestrel).
3. Place both `ck-v4.8.2-1.21.jar` and `fabric-api-*.jar` into your `.minecraft/mods/` folder.
4. Launch the game via the Fabric 1.21 profile.

---

## Building from Source (Java 25 Setup)

Because the JDK binaries exceed GitHub's 100 MB file limit, the `java25/` directory is excluded from the repository. To compile the mod yourself:

1. **Download JDK 25** (OpenJDK 25 / Eclipse Temurin 25 for your OS).
2. **Extract the JDK into the `java25/` folder** inside the project root so the structure looks like this:
   ```text
   CubeKestrel/
   ├── java25/
   │   ├── bin/
   │   ├── lib/
   │   └── ...
   ├── src/
   ├── build.gradle
   └── gradlew
   ```
3. **Build the `.jar` file:**
   * **Linux / macOS:**
     ```bash
     chmod +x gradlew
     JAVA_HOME=./java25 ./gradlew build
     ```
   * **Windows (CMD / PowerShell):**
     ```bat
     set JAVA_HOME=%cd%\java25
     gradlew.bat build
     ```
4. Grab the compiled `.jar` from `build/libs/` (ignore the `-sources.jar` file).

---

## How to Use

1. **Open Menu**: Press `Right Shift` in-game to open the **CubeKestrel** shader menu.
2. **Toggle & Bind Modules**: Left-click a module card to toggle it. Right-click (or click the arrow) to expand settings and set a custom hotkey in the **Bind** field.
3. **Anticheat Calibration**: Before using **Speed** or **HighJump** on a server, enable **AutoCalibrate** in the **Movement** tab so the client can detect safe movement thresholds.
4. **Hide During Screen-Share (Panic Mode)**: Bind a hotkey to **SelfDestruct** in the **Misc** tab. Pressing it once wipes all active visuals, disables modules, and removes CubeKestrel from ModMenu; pressing it again brings everything back.

---

## License & Terms of Use

**Copyright © 2026 0xH00k-dev. All Rights Reserved.**

This project is **Source-Available** under a strict proprietary license (see [LICENSE](LICENSE)).
- You may view, compile, and use official builds for personal, non-commercial gameplay.
- **Forking for redistribution, modifying, rebranding, AI-rewriting, or re-uploading to third-party sites/Telegram/Discord without prior signed written permission is strictly prohibited.**
- Official downloads are available **only** on [GitHub](https://github.com) and the [official website](https://github.io).

### Disclaimer
**CubeKestrel** is an independent project and is not affiliated with Mojang Studios, Microsoft, or the Fabric team. Provided "AS IS" strictly for educational and informational purposes.

## Contact & License

If you have any questions about CubeKestrel or any of my projects, feel free to email me at **0xH00K.dev@gmail.com**.

**Copyright © 2026 0xH00k-dev. All Rights Reserved.**

This project is **Source-Available** under a strict proprietary license (see [LICENSE](LICENSE)).
- You may view, compile, and use official builds for personal, non-commercial gameplay.
- **Forking for redistribution, modifying, rebranding, AI-rewriting, or re-uploading to third-party sites/Telegram/Discord without prior signed written permission is strictly prohibited.**
- Official downloads are available **only** on [GitHub]([https://github.com](https://github.com/0xH00k-dev/CubeKestrel/) and the [official website](0xh00k-dev.github.io/cheats/CubeKestrel).

