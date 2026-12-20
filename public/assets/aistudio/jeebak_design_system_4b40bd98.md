---
name: "JEEBAK | جيبك — Fintech Design System"
description: "Arabic-first RTL & bilingual personal and small-business debt, credit-limit, and money-planning fintech design system."
---

## Overview

**JEEBAK | جيبك** is a premium personal and small-business financial management application built around a clear promise: *know what you owe, what others owe you, and how to manage your money intelligently*.

- **Brand Personality:** Trustworthy, composed, financially sharp, and effortless. It feels like an established international private-banking and ledger product tailored natively for Arabic-speaking users.
- **Design Style:** **Modern Tonal Fintech** — crisp **Royal Indigo** authority paired with **Cool Mist** surfaces, **Emerald** positive receivables (*مستحق لي*), **Crimson** payables (*مستحق عليّ*), and **Saffron Gold** strategic accents. Hierarchy relies on tonal surface-container steps and generous whitespace rather than heavy drop shadows or decorative gradients.
- **Directionality:** Arabic-first (`dir="rtl"`, `lang="ar"`) with full structural mirroring support for English (`dir="ltr"`, `lang="en"`). All numbers use `tabular-nums` and explicit currency labels (e.g., `ر.س` / `SAR`).

## Colors

The palette anchors on **Royal Indigo** (`#1E3A8A`) for institutional trust, **Deep Teal** (`#0F766E`) for planning and savings clarity, and **Saffron Gold** (`#D97706`) for high-priority highlights and quick actions. Financial direction is never communicated by color alone—every positive (*لك*) and negative (*عليك*) balance pairs color with directional icons and explicit Arabic labels.

```yaml
colors:
  accent: "#D97706"
  brand-indigo: "#1E3A8A"
  brand-teal: "#0F766E"
  light:
    primary: "#00236F"
    on-primary: "#FFFFFF"
    primary-container: "#1E3A8A"
    on-primary-container: "#90A8FF"
    secondary: "#006A63"
    on-secondary: "#FFFFFF"
    secondary-container: "#99EFE5"
    on-secondary-container: "#006F67"
    tertiary: "#442100"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#653400"
    on-tertiary-container: "#FC922B"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD5"
    on-error-container: "#930009"
    background: "#F8F9FF"
    on-background: "#0B1C30"
    surface: "#F8F9FF"
    surface-dim: "#CBDBF5"
    surface-bright: "#F8F9FF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#EFF4FF"
    surface-container: "#E5EEFF"
    surface-container-high: "#DCE9FF"
    surface-container-highest: "#D3E4FE"
    on-surface: "#0B1C30"
    surface-variant: "#E1E1EF"
    on-surface-variant: "#444651"
    outline: "#757682"
    outline-variant: "#C5C5D3"
    inverse-surface: "#213145"
    inverse-on-surface: "#EAF1FF"
    inverse-primary: "#B6C4FF"
    success: "#006C4E"
    on-success: "#FFFFFF"
    success-container: "#86F8C9"
    on-success-container: "#002115"
    warning: "#9B4500"
    on-warning: "#FFFFFF"
    warning-container: "#FFDBCA"
    on-warning-container: "#331200"
    info: "#2151DA"
    on-info: "#FFFFFF"
    info-container: "#DCE1FF"
    on-info-container: "#001551"
  dark:
    primary: "#B6C4FF"
    on-primary: "#05297A"
    primary-container: "#1E3A8A"
    on-primary-container: "#90A8FF"
    secondary: "#80D5CB"
    on-secondary: "#003733"
    secondary-container: "#007068"
    on-secondary-container: "#9AF0E5"
    tertiary: "#FFB77D"
    on-tertiary: "#4D2600"
    tertiary-container: "#653400"
    on-tertiary-container: "#FC922B"
    error: "#FFB4AB"
    on-error: "#690004"
    error-container: "#930009"
    on-error-container: "#FFDAD5"
    background: "#031427"
    on-background: "#D3E4FE"
    surface: "#031427"
    surface-dim: "#031427"
    surface-bright: "#2A3A4F"
    surface-container-lowest: "#000F21"
    surface-container-low: "#0B1C30"
    surface-container: "#102034"
    surface-container-high: "#1B2B3F"
    surface-container-highest: "#26364A"
    on-surface: "#D3E4FE"
    surface-variant: "#444651"
    on-surface-variant: "#C5C5D3"
    outline: "#8F909D"
    outline-variant: "#444651"
    inverse-surface: "#D3E4FE"
    inverse-on-surface: "#213145"
    inverse-primary: "#4059AA"
    success: "#69DBAE"
    on-success: "#003827"
    success-container: "#00513A"
    on-success-container: "#86F8C9"
    warning: "#FFB68E"
    on-warning: "#532200"
    warning-container: "#763300"
    on-warning-container: "#FFDBCA"
    info: "#B7C4FF"
    on-info: "#002682"
    info-container: "#0039B5"
    on-info-container: "#DCE1FF"
```

## Typography

**Cairo** provides geometric clarity and authority for display figures and screen headings across both Arabic and Latin scripts. **Tajawal** serves as the high-legibility body and UI workhorse with open counters suited to dense transaction lists. **JetBrains Mono** renders reference codes, account statement IDs, and tabular financial figures. Every level above `32px` defines a `-mobile` counterpart for Android (`390px`) viewports.

```yaml
typography:
  display-lg:
    fontFamily: "Cairo"
    fontSize: 40px
    fontWeight: 700
    lineHeight: 48px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Cairo"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 40px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Cairo"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 36px
    letterSpacing: 0px
  headline-md:
    fontFamily: "Cairo"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 30px
    letterSpacing: 0px
  headline-sm:
    fontFamily: "Cairo"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 26px
    letterSpacing: 0px
  title-md:
    fontFamily: "Tajawal"
    fontSize: 16px
    fontWeight: 700
    lineHeight: 24px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Tajawal"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Tajawal"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Tajawal"
    fontSize: 14px
    fontWeight: 700
    lineHeight: 20px
    letterSpacing: 0px
  label-md:
    fontFamily: "Tajawal"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
  label-sm:
    fontFamily: "Tajawal"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0px
  mono-md:
    fontFamily: "JetBrains Mono"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
```

## Layout & Spacing

Designed for Android mobile (`390x884`) with a **Fluid Single-Column Grid** (`16px` horizontal page margins, `16px` section rhythm, `12px` card-internal gaps) and safe-area clearance (`24px` top status clearance, `88px` bottom clearance above the 5-tab navigation dock). All spacing tokens step on a strict `4px` / `8px` grid.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 24px
  page-margin: 16px
```

## Elevation & Depth

Hierarchy is achieved through **Tonal Surface Layering** (`surface` → `surface-container-lowest` → `surface-container-low` → `surface-container`) paired with subtle `1px` `outline-variant` hairline borders on interactive cards and inputs. Drop shadows and `backdrop-blur` glassmorphism are strictly omitted so financial figures remain razor-sharp.

## Shapes

Cards use a soft, composed **16px** (`lg`) corner radius, nested inner tiles step down to **12px** (`md`), inputs and filter chips use **8px** (`DEFAULT`), and status badges or primary pill actions use **9999px** (`full`).

```yaml
rounded:
  sm: 4px
  DEFAULT: 8px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is crisp, purposeful, and never decorative. Interactive state transitions resolve in `100ms`, while bottom sheets and contextual panels enter in `220ms` with a decelerating curve. Honours `prefers-reduced-motion` and animates only `transform`, `opacity`, and color.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone of Voice:** Clear, reassuring, and financially precise in natural modern Arabic (e.g., *صافي موقفك المالي*, *مستحق لك*, *مستحق عليك*, *تسجيل دفعة*). Avoids slang, bureaucratic accounting jargon, and marketing hype.
- **Button & Action Labels:** Verb-led outcomes (`تسجيل دين جديد`, `تأكيد السداد`, `إصدار كشف حساب`), never vague labels like `حسناً` or `إرسال`.
- **Financial Clarity:** Every monetary amount displays its currency (`ر.س`) with `tabular-nums`, explicit directional badge (`لك` / `عليك`), and clear distinction between a recorded payment (*دفعة مسجلة*) and a payment promise (*وعد بالسداد*).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **List** → `@components/list.html` — `list-single`, `list-two-line`, `list-leading-icon`, `list-trailing-action`, `list-interactive`, `list-interactive-2`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`

## Do's and Don'ts

- **Do:** Set `dir="rtl"` and `lang="ar"` on all Arabic screens; pair every color indicator with an icon and text label; use `tabular-nums` on all monetary figures.
- **Don't:** Never use `backdrop-blur`, glassmorphism, blue-purple gradients, heavy drop shadows, or generic wallet/coin/dollar/AI-brain icons. Never use `Roboto`, `Inter`, or `IBM Plex`. Never mix currencies without an explicit conversion note.
