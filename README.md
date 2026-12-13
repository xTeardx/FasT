<div align="center">

<img src="docs/assets/banner.png" alt="FasT — One-Handed Gesture Launcher for Android" width="100%" />

<br /><br />

**Draw a letter anywhere in your thumb zone — launch apps, smart folders, shortcuts (like VPN toggles), or system actions in milliseconds.**

<p>
  <a href="https://github.com/xTeardx/FasT/releases/latest">
    <img src="https://img.shields.io/badge/Download_APK-v2.0_(2.35_MB)-0B57D0?style=for-the-badge&logo=android&logoColor=white" alt="Download APK" />
  </a>
  <img src="https://img.shields.io/badge/Android-10%2B_(API_29--35)-34A853?style=for-the-badge&logo=android&logoColor=white" alt="Android 10+" />
  <img src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.0" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3_Expressive-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Languages-EN_%7C_RU-F3ECE1?style=for-the-badge" alt="EN | RU" />
  <img src="https://img.shields.io/badge/Root-Not_Required-131418?style=for-the-badge" alt="Zero Root" />
</p>

<p>
  <a href="#-live-demo">Live Demo</a> &nbsp;·&nbsp;
  <a href="#-why-fast">Features</a> &nbsp;·&nbsp;
  <a href="#-screenshots">Screenshots</a> &nbsp;·&nbsp;
  <a href="#-how-it-works">How It Works</a> &nbsp;·&nbsp;
  <a href="#-build--install">Build &amp; Install</a>
</p>

</div>

---

## ✨ Live Demo

<div align="center">
  <img src="docs/assets/demo.gif" alt="FasT Gesture Demo" width="820" />
</div>

---

## 🚀 Why FasT?

Modern phones are huge. **FasT** puts everything you use most under your natural thumb reach with a Circle-to-Search-inspired luminous trail and spring-driven Material 3 Expressive motion.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>⚡ 0 ms Instant Mode</h3>
      <p>Tune the recognition delay from <b>0 ms to 1500 ms</b> (with <code>Instant</code>, <code>Fast</code>, <code>Default</code>, and <code>Relaxed</code> presets). Set it to <code>0 ms</code> and actions fire the exact millisecond your finger leaves the glass.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🪄 Auto App &amp; Smart Folder</h3>
      <p>No extra toggles. Pick <b>1 app</b> in the gesture editor and FasT launches it directly. Pick <b>2–8 apps</b> and FasT automatically blooms a matte Pixel-style floating pill folder.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🔗 App Shortcuts &amp; VPN</h3>
      <p>Supports standard Android <code>ACTION_CREATE_SHORTCUT</code> providers. Bind a <b>VPN quick toggle</b>, specific chats, or deep app actions to a single letter — no need to pull down the shade.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🎛️ 8 Built-in System Actions</h3>
      <p>Toggle <b>Flashlight</b>, open the <b>Wi-Fi &amp; Internet</b> bottom panel, <b>Bluetooth</b>, <b>VPN settings</b>, take a <b>Screenshot</b>, <b>Lock screen</b>, open <b>Quick Settings</b>, or <b>Play/Pause</b> media.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🏠 Home-Screen Only &amp; Zero Notifications</h3>
      <p>When Accessibility is enabled, FasT uses <code>TYPE_ACCESSIBILITY_OVERLAY</code> (zero persistent notifications, zero "displaying over other apps" warning), passes normal taps through, and pauses inside open apps.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🎨 Material 3 Expressive &amp; Auto EN/RU</h3>
      <p>Dynamic Material You palettes, floating pill navigation, live aurora hero card, built-in practice pad, Quick Settings tile, and automatic <b>English / Russian</b> localization following your phone language.</p>
    </td>
  </tr>
</table>

---

## 📱 Screenshots

<div align="center">
  <img src="docs/assets/showcase.png" alt="FasT Pixel Screenshots" width="100%" />
</div>

---

## 🧠 How It Works

```mermaid
flowchart LR
    A["Thumb Zone Pad<br/>(Custom % Box)"] -->|"Swipe > 14dp"| B["Luminous Bézier Trail<br/>(120Hz Vsync + Sparkles)"]
    A -.->|"Plain Tap"| P["Touch Pass-Through<br/>(Accessibility dispatchGesture)"]
    B -->|"Delay 0–1500 ms"| C["$P Point-Cloud +<br/>Direction Recognizer"]
    C -->|"1 App"| D["Direct Launch Bloom"]
    C -->|"2–8 Apps"| E["Smart Pill Cloud<br/>(Tap or One-Stroke)"]
    C -->|"Shortcut"| F["Launcher Shortcut<br/>(e.g. VPN Toggle)"]
    C -->|"Action"| G["System Action<br/>(Torch, Screenshot, Wi-Fi...)"]
```

---

## 🛠️ Build & Install

> No Android Studio required — builds cleanly with Gradle CLI + Android SDK 35.

```powershell
# 1. Clone the repository
git clone https://github.com/xTeardx/FasT.git
cd FasT/android

# 2. Build debug APK
.\gradlew.bat assembleDebug
# (or with standalone Gradle 8.10.2: gradle assembleDebug --console=plain)

# 3. Install & launch on a USB-connected Android device
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell appops set com.fasttouch.app SYSTEM_ALERT_WINDOW allow
adb shell am start -n com.fasttouch.app/.MainActivity
```

### Recommended First-Run Setup
1. Open **FasT** and grant **Touch pass-through** in Android Accessibility Settings — this enables:
   - Zero persistent notifications (`TYPE_ACCESSIBILITY_OVERLAY`)
   - Tap pass-through inside your trigger zone
   - **Home screen only** mode (gestures pause inside other apps)
   - **Screenshot** & **Lock screen** actions
2. Pull down the Pixel **Quick Settings** shade, tap **Edit**, and add the **Fast Touch** tile for instant one-tap toggle.

---

## 🧩 Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin 2.0.21 (JVM 17) |
| **UI** | Jetpack Compose · Material 3 Expressive · Dynamic Color |
| **Gesture Engine** | Custom `$P` Point-Cloud + Stroke-Direction Recognizer |
| **Overlay** | `TYPE_ACCESSIBILITY_OVERLAY` (fallback `TYPE_APPLICATION_OVERLAY`) · 120Hz Vsync Spring Physics |
| **System Integration** | `AccessibilityService` · `TileService` · `CameraManager` · `ACTION_CREATE_SHORTCUT` |
| **Min / Target SDK** | Android 10 (API 29) → Android 15 (API 35) |

---

<div align="center">
  <sub>Built for effortless one-handed speed on Pixel &amp; Android.</sub>
</div>
