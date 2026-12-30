---
name: "Sonivo — Immersive Audio"
description: "Spotify-inspired dark-first audio streaming design system for Sonivo: Sound Without Limits, pairing #121212 charcoal surfaces and #1ED760 green accents with Inter and Noto Sans Devanagari."
---

## Overview

**Sonivo** (`sonivo`, package `com.sonivo.audio`, category: Music & Audio) is an independent, multi-source native Android audio streaming application. **Tagline:** *Sound Without Limits*.

Sonivo adopts a Spotify-inspired layout hierarchy, component proportions, artwork presentation, compact track rows, circular playback controls, and three-tab navigation (`Home`, `Search`, `Your Library`). Its initial content provider is **Osho World** (`oshoworld.com`), while the underlying domain models (`Artist`, `Album`, `Series`, `Track`, `Playlist`, `QueueItem`) are provider-independent to support future authorized audio sources (such as YouTube Music, local MP3/audio files, podcasts, audiobooks, and internet radio) without exposing unimplemented integrations in the UI.

The system is dark-first (`#121212` main background, `#000000` deep background, `#181818` secondary surface, `#242424` elevated surface) with vibrant green (`#1ED760`) reserved for selected filter pills, active track highlights, download indicators, and primary Play buttons on album/series headers. On the full-screen Now Playing player, the Play/Pause button is a large white circle (`#FFFFFF`) with a dark icon (`#000000`), matching Spotify's mobile player.

### Brand & Logo Specifications
- **Application Name:** `Sonivo` (lowercase wordmark: `sonivo`, header badge initial: `S`).
- **Symbol:** Minimalist `#1ED760` sound-wave S-curve pulse on `#121212` dark charcoal (`images/sonivo_icon.jpg`), designed for Android adaptive icon safe zones and monochrome themed icons (`ic_launcher_monochrome`). No religious symbols or third-party logos.
- **Content Attribution:** All Osho discourse titles, Hindi/English series metadata, and `oshoworld.com` catalog attributions remain intact as content-source metadata.

### Do's and Don'ts
- **Do** use `#121212` main backgrounds, `#181818` / `#242424` tonal surfaces, and artwork-derived dynamic top gradients.
- **Do** use `#1ED760` green for selected filter chips, active playing track titles, download checkmarks, and primary circular Play buttons on detail headers.
- **Do** keep track rows compact and borderless, without individual bordered cards around every track or album.
- **Do** support long Hindi (`Noto Sans Devanagari`) and English (`Inter`) discourse titles gracefully.
- **Do** maintain minimum 48dp (`48px`) interactive touch targets on all playback controls, track rows, and navigation items.
- **Don't** use warm gold, ivory, traditional religious motifs, meditation statistics, welcome banners, or glassmorphism.

## Colors

Spotify-inspired dark charcoal and true black palette with `#1ED760` / `#1DB954` green accents. Light theme reference variants use crisp `#FFFFFF` / `#F5F5F5` surfaces with `#1DB954` accessible green.

```yaml
colors:
  error: "#EF5350"
  on-error: "#000000"
  success: "#1ED760"
  on-success: "#000000"
  dark:
    background: "#121212"
    on-background: "#FFFFFF"
    deep-bg: "#000000"
    secondary-bg: "#181818"
    surface: "#181818"
    on-surface: "#FFFFFF"
    elevated: "#242424"
    on-elevated: "#FFFFFF"
    selected: "#303030"
    primary: "#1ED760"
    on-primary: "#000000"
    primary-pressed: "#1DB954"
    text-primary: "#FFFFFF"
    text-secondary: "#B3B3B3"
    text-muted: "#727272"
    divider: "#282828"
  light:
    background: "#FFFFFF"
    on-background: "#121212"
    deep-bg: "#F5F5F5"
    secondary-bg: "#F5F5F5"
    surface: "#F5F5F5"
    on-surface: "#121212"
    elevated: "#EAEAEA"
    on-elevated: "#121212"
    selected: "#E0E0E0"
    primary: "#14833B"
    on-primary: "#FFFFFF"
    primary-pressed: "#116E32"
    text-primary: "#121212"
    text-secondary: "#5E5E5E"
    text-muted: "#6E6E6E"
    divider: "#E5E5E5"
```

## Typography

English UI copy uses **Inter**; Hindi and Devanagari discourse titles use **Noto Sans Devanagari**. Durations and timestamps use `tabular-nums`.

```yaml
typography:
  display-lg:
    fontFamily: "Inter"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 38px
    letterSpacing: -0.5px
  headline-lg:
    fontFamily: "Inter"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: -0.3px
  headline-md:
    fontFamily: "Inter"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.2px
  title-lg:
    fontFamily: "Inter"
    fontSize: 18px
    fontWeight: 700
    lineHeight: 24px
    letterSpacing: -0.1px
  title-md:
    fontFamily: "Inter"
    fontSize: 16px
    fontWeight: 500
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  label-sm:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.1px
  hindi-display:
    fontFamily: "Noto Sans Devanagari"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 36px
    letterSpacing: 0px
  hindi-title:
    fontFamily: "Noto Sans Devanagari"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 26px
    letterSpacing: 0px
  hindi-body:
    fontFamily: "Noto Sans Devanagari"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
```

## Layout & Spacing

4dp (`4px`) spacing grid for a `393 × 852 dp` Android viewport with `16px` horizontal screen padding, `24px` section spacing, and `48px` minimum touch targets.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-12: 12px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  touch-min: 48px
```

## Elevation & Depth

Flat tonal layering (`#000000` → `#121212` → `#181818` → `#242424` → `#303030`) with artwork-derived radial/linear top gradients on Home, Album Detail, and Now Playing, and a subtle dark gradient behind the 3-tab bottom navigation.

## Shapes

Square album artwork with subtle `4px`–`8px` corner rounding (`4px` in compact rows/mini player, `8px` on large player artwork), pill-shaped filter chips (`9999px`), circular Play buttons (`9999px`), and subtle rounded top corners (`16px`) on bottom sheets.

```yaml
rounded:
  art-sm: 4px
  DEFAULT: 6px
  art-lg: 8px
  sheet: 16px
  full: 9999px
```

## Motion & Micro-interaction

Snappy, responsive Spotify-style transitions without decorative loops.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  sheet-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  player-expand:
    duration: 260ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

- **Tone:** Direct, modern, music-streaming native.
- **Navigation:** Exactly three destinations: `Home`, `Search`, `Your Library`.
- **Terminology:** `Liked Audio`, `Series`, `Episodes`, `Albums`, `Playlists`, `Queue`, `Up Next`.
- **Durations:** `MM:SS` or `H:MM:SS` with `tabular-nums`.

## Components

- `components/button.html` — Primary green Play/Confirm buttons, white circular Now Playing Play/Pause button, icon actions.
- `components/chip.html` — Pill-shaped filter chips (`All`, `Hindi`, `English`, `Music`, `Meditation`) with `#1ED760` active state.
- `components/card.html` — Borderless square album cards and 2-column compact quick-access grid tiles.
- `components/list.html` — Compact Spotify-style track rows with active green highlight and 3-dot menu.

## Screen Inventory & Navigation Map

- **Primary Screens (`@001`–`@040`, 8×5 grid, `393×884` mobile):** `@001 — Sonivo Splash Screen` through `@040 — About Sonivo`.
- **Supporting States (`@S01`–`@S18`, 3×6 grid):** Loading skeletons, empty states, offline/error states, download/playlist feedback, `@S12 — Android Media Notification`, `@S13 — Lock-Screen Player`, `@S14`/`@S15` widgets, `@S16 — Landscape Player`, `@S17 — Android Auto Media Browser`, `@S18 — First Launch Without Internet`.
- **Component Sheets (`@DS01`–`@DS06`, 2×3 grid)** & **Light Theme Reference Variants (`@L002`, `@L007`, `@L012`, `@L016`, `@L026`, `@L035`, 1×6 grid)**.
- **Bottom Navigation:** Exactly 3 destinations (`Home` → `@002`, `Search` → `@007`, `Your Library` → `@026`) on browsing screens (`002`–`015`, `018`, `020`, `026`–`029`, `033`).

## Multi-Source Android Architecture (Kotlin, Jetpack Compose, Media3)

- **Package & Target:** `com.sonivo.audio`, Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer (`MediaSessionService`).
- **Provider-Independent Domain Models:** `AudioSource`, `Artist`, `Album`, `Series`, `Track`, `Playlist`, `QueueItem`, `DownloadState`.
- **Initial Provider:** `OshoWorldProvider` (`oshoworld.com`) supplies discourse series, music albums, and permitted streaming URLs with original attribution preserved.
- **Future Providers:** Architecture supports pluggable authorized adapters (YouTube Music, local MP3/audio, podcasts, audiobooks, internet radio) without exposing unimplemented sources in the UI.

