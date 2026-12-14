# Unloop

**Break the endless scroll. Reclaim your day.**

Unloop is an Android anti-doomscrolling app built with a **Warm Editorial Flutter UI** (`lib/`) paired with a **Native Kotlin Android background engine** (`android/app/src/main/kotlin/com/example/scroll_guard/`). It uses an on-device `AccessibilityService` to detect short-form video feeds in real time, enforce Dual Caps, allow DM-linked Reels without infinite swiping, and display calm behavioural friction overlays.

---

## Screenshots

| Timer | Feed Scope | Caps & Rhythm | Strict Mode |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/dashboard.jpg" width="200" alt="Timer & Milestones" /> | <img src="docs/screenshots/feed_rules.jpg" width="200" alt="Feed Scope" /> | <img src="docs/screenshots/schedule.jpg" width="200" alt="Caps & Rhythm" /> | <img src="docs/screenshots/strict_mode.jpg" width="200" alt="Strict Mode" /> |

---

## Key Features

### 1. Surgical Feed-Level Blocking (Native Kotlin)
- **Focused Scope:** Monitors **Instagram Reels** (`com.instagram.android`), **YouTube Shorts** (`com.google.android.youtube`), **Snapchat Spotlight** (`com.snapchat.android`), and **Browser Reels/Shorts URLs** (`instagram.com/reels`, `instagram.com/reel/`, `youtube.com/shorts`, `m.youtube.com/shorts` across Chrome, Firefox, Samsung Internet, Brave, Edge, and Opera).
- **Allow DM Reels, Block the Swipe:** Opening a Reel directly from Instagram DMs allows watching that initial video. Swiping vertically (`TYPE_VIEW_SCROLLED`, `750ms` debounce) exits the DM exception and triggers `GLOBAL_ACTION_BACK` when caps or locks are active—returning you to DMs without closing Instagram.
- **No False Positives:** Explicitly excludes Instagram Home, Explore grids, Stories (`reel_viewer_*`), DMs (`direct_*`), YouTube Home carousels, and comment/caption/horizontal scrolls.

### 2. Live Floating Reel Counter Pill
- **Non-Touch-Blocking Overlay (`FloatingReelPillOverlay.kt`):** Renders a Warm Editorial pill (`#FBF6F5` surface, `#221A1A` tabular `tnum` digits) near the top-center below the status bar using `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_IN_SCREEN` so likes, comments, shares, and swipes pass through untouched.
- **Dynamic Milestone & Cap Tints:** Moss (`#14B8A6`) early on, warm amber (`#F5A524`) at **10+** and **20+** daily reels, and coral (`#E85A4F`) at `>= 80%` or cap.
- **Instant Hide:** Automatically hides when leaving Reels/Shorts/Spotlight, switching apps, entering an **Unloop Break** (Guilt-Free window), or hitting a cooldown.

### 3. Dual Caps, Milestones & Unloop Break
- **Minimum 5-Reel Threshold:** Both **Session Limit** (`5–30` reels, default `5`) and **Daily Budget** (`5–100` reels, default `20`) enforce a minimum floor of `5` reels in both Flutter and Kotlin.
- **Live Milestones:** Prominent **Reels watched today** counter on the Timer screen with interactive **5 min floor**, **10 reels**, and **20 reels** milestone badges synced live over `EventChannel` (`com.example.scroll_guard/events`).
- **Scheduled Unloop Break (Guilt-Free Window):** Configure a daily time window (e.g. `20:00 – 20:30`, including overnight ranges) where feed blocks, prompts, and overlays relax automatically.

### 4. Behavioural Friction & Replacement Nudges
- **3-Second Intentionality Pause (`OverlayManager.kt`):** Warm blush/white `"Why are you here?"` prompt on opening Instagram or YouTube with `[Reply to DM / Search]`, `[Watch Lecture / Study]`, and `[Just Bored (Leave App)]` (which immediately triggers `GLOBAL_ACTION_HOME`).
- **80% Visual De-stimulation:** Non-touch-blocking desaturated tint when reaching `80%` of your session or daily cap.
- **Cooldown & Replacement App Launcher:** Displays reels blocked, time reclaimed, and a one-tap launch button for your chosen productive app (e.g., Kindle, Notion, Anki, Obsidian, Duolingo).
- **Payment Safe Mode:** Quick **Pause for Payment** card on the Feeds tab to open Android Accessibility Settings before using UPI / Google Pay.

### 5. Anti-Bypass & Strict Mode
- **Native Lock:** When Strict Mode is enabled, `BudgetAndWindowEngine.kt` rejects limit-loosening changes unless a 5-minute unlock window is active.
- **Three Unlock Options:**
  - **Accountability Partner PIN:** Optional `4–6` digit PIN stored as a SHA-256 hash.
  - **Settings Cooldown Timer:** Configurable `15m – 24h` waiting delay.
  - **50-Character Confirmation Phrase:** `"I choose intentional focus over mindless scrolling"`.
- **Uninstall Protection:** Opt-in Android `DeviceAdminReceiver` (`ScrollGuardDeviceAdminReceiver.kt`) to prevent impulsive uninstallation while Strict Mode is active.

### 6. Focus Score (`0–100`)
- Computed by `UsageStatsHelper.kt` using `UsageStatsManager` daily foreground time (penalizing excess short-video minutes and reels watched; rewarding blocked reels and productive app minutes).

---

## Architecture

```text
scroll_guard/
├── agent.md                                          # Persistent architectural & MethodChannel contract
├── pubspec.yaml
├── docs/screenshots/                                 # UI screenshots for README
├── test/unloop_test.dart                             # Widget & MethodChannel contract tests
├── lib/
│   ├── main.dart                                     # Warm Editorial theme & Timer/Feeds/Schedule/Strict tabs
│   ├── core/
│   │   ├── bridge/native_bridge.dart                 # Typed MethodChannel & EventChannel wrapper
│   │   ├── storage/local_prefs.dart                  # Reactive state mirror
│   │   ├── theme/unloop_palette.dart                 # Warm Editorial color & tabular-digit tokens
│   │   └── widgets/brand_app_icon.dart               # Vector brand icons (IG, YT, Snap, Browser)
│   └── features/
│       ├── dashboard/dashboard_screen.dart           # Breathing counter ring, 10/20 milestones, Focus Score
│       ├── rules/feed_rules_screen.dart              # Feed Scope toggles, Payment Safe Mode, replacement app
│       ├── rules/schedule_window_screen.dart         # Dual Cap sliders (min 5), Unloop Break, cooldown
│       ├── strict_mode/strict_mode_screen.dart       # Strict Mode lock, Partner PIN, Permissions Checklist
│       └── onboarding/permissions_wizard_screen.dart # Accessibility, Overlay, Usage Access, Battery setup
└── android/app/src/main/
    ├── AndroidManifest.xml
    ├── res/xml/
    │   ├── accessibility_service_config.xml
    │   └── device_admin_policies.xml
    └── kotlin/com/example/scroll_guard/
        ├── MainActivity.kt
        ├── service/ScrollGuardAccessibilityService.kt
        ├── detectors/
        │   ├── FeedDetector.kt
        │   └── BrowserUrlDetector.kt
        ├── engine/BudgetAndWindowEngine.kt
        ├── overlay/
        │   ├── OverlayManager.kt
        │   └── FloatingReelPillOverlay.kt
        ├── admin/ScrollGuardDeviceAdminReceiver.kt
        └── stats/UsageStatsHelper.kt
```

---

## Getting Started

### Prerequisites
- Flutter SDK (`>= 3.2.0`, tested on `3.41.7`)
- Android SDK (`minSdk 26`, `compileSdk 36`, NDK `28.2.13676358`)

### Run Locally
```bash
flutter pub get
flutter analyze --no-pub
flutter test --no-pub
flutter run
```

### Required Android Permissions
1. **Accessibility Service** (Unloop) — detects short-form feeds and browser URLs locally on-device.
2. **Display Over Other Apps** — renders the floating reel counter pill, 3s Intentionality Pause, and Cooldown screen.
3. **Usage Access** — powers the daily `0–100` Focus Score.
4. **Unrestricted Battery Optimization** *(recommended)* — prevents OEM background killing.
