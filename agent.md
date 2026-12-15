# Unloop (`scroll_guard`) — Agent Architectural Contract

> **MANDATORY RULE:** Read this file before planning, creating, modifying, or debugging any file in `scroll_guard/`. Update this file immediately after any change to a `MethodChannel` method, argument key, return type, `SharedPreferences` key, target package/view ID, state machine rule, or file path.

---

## 1. Architecture Overview

**Unloop** (project directory `scroll_guard/`, Flutter package `name: unloop`, Android `applicationId: "com.example.scroll_guard"`) pairs a **Flutter UI** (`lib/`) with a **Native Kotlin Android background engine** (`android/app/src/main/kotlin/com/example/scroll_guard/`).

- **Flutter UI** manages onboarding permissions, feed rules, guilt-free schedules, strict-mode anti-bypass controls, and the Focus Score dashboard.
- **Native Kotlin Engine** runs an `AccessibilityService` (`ScrollGuardAccessibilityService`) that inspects window changes, scroll events, and browser URL bars in real time; enforces Dual Caps, DM Reel exceptions, and Guilt-Free windows via `BudgetAndWindowEngine`; renders system overlays via `OverlayManager` and the live non-touch-blocking `FloatingReelPillOverlay`; computes daily Focus Scores via `UsageStatsHelper`; and enforces uninstall protection via `ScrollGuardDeviceAdminReceiver`.
- **State Persistence:** Shared configuration and live counters are stored in Android `SharedPreferences` (`"scroll_guard_prefs"`). Flutter mirrors configuration in `LocalPrefs` (`ChangeNotifier` hydrated directly via `NativeBridge.getConfig()` and `NativeBridge.statsStream`) and treats the native `SharedPreferences` store as the authoritative source of truth for enforcement.
- **Communication:**
  - `MethodChannel`: `"com.example.scroll_guard/native"` (bidirectional config, permissions, stats, strict-mode unlock, replacement app launch).
  - `EventChannel`: `"com.example.scroll_guard/events"` (native-to-Flutter live telemetry stream whenever counts, cooldowns, or overlays change).

---

## 2. Project File Structure

```text
scroll_guard/
├── agent.md
├── pubspec.yaml
├── test/
│   └── unloop_test.dart
├── lib/
│   ├── main.dart
│   ├── core/
│   │   ├── bridge/
│   │   │   └── native_bridge.dart
│   │   ├── storage/
│   │   │   └── local_prefs.dart
│   │   ├── theme/
│   │   │   └── unloop_palette.dart
│   │   └── widgets/
│   │       └── brand_app_icon.dart
│   └── features/
│       ├── dashboard/
│       │   └── dashboard_screen.dart
│       ├── rules/
│       │   ├── feed_rules_screen.dart
│       │   └── schedule_window_screen.dart
│       ├── strict_mode/
│       │   └── strict_mode_screen.dart
│       └── onboarding/
│           └── permissions_wizard_screen.dart
└── android/app/src/main/
    ├── AndroidManifest.xml
    ├── res/xml/
    │   ├── accessibility_service_config.xml
    │   └── device_admin_policies.xml
    └── kotlin/com/example/scroll_guard/
        ├── MainActivity.kt
        ├── service/
        │   └── ScrollGuardAccessibilityService.kt
        ├── detectors/
        │   ├── FeedDetector.kt
        │   └── BrowserUrlDetector.kt
        ├── engine/
        │   └── BudgetAndWindowEngine.kt
        ├── overlay/
        │   ├── OverlayManager.kt
        │   └── FloatingReelPillOverlay.kt
        ├── admin/
        │   └── ScrollGuardDeviceAdminReceiver.kt
        └── stats/
            └── UsageStatsHelper.kt
```

---

## 3. MethodChannel & EventChannel Contract

### Channel Names
- `MethodChannel`: `"com.example.scroll_guard/native"`
- `EventChannel`: `"com.example.scroll_guard/events"`

### Methods (`MainActivity.kt` <-> `native_bridge.dart`)

| Method Name | Arguments (`Map<String, Any?>` or none) | Return Type | Notes |
|---|---|---|---|
| `getPermissionsStatus` | none | `Map<String, Boolean>` | Keys: `accessibility`, `overlay`, `usageStats`, `batteryOptimization`, `deviceAdmin` |
| `openPermissionSettings` | `{"type": String}` (`"accessibility"`, `"overlay"`, `"usageStats"`, `"batteryOptimization"`, `"deviceAdmin"`) | `Boolean` | Launches system settings / admin activation intent (`NativeBridge.openAccessibilitySettings()` wraps `type: "accessibility"`) |
| `disableDeviceAdmin` | none | `Boolean` | Removes Device Admin if Strict Mode is OFF or strict unlock session is active; otherwise returns `false` |
| `getConfig` | none | `Map<String, Any?>` | Returns full config map (see Section 4) |
| `updateConfig` | `Map<String, Any?>` (partial or full config keys) | `Boolean` | `NativeBridge.updateConfig` clamps `sessionCap` (`5..30`) and `dailyCap` (`5..300`) before sending; native validates Strict Mode lock before applying limit-loosening changes |
| `getDashboardStats` | none | `Map<String, Any?>` | Returns stats map (see Section 4) |
| `getInstalledReplacementApps` | none | `List<Map<String, String>>` | Items: `{"packageName": String, "appName": String}` |
| `launchReplacementApp` | `{"packageName": String?}` | `Boolean` | Launches passed package or configured `replacementPackage` |
| `setPartnerPin` | `{"pin": String, "currentPin": String?}` | `Boolean` | Sets or clears 4–6 digit Accountability Partner PIN (stored as SHA-256 hash) |
| `verifyPartnerPin` | `{"pin": String}` | `Boolean` | Verifies PIN; on success opens 5-minute `strictUnlockSessionExpiryMs` |
| `requestStrictUnlockWithTimer` | none | `Map<String, Any?>` | Starts or checks waiting timer; returns `{"unlocked": Boolean, "pendingUntilMs": Long, "remainingSeconds": Int}` |
| `unlockStrictWithPhrase` | `{"phrase": String}` | `Boolean` | Checks exact 50-char phrase (`"I choose intentional focus over mindless scrolling"`); opens 5-minute unlock session if no Partner PIN blocks it |
| `getStrictUnlockStatus` | none | `Map<String, Any?>` | Returns `{"isUnlocked": Boolean, "unlockRemainingSeconds": Int, "pendingUntilMs": Long, "pendingRemainingSeconds": Int}` |

### EventChannel Payload (`"com.example.scroll_guard/events"`)
Emits the same `Map<String, Any?>` shape as `getDashboardStats()` whenever session count, daily count, blocked count, cooldown state, or greyscale state changes.

---

## 4. SharedPreferences & Payload Schemas

SharedPreferences file: `"scroll_guard_prefs"` (`MODE_PRIVATE`).

### Config Keys (`getConfig` / `updateConfig`)
- `enabledApps` (`Map<String, Boolean>`):
  - `"com.instagram.android"`: `true` (Instagram Reels)
  - `"com.google.android.youtube"`: `true` (YouTube Shorts)
  - `"com.snapchat.android"`: `true` (Snapchat Spotlight)
  - `"browser_urls"`: `true` (Browser Reels & Shorts URL blocking)
- `sessionCap` (`Int`, default `5`, range `5..30`, minimum enforced threshold `5`)
- `dailyCap` (`Int`, default `20`, range `5..300`, minimum enforced threshold `5`)
- `cooldownMinutes` (`Int`, default `30`, range `5..120`)
- `guiltFreeEnabled` (`Boolean`, default `false`)
- `guiltFreeStartMinutes` (`Int`, default `1200` -> 20:00)
- `guiltFreeEndMinutes` (`Int`, default `1230` -> 20:30)
- `intentionalityPromptEnabled` (`Boolean`, default `true`)
- `greyscaleDimmerEnabled` (`Boolean`, default `true`)
- `replacementPackage` (`String`, default `""`)
- `replacementAppName` (`String`, default `""`)
- `strictModeEnabled` (`Boolean`, default `false`)
- `strictCooldownMinutes` (`Int`, default `15`, range `15..1440`)
- `strictPendingUnlockUntilMs` (`Long`, default `0L`)
- `hasPartnerPin` (`Boolean`, derived from `partnerPinHash.isNotEmpty()`)

Internal-only SharedPreferences keys (not returned directly as raw secrets):
- `partnerPinHash` (`String`, SHA-256 hex)
- `strictUnlockSessionExpiryMs` (`Long`, 5-minute temporary unlock window)

### Dashboard Stats Keys (`getDashboardStats` / EventChannel)
- `focusScore` (`Int`, `0..100`)
- `sessionCount` (`Int`)
- `sessionCap` (`Int`)
- `dailyCount` (`Int`)
- `dailyCap` (`Int`)
- `reelsBlockedToday` (`Int`)
- `timeSavedSeconds` (`Int`)
- `isInCooldown` (`Boolean`)
- `cooldownRemainingSeconds` (`Int`)
- `isDailyLocked` (`Boolean`)
- `isGuiltFreeActive` (`Boolean`)
- `isGreyscaleActive` (`Boolean`)
- `shortVideoMinutesToday` (`Int`)
- `productiveMinutesToday` (`Int`)
- `milestone10Reached` (`Boolean`, `dailyCount >= 10`)
- `milestone20Reached` (`Boolean`, `dailyCount >= 20`)
- `minStopThreshold` (`Int`, `5`)
- `lastUpdatedMs` (`Long`)

---

## 5. Target Packages, View IDs & Heuristics

### Scoped Accessibility Packages (`accessibility_service_config.xml`)
- Core & Social Short-Video Feeds:
  - `com.instagram.android` (Instagram Reels)
  - `com.google.android.youtube` (YouTube Shorts)
  - `com.snapchat.android` (Snapchat Spotlight)
- Browsers:
  - `com.android.chrome`
  - `com.chrome.beta`
  - `com.chrome.dev`
  - `org.mozilla.firefox`
  - `com.sec.android.app.sbrowser`
  - `com.brave.browser`
  - `com.microsoft.emmx`
  - `com.opera.browser`

### Feed Detection Heuristics (`FeedDetector.kt`)
Uses an `event.source` fast-exit path (exiting DM/Home/Explore/Stories scrolls without incrementing), visibility + on-screen bounds checks (`isVisibleToUser` + screen intersection), and a tight `140`-node `quickScanInstagram` / `quickScanGeneric` scan (`MAX_BFS_NODES = 140`) checking `isSelected`, `stateDescription` (`selected`), visible `EditText` exclusions (search bars / DM composers), and horizontal vs. vertical scroll filtering (logging under `UnloopFeed`). Exits short-feed state immediately whenever DMs, Stories, Home, Explore, or any non-Reels screen no longer matches a short-form viewer:
1. **Instagram (`com.instagram.android`)**
   - Requires `rootInActiveWindow != null` (never falls back to `event.source` and never increments when `rootInActiveWindow == null`)
   - Exclusive full-screen Reels viewer IDs (`IG_REEL_VIEWER_IDS`, verified `isVisibleToUser == true` and spanning `>= 75%` root width and `>= 65%` root height): `clips_viewer_view_pager`, `clips_viewer_root`, `clips_viewer_video_layout` (removed `selectedReelsTab`, `ClipsViewer` class-only fallback, `clips_swipe_refresh_container`, and text/description heuristics). When `viewerId != null`, active full-screen Reels takes precedence over background Home (`feed_recycler`, `main_feed`, `row_feed_`) and Explore grid/search nodes or unselected/background `Home`/`Search`/`Profile` tabs underneath pushed Reels (while still excluding DMs, Stories, active comment sheets `comment_list`/`comments_bottom_sheet`, and visible `EditText` inputs; `comment_composer_inner_layout` is NOT excluded because Reels opened from Home/Explore display that inline bar).
   - Stories exclusion (`IG_STORY_PRIMARY_IDS`): `reel_viewer_root`, `reel_viewer_media_container`, `story_viewer_root` (tightened from loose `reel_viewer` / `story_viewer` substrings so Reels creator avatar story rings do not suppress Reels)
   - Explore/Search, Comments & Home exclusions (enforced strictly whenever `viewerId == null`, preventing Home/Explore/DM scrolls from ever counting or showing the pill): `action_bar_search_edit_text`, `search_edit_text`, `search_bar_real_field`, `explore_grid_recycler_view`, `discovery_recycler_view`, `search_results_list`, `feed_recycler`, `main_feed_recycler_view`, `row_feed_photo_profile_name`, `row_feed_button_like`, `row_feed_profile_header`, `comment_list`, `comments_bottom_sheet`, `profile_header`, any visible `EditText` node, or selected `Home` / `Search` / `Search and explore` / `Profile` / `Messages` / `Direct` tabs. When `isReelsUi == false`, `inInstagramReels` immediately resets to `false`, hides `FloatingReelPillOverlay`, and logs `IG_SCROLL ... result=IGNORED(...)` under `UnloopFeed` (`Log.i`).
   - DM context indicators (`IG_DM_PRIMARY_IDS`): `direct_thread_content_root`, `direct_thread_content_below_action_bar`, `direct_thread_header`, `direct_thread_lazy_column_host`, `thread_view_root`, `thread_fragment_container`, `message_thread_container`, `message_list_refresh_container`, `message_list`, `message_composer_bar`, `direct_inbox_recycler_view`, `row_thread_composer_edittext`, or visible DM container IDs (`direct_thread_`, `direct_inbox_`, `thread_view_`, `message_thread_`, `message_list`, `inbox_refreshable`, `row_thread_composer` — avoiding generic `direct_` / `inbox` substrings that match Reels share/inbox icons)
2. **YouTube (`com.google.android.youtube`)**
   - Shorts containers/IDs (excluding Home carousel `reel_recycler`): `reel_watch_player`, `reel_player_page_container`, `shorts_player_container`, `reel_player_underlay`, or view IDs containing `"reel_watch"` / `"shorts_player"`
   - Exclusions: `search_edit_text` and selected `Home` / `Subscriptions` / `You` / `Library` tabs
3. **Snapchat (`com.snapchat.android`)**
   - Spotlight indicators (excluding `opera_` used by Stories and `spotlight_tab` bottom nav button): `spotlight_feed`, `spotlight_player`, `spotlight_opera_view`, `spotlight_video_container`, selected `"Spotlight"` / `"Spotlight tab"` / `"Spotlight feed"` while excluding `Chat` / `Chats` / `Camera` / `Stories` / `Discover` / `Map` / `For You` tabs, `EditText` chat/search inputs, and `chat_input_text_field` / `chat_message_list` / `friends_feed_recycler` / `camera_capture_button` / `discover_feed_recycler` / `snap_map_container`. Counts ONLY on genuine vertical Spotlight scrolls (never on tab switches).

### Browser URL Detection (`BrowserUrlDetector.kt`)
- Known address bar IDs:
  - Chrome/Brave/Edge: `:id/url_bar`
  - Firefox: `:id/mozac_browser_toolbar_url_view`
  - Samsung Internet: `:id/location_bar_edit_text`
  - Opera: `:id/url_field`
- Fallback: inspect `EditText` / `TextView` nodes in the top 22% of screen bounds whose text looks like a domain/URL.
- Blocked URL patterns (lowercase match):
  - `instagram.com/reels`
  - `instagram.com/reel/`
  - `youtube.com/shorts`
  - `m.youtube.com/shorts`

---

## 6. State Machine Rules & Invariants

1. **Midnight Reset:** Stored `lastResetDate` (`yyyy-MM-dd`). On date change: reset `dailyCount = 0`, `sessionCount = 0`, `reelsBlockedToday = 0`, `timeSavedSeconds = 0`, `cooldownUntilMs = 0L`, `isDailyLocked = false`.
2. **Guilt-Free Windows:** Supports both same-day (`start <= end`) and overnight (`start > end`) minute-of-day windows. When active (`guiltFreeEnabled && inWindow`), all feed blocks, DM-swipe blocks, browser URL blocks, intentionality prompts, and greyscale overlays automatically relax.
3. **DM Reel Exception (`FeedDetector.kt` + `BudgetAndWindowEngine.kt`):**
   - If the user enters Instagram Reels from a DM thread (`!selectedTabMatched && (lastIgScreenWasDm || nowMs - lastDmContextMs <= 15_000L)`), `inDmReelException = true` and the initial Reel is allowed (`FeedDecision.ALLOW_DM_INITIAL`). `lastIgScreenWasDm` and `lastDmContextMs` reset whenever Home, Explore, Stories, or another tab is detected.
   - A vertical swipe (`TYPE_VIEW_SCROLLED`) on the Reels pager with a **750ms (`SCROLL_DEBOUNCE_MS`) debounce** + `fromIndex` tracking signals moving to the next video:
     - First swipe out of the DM Reel exits the exception (`inDmReelException = false`).
     - If caps are exceeded / feed lock is active, trigger `performGlobalAction(GLOBAL_ACTION_BACK)` (`1200ms` debounce) to return to DMs without closing Instagram, increment `reelsBlockedToday`, add `35s` to `timeSavedSeconds`, and show Cooldown Overlay.
4. **Dual Caps (Minimum 5 Reels), Milestones & 80% Visual De-stimulation:**
   - Minimum stop threshold: both `sessionCap` (`5..30`) and `dailyCap` (`5..300`) are enforced to be `>= 5` in both Flutter sliders and native Kotlin (`BudgetAndWindowEngine.kt`).
   - Each debounced (`750ms`) feed entry or scroll increments `sessionCount` and `dailyCount`.
   - Live milestone indicators track **10 reels** (`milestone10Reached`) and **20 reels** (`milestone20Reached`) watched today on the Dashboard.
   - When `!isGuiltFreeActive && greyscaleDimmerEnabled` and (`sessionCount >= ceil(sessionCap * 0.8)` OR `dailyCount >= ceil(dailyCap * 0.8)`), display non-touch-blocking (`FLAG_NOT_TOUCHABLE`) greyscale/dimmer overlay.
   - When `sessionCount >= sessionCap` (`>= 5`): set `cooldownUntilMs = now + cooldownMinutes * 60_000L`, trigger `GLOBAL_ACTION_BACK`, and show Cooldown Overlay with Replacement App CTA.
   - When `dailyCount >= dailyCap` (`>= 5`): set `isDailyLocked = true` until midnight, trigger `GLOBAL_ACTION_BACK`, and show Cooldown Overlay.
   - When not in cooldown and user leaves feeds for `>= cooldownMinutes`, `sessionCount` resets to `0`.
5. **Intentionality Prompt (`OverlayManager.kt`):**
   - Shown on foreground entry into `com.instagram.android`, `com.google.android.youtube`, or `com.snapchat.android` outside Guilt-Free windows (rate-limited per app visit: cleared when user leaves the app to launcher/another app or after `15_000ms` gap).
   - 3-second countdown prompt: *"Why are you here?"* with `[Reply to DM / Search]`, `[Watch Lecture / Study]`, and `[Just Bored]`.
   - Tapping `[Just Bored]` adds `180s` to `timeSavedSeconds`, increments `reelsBlockedToday`, dismisses overlay, and calls `GLOBAL_ACTION_HOME`.
6. **Strict Mode Anti-Bypass (`BudgetAndWindowEngine.kt` + `ScrollGuardDeviceAdminReceiver.kt`):**
   - Confirmation phrase (exact 50 characters): `"I choose intentional focus over mindless scrolling"`
   - When `strictModeEnabled == true`:
     - Loosening limits (raising `sessionCap` / `dailyCap`, lowering `cooldownMinutes`, turning off `strictModeEnabled`, disabling a monitored app, or enabling/widening Guilt-Free windows) is rejected natively unless `now < strictUnlockSessionExpiryMs`.
     - If `hasPartnerPin == true`, unlocking requires `verifyPartnerPin(pin)` (or if no PIN is set, either `requestStrictUnlockWithTimer()` completing `strictCooldownMinutes` OR `unlockStrictWithPhrase(phrase)`).
     - `disableDeviceAdmin()` is blocked unless `strictModeEnabled == false` or `now < strictUnlockSessionExpiryMs`.
7. **Focus Score (`UsageStatsHelper.kt`):**
   - Computed in `0..100`: starts at `100`, penalizes excess short-video minutes from `UsageStatsManager` (`-1.5` pts/min above 5 min) and daily reels watched (`-1.5` pts/reel), rewards `reelsBlockedToday` (`+2` pts/block up to `+15`) and productive replacement app usage (`+0.5` pts/min up to `+15`), clamped to `[0, 100]`.

---

## 7. Implementation Notes

- **App Identity:** Flutter package name is `unloop` (`pubspec.yaml` `name: unloop`, UI title `Unloop`, Android `strings.xml` `app_name = Unloop`), while the Android `applicationId` and Kotlin package remain `com.example.scroll_guard` (`minSdk = 26`, `targetSdk = 34`, `compileSdk = 36`, `ndkVersion = 28.2.13676358`, AGP `8.11.1`, Kotlin `2.2.20`, Gradle `8.14`).
- **Foreground Visit Tracking (`ScrollGuardAccessibilityService.kt`):** Because `accessibility_service_config.xml` scopes events strictly to target apps and browsers, fresh app visits for the Intentionality Prompt are detected on package switches or a `15_000ms` (`VISIT_GAP_RESET_MS`) inactivity gap on `TYPE_WINDOW_STATE_CHANGED` or `isNewVisit`.
- **Live Telemetry:** `MainActivity.kt` registers a `SharedPreferences.OnSharedPreferenceChangeListener` on `scroll_guard_prefs` while `EventChannel` is active so counter increments in the `AccessibilityService` immediately stream to the Flutter Dashboard.
- **UI, Brand Icons & Warning Card:** Warm Editorial analog-print palette (`#FBF6F5` / `#F6F2EA` canvas, `#FFFFFF` cards, `#221A1A` cocoa-espresso ink, `#E85A4F` / `#FF5353` coral, `#14B8A6` moss, `#F5A524` amber) with `FontFeature.tabularFigures()`, `4.8s` breathing ring animation, custom-painted brand icons ([brand_app_icon.dart](lib/core/widgets/brand_app_icon.dart) for Instagram, YouTube, Snapchat, and Browser Globe), matched Warm Blush/White `"Why are you here?"` and Cooldown overlays in `OverlayManager.kt`, live **Reels watched today** counter, interactive `5 min floor` / `10 reels` / `20 reels` milestone track, **Payment Safe Mode** (`Pause for Payment` -> `NativeBridge.openAccessibilitySettings()`), and `Timer` / `Feeds` / `Schedule` / `Strict` tabs (`AnimatedSwitcher` fade transitions).
- **Floating Reel Counter Pill (`FloatingReelPillOverlay.kt`):** Uses `WindowManager` (`TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_IN_SCREEN`) positioned top-center below the status bar (`statusBarHeight + 8dp`), gated by `canDrawOverlays()` with `UnloopPill` diagnostic logs and synchronous main-thread attach/remove (`runOnMain`). Styled with `#FBF6F5` surface, `#221A1A` `tnum` digits, and dynamic status dot/milestone tint (`#14B8A6` early, `#F5A524` at 10+/20+ milestones, `#E85A4F` at `>= 80%` or cap). Managed in `ScrollGuardAccessibilityService`, which keeps the pill continuously visible during mid-swipe view recycling (retaining active state on transient `null` roots without incrementing), drops stale `TYPE_WINDOW_CONTENT_CHANGED` events (`> 350ms`), throttles content scans (`320ms`) while keeping state changes and scrolls instant, and hides immediately on DMs/Home/Explore/Stories/Comments, app switch, `onInterrupt()`, `onUnbind()`, `onDestroy()`, or `250ms` foreground watchdog (`pillWatchdogRunnable`).
- **Scroll Filtering (`FeedDetector.kt`):** `isNonFeedScrollSource()` ignores `TYPE_VIEW_SCROLLED` events originating from comment, caption, description, reply, or bottom-sheet nodes so comments/captions do not double-count.
- **Widget & Contract Tests (`test/unloop_test.dart`):** Verifies 50-char strict phrase, min-5 cap clamping across `ScrollGuardConfig.fromMap` and `NativeBridge.updateConfig`, `openAccessibilitySettings()`, warm editorial Dashboard counter/milestones, narrowed Feed Scope + Payment Pause card, Caps & Rhythm stepper/sliders, and Strict Mode lock/checklist flow.
