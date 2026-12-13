<div align="center">

<img src="docs/assets/banner.png" alt="FasT — One-Handed Gesture Launcher for Android" width="100%" />

<br /><br />

### Stop hunting for icons.
**Draw one letter with your thumb — open any app, folder, or VPN in 0 ms.**

<br />

<a href="https://github.com/xTeardx/FasT/releases/latest">
  <img src="https://img.shields.io/badge/⬇_Download_APK-v2.0_(2.35_MB)-0B57D0?style=for-the-badge&logo=android&logoColor=white" alt="Download FasT APK" height="40" />
</a>

<br /><br />

<p>
  <img src="https://img.shields.io/badge/Android-10--15-34A853?style=flat-square" alt="Android 10–15" />
  <img src="https://img.shields.io/badge/No_Root-Required-131418?style=flat-square" alt="No Root" />
  <img src="https://img.shields.io/badge/Zero-Ads_&_Notifications-4285F4?style=flat-square" alt="Zero Ads" />
  <img src="https://img.shields.io/badge/EN_|_RU-Auto-F3ECE1?style=flat-square" alt="EN | RU" />
</p>

</div>

---

<div align="center">
  <img src="docs/assets/demo.gif" alt="FasT Live Demo" width="820" />
  <br />
  <sub>One thumb. Any screen. Draw <b>T</b> for Telegram, <b>V</b> to toggle VPN, or <b>C</b> for a smart folder. The Thumb Zone can be made completely invisible in Settings.</sub>
</div>

---

## Why people love FasT

- **⚡ Truly instant (`0 ms` mode)** — actions fire the exact millisecond your thumb leaves the glass, with smooth Pixel-native app transitions.
- **🪄 Apps & Smart Folders automatically** — bind **1 app** to launch it directly, or **2–8 apps** to bloom a floating Material 3 pill folder.
- **🔑 One-stroke VPN & System Actions** — toggle **VPN** (via app shortcuts), **Flashlight**, **Wi-Fi**, **Bluetooth**, **Screenshot**, **Lock screen**, or **Play/Pause** without pulling down the shade.
- **👻 Invisible when you don't need it** — zero persistent notifications, pauses automatically inside open apps, hides on Always-On Display, and passes normal taps right through.

---

<div align="center">
  <img src="docs/assets/showcase.png" alt="FasT Screenshots" width="100%" />
</div>

---

## Install in 30 seconds

1. **[Download FasT-v2.0.apk](https://github.com/xTeardx/FasT/releases/latest)** (`2.35 MB`) and install it.
2. Open **FasT** and enable **Touch pass-through** in Accessibility Settings.
   > **Android 13–15 tip:** if the toggle is grayed out for sideloaded APKs, open **App Info → ⋮ (top right) → Allow restricted settings**, then enable it.
3. Draw your first letter in the thumb zone — **you're set.**

*(Optional: add the **Fast Touch** Quick Settings tile in your notification shade for a 1-tap on/off switch.)*

---

<details>
<summary><b>🛠️ For developers — Build from source & Tech stack</b></summary>

<br />

- **Stack:** Kotlin 2.0.21 · Jetpack Compose · Material 3 Expressive · Custom `$P` Point-Cloud Recognizer · `TYPE_ACCESSIBILITY_OVERLAY` · 120 Hz Vsync Spring Physics
- **SDK:** Min API 29 (Android 10) → Target API 35 (Android 15) · R8 release build (`2.35 MB`)

```powershell
git clone https://github.com/xTeardx/FasT.git
cd FasT/android
.\gradlew.bat assembleRelease
adb install -r app\build\outputs\apk\release\app-release.apk
```

</details>

<div align="center">
  <br />
  <sub>Made for effortless one-handed speed on Android.</sub>
</div>
