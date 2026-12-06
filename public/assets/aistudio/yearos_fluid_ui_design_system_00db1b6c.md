---
name: "YearOS Fluid UI"
description: "An editorial, calm, and intentional native Android personal operating system design system pairing Crystal Glass light mode and Obsidian Glass dark mode with Manrope typography."
---

## Overview

YearOS Fluid UI is the visual and interaction language for **YearOS — Design Your Life. Own Your Year.** It bridges modern editorial clarity with selective Liquid Glass surfaces and native Android Material 3 ergonomics. Rather than feeling like a generic SaaS dashboard or a gamified habit tracker, YearOS feels like a bespoke personal instrument: calm, intelligent, tactile, and timeless.

- **Brand Personality:** Calm, intentional, editorial, and grounded.
- **Target Audience:** Thoughtful individuals turning yearly ambitions into daily rhythms.
- **Design Style:** A deliberate synthesis of **Minimalism** (generous whitespace, sharp typographic hierarchy, opaque high-contrast reading surfaces) and **Selective Glassmorphism** (frosted floating navigation, soft background diffusion, and subtle edge reflections reserved strictly for floating chrome and overlays).
- **Theme Polarity:** Dual-mode by design — **Crystal Glass** (warm off-white `#F5F7F2` light mode) as the primary daytime experience, paired with **Obsidian Glass** (`#101210` deep charcoal-green dark mode) for evening reflection and low-light focus.

## Colors

YearOS uses a botanical, organic neutral foundation anchored by an electric lime accent (`#C8F76B`) and a deep forest green (`#2D4F12`) for accessible small text and interactive controls.

- **Crystal Glass (Light Mode):** Warm off-white background (`#F5F7F2`), crisp white opaque content surfaces (`#FFFFFF`), soft sage green containers (`#DCE9CF`), deep charcoal-green ink (`#171C16`), and muted sage secondary text (`#6B7568`).
- **Obsidian Glass (Dark Mode):** Deep organic charcoal background (`#101210`), smoky elevated surface (`#1E211E`), warm alabaster text (`#F4F5EF`), and muted sage-gray secondary text (`#90978C`), punctuated by controlled electric lime (`#C8F76B`) without neon glow.
- **Contrast Rule:** Electric lime (`#C8F76B`) is paired exclusively with dark ink (`#171C16` or `#101210`) for text and icons. On light surfaces, small text links, active icons, and interactive labels use `light-primary` (`#2D4F12`) to guarantee WCAG AA contrast.

```yaml
colors:
  lime-accent: "#C8F76B"
  soft-green: "#DCE9CF"
  forest-green: "#2D4F12"
  success: "#2D6A2E"
  warning: "#9A6700"
  light:
    primary: "#2D4F12"
    on-primary: "#FFFFFF"
    primary-container: "#C8F76B"
    on-primary-container: "#171C16"
    secondary: "#4A6800"
    on-secondary: "#FFFFFF"
    secondary-container: "#DCE9CF"
    on-secondary-container: "#171C16"
    background: "#F5F7F2"
    on-background: "#171C16"
    surface: "#FFFFFF"
    on-surface: "#171C16"
    surface-container-low: "#EDF1E8"
    surface-container: "#DCE9CF"
    surface-container-high: "#D1DFC3"
    on-surface-variant: "#636D60"
    outline: "#6B7568"
    outline-variant: "#D6DED0"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
  dark:
    primary: "#C8F76B"
    on-primary: "#101210"
    primary-container: "#2C4312"
    on-primary-container: "#C8F76B"
    secondary: "#A8D54E"
    on-secondary: "#101210"
    secondary-container: "#252A24"
    on-secondary-container: "#DCE9CF"
    background: "#101210"
    on-background: "#F4F5EF"
    surface: "#1E211E"
    on-surface: "#F4F5EF"
    surface-container-low: "#171A17"
    surface-container: "#1E211E"
    surface-container-high: "#272B27"
    on-surface-variant: "#90978C"
    outline: "#90978C"
    outline-variant: "#2E332D"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
```

## Typography

YearOS uses **Manrope** across the entire hierarchy, leveraging its geometric warmth, crisp open counters, and expressive weight range (400–800) with `tabular-nums` for dates, streaks, timers, and progress percentages. **JetBrains Mono** is reserved for precision timestamps, focus timer readouts, and pixel-grid coordinates where monospaced alignment matters.

Every display and headline level larger than `32px` includes a `-mobile` counterpart (`<= 32px`) for compact Android viewports.

```yaml
typography:
  display-lg:
    fontFamily: "Manrope"
    fontSize: 48px
    fontWeight: 700
    lineHeight: 54px
    letterSpacing: -1.5px
  display-lg-mobile:
    fontFamily: "Manrope"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 38px
    letterSpacing: -0.75px
  display-md:
    fontFamily: "Manrope"
    fontSize: 36px
    fontWeight: 600
    lineHeight: 42px
    letterSpacing: -0.75px
  display-md-mobile:
    fontFamily: "Manrope"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.5px
  headline-lg:
    fontFamily: "Manrope"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.5px
  headline-md:
    fontFamily: "Manrope"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.25px
  title-lg:
    fontFamily: "Manrope"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.15px
  title-md:
    fontFamily: "Manrope"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Manrope"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Manrope"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Manrope"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Manrope"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.3px
  label-sm:
    fontFamily: "Manrope"
    fontSize: 11px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.4px
  mono-lg:
    fontFamily: "JetBrains Mono"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0px
```

## Layout & Spacing

YearOS follows an **8-point spacing grid** (with a `4px` micro-step) designed for native Android edge-to-edge layouts (`390px` base mobile viewport). Content respects Android status bar safe areas at the top and reserves generous bottom clearance (`104px`) so scrollable content passes cleanly behind the floating Liquid Glass bottom navigation bar.

- **Varied Screen Compositions:** Never repeat identical rounded card grids across screens. Use editorial headers with hairline dividers on Today, a dense 365/366-cell matrix on Year in Pixels, milestone-linked list rows on Goals, a crisp checklist rhythm on Habits, a vertical hour-by-hour timeline on Daily Planner, and a centered, distraction-free typographic composition on Deep Focus.
- **Touch Targets:** All interactive controls, habit checkboxes, and navigation destinations maintain a minimum `48dp` (`48px`) hit area.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  xl: 32px
  2xl: 48px
  page-margin: 20px
  nav-clearance: 104px
```

## Elevation & Depth

YearOS uses **selective elevation**—combining crisp, opaque content surfaces with restrained Liquid Glass strictly for floating navigation and contextual overlays.

- **Opaque Content Surfaces:** Primary reading, journaling, and planning surfaces use solid `light-surface` (`#FFFFFF`) or `dark-surface` (`#1E211E`) with `1px` low-contrast hairlines (`light-outline-variant` / `dark-outline-variant`) and subtle, natural layered shadows.
- **Selective Liquid Glass:** Reserved for the floating 5-destination bottom navigation bar and floating action pills. Styled with semi-translucent surface fill (`rgba(255, 255, 255, 0.78)` in light mode, `rgba(30, 33, 30, 0.78)` in dark mode), `backdrop-filter: blur(20px)`, and a `1px` top/outer specular edge highlight (`rgba(255, 255, 255, 0.65)` light / `rgba(255, 255, 255, 0.10)` dark).
- **Performance Fallback:** On lower-performance Android devices, Liquid Glass falls back cleanly to a `95%` opaque surface with a subtle `1px` border and ambient shadow.

## Shapes

Shapes are intentional and restrained—avoiding excessive pill-shaped containers or uniform bubbly radii.

- **Editorial Cards & Containers:** `16px` (`lg`) or `20px` (`xl`) for primary containers, `12px` (`md`) for nested items and inputs, and `8px` (`DEFAULT`) for compact badges, pixel cells, and timeline blocks.
- **Interactive Pills:** Reserved strictly for the floating bottom navigation capsule, primary filter chips, and compact primary CTAs (`full`).

```yaml
rounded:
  xs: 4px
  DEFAULT: 8px
  md: 12px
  lg: 16px
  xl: 20px
  2xl: 28px
  full: 9999px
```

## Motion & Micro-interaction

Motion in YearOS is spring-driven, purposeful, and physically grounded. Animations clarify spatial relationships and confirm completion without ever delaying interaction.

- **Spring Navigation:** Switching between Today, Goals, Year, Insights, and You slides the active capsule indicator smoothly using an underdamped spring curve.
- **Habit Completion:** Checking off a habit triggers a crisp scale-and-check transition (`160ms`) paired with subtle haptic confirmation.
- **Reduced Motion:** All transitions respect `prefers-reduced-motion` by collapsing spatial translations to instant opacity crossfades.

```yaml
motion:
  state-change:
    duration: 140ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  habit-complete:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.34, 1.56, 0.64, 1)
  surface-enter:
    duration: 280ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 180ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

YearOS speaks like a thoughtful, calm chief of staff—never a hyperactive coach or a punitive streak counter.

- **Tone:** Grounded, warm, direct, and encouraging without clichés. Never shame users for missed days or broken streaks.
- **Capitalization:** Sentence case for greetings, section headers, buttons, and labels. Title case only for proper nouns (e.g., *YearOS*, *Crystal Glass*).
- **Action Labels:** Clear verb-first phrases (`Start focus`, `Add priority`, `Log reflection`, `Review quarter`) rather than generic `Submit` or `OK`.
- **Numbers & Dates:** Always use `tabular-nums` for percentages, year day counts (`Day 340 of 365`), streak counts, and focus timers (`25:00`). Dates use clean American English editorial formatting (`Sun, Dec 6`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Checkbox** → `@components/checkbox.html` — `checkbox-standard`, `checkbox-group`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
