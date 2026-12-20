# SIPster M3E Design & UI Specification

Source of truth distilled from `designs/sipster_m3e_design_system.md` and the canonical screen markups in `designs/sipster_m3e_*/code.html`.
Dial: ENERGY 2 / RHYTHM 2 / MOTION 1

## 1. Visual Design System
- **Theme:** Material 3 Expressive (M3E), dark-first (`#0D0E12` surface) with full light mode token parity (`#FAF9FE` surface). Zero drop shadows; depth via tonal surface stepping (`surface` -> `surfaceContainerLow` -> `surfaceContainer` -> `surfaceContainerHigh` -> `surfaceContainerHighest`).
- **Colors (Dark):**
  - `primary`: `#B6C6ED`, `onPrimary`: `#304060`, `primaryContainer`: `#425274`, `onPrimaryContainer`: `#D9E3FF`
  - `secondary`: `#BFC6DC`, `onSecondary`: `#384052`, `secondaryContainer`: `#333B4D`, `onSecondaryContainer`: `#B7BFD5`
  - `tertiary`: `#EFDFFF`, `onTertiary`: `#5C4C75`, `tertiaryContainer`: `#E4CEFF`, `onTertiaryContainer`: `#54436B`
  - `error`: `#FA746F`, `onError`: `#490006`, `errorContainer`: `#871F21`, `onErrorContainer`: `#FF9993`
  - `background` / `surface`: `#0D0E12`, `onSurface`: `#E3E5F0`, `onSurfaceVariant`: `#A8ABB5`
  - `surfaceContainerLowest`: `#000000`, `surfaceContainerLow`: `#111318`, `surfaceContainer`: `#171A1F`, `surfaceContainerHigh`: `#1D2026`, `surfaceContainerHighest`: `#23262D`
  - `outline`: `#72757E`, `outlineVariant`: `#454850`
- **Typography:** Tabular numeric alignment (`tnum`) on all figures, timers, rates, and balances. Monospace (`Roboto Mono` / system mono) for SIP status codes, Caller IDs, transport tags, and call metadata.
- **Shapes:** `xs = 8.dp`, `sm = 12.dp`, `md = 16.dp`, `lg = 24.dp`, `xl = 28.dp`, `full = 9999.dp` (pill). Dialpad keys are `28.dp` squircles that tighten on press.
- **Spacing:** `4.dp` base grid (`gutterXs = 4`, `gutterSm = 8`, `gutterMd = 12`, `gutterLg = 16`, `gutterXl = 24`, `pageMargin = 16`).

## 2. Navigation & Screens

### Mobile (`< 600.dp`)
- **Top App Bar:** `"SIPster"` + live SIP status dot + balance (`৳8.26`) + Settings circular icon button (`40.dp`).
- **Bottom Navigation Bar:** 3 tabs (`Recents`, `Keypad`, `Stats`) with `64x32dp` pill active indicator (`secondaryContainer`).
- **Recents (`sipster_m3e_recents`):** `"TODAY"` header + count, grouped list (`8.dp` radius items, `4.dp` gap) with monogram circle, title + `(count)`, direction icon + `"Outgoing/Incoming/Missed · number"`, and trailing `40.dp` call button.
- **Keypad (`sipster_m3e_keypad`):** Bottom-anchored dialed display card (`surfaceContainerLow`, `"SIP · account (transport)"`, large number, backspace button) + 3x4 squircle keypad (`1-9`, `*`, `0/+`, `#`) + action row (`keyboard` URI input toggle | `80x64dp` primary `call` FAB).
- **Stats (`sipster_m3e_stats`):** Outgoing call time hero card (`Outgoing`, `Avg call`, `Recordings` tiles), `OUTGOING BY NUMBER` card with proportional bars, `RECORDINGS` card, `AMARIP ACCOUNT` card (`balance`, `Prepaid · Active`, mono summary, `TODAY ON SERVER` 4-tile grid `Calls`, `Duration`, `ASR`, `ACD`), and `SERVER CDRS` list.
- **Settings (`sipster_m3e_settings`):** Back button + `"Settings"` top bar; grouped cards for `ACCOUNTS` (account row + `Edit` pill + `Add account`), `CALLING & AUDIO` (`Call audio`, `Echo & noise cancellation`, `Auto-record calls`, `Receive incoming calls`), `NETWORK & SYSTEM` (`Re-register`, `Version`, `App update`, `Auto-download updates`), `NOTIFICATIONS` (`Show status notification`), and `BACKUP & RESTORE` (`Export SIP configuration`).
- **Active Call (`sipster_m3e_active_call`):** Top bar (`expand_more` minimize + lock + `"account · transport · codec"`), centered `112.dp` avatar, name, number, timer + rate/hold status, 3x2 control grid (`Mute`, `Keypad`, `Speaker`, `Hold`, `Record`, `Audio` — active toggles become `CircleShape` + `primary`), and `End call` error pill.
- **Incoming Call (`sipster_m3e_incoming_call`):** Top `"Incoming SIP · account (transport)"`, `128.dp` ringed avatar, name, number, `"Ringing…"`, `Silence` + `Message` chips, 2-column `Decline` (error) and `Answer` (primary) pills.

### Desktop (`>= 600.dp`)
- **NavigationRail (`96.dp`):** Brand call squircle, `Calls` & `Stats` nav items, bottom `Settings` button.
- **Top App Bar:** `"SIPster"` (or `"Settings"`) + status dot | mono `"account · transport"` + balance.
- **Calling Hub (`sipster_m3e_desktop_calling_hub`):** 7:5 two-pane workspace: Recents list on left, Companion Dialpad Card on right with full-width `"Call number"` pill button.
- **Desktop Stats (`sipster_m3e_desktop_stats`):** Top 7:5 (`Outgoing call time` | `Amarip account`), bottom 5:7 (`Outgoing by number` | `Server CDRs`).
- **Desktop Settings (`sipster_m3e_desktop_settings`):** 6:6 two-column layout.
- **Desktop Active Call (`sipster_m3e_desktop_active_call`):** 7:5 two-pane stage: Caller hero + 3x2 controls (`Mute`, `Speaker`, `Hold`, `Record`, `Transfer`, `Audio`) + `End call` on left; In-call DTMF keypad on right.
- **Desktop Incoming Call (`sipster_m3e_desktop_incoming_call`):** Centered card inside the desktop shell.
