# Chaty design system

This document describes the design system the Kotlin app ships. It replaces a Flutter-era document that
described a different app: its token names (`ChatyColorTokens`, `radiusSm`, `brandPrimary`) exist
nowhere in this tree, and its palette was teal, which the app no longer uses.

## 1. Identity

The default identity is **Ink and Mint**: warm off-white paper in light, near-black ink in dark, one
deep forest accent, pale mint bubbles. It replaced a default that was another product's palette hex for
hex (accent `008069`, outgoing bubble `D9FDD3`, text `111B21`).

| | Light (`warm_neutral`, "Chaty Light") | Dark (`warm_neutral_dark`, "Chaty Dark") |
|---|---|---|
| Background | `#FAFAF7` | `#0A0A09` |
| Surface | `#FFFFFF` | `#121312` |
| Card | `#F0EFE9` | `#1A1B19` |
| Accent | `#14532D` | `#4ADE80` |
| Text | `#101413` | `#F2F1EC` |
| Secondary text | `#525A55` | `#A8A69C` |
| Outgoing bubble | `#DCF3E4` | `#124E2A` |
| Incoming bubble | `#FFFFFF` | `#1A1B19` |
| Link | `#1D4ED8` | `#93C5FD` |
| Success | `#166534` | `#4ADE80` |
| Danger | `#B91C1C` | `#FCA5A5` |

Presets are named for what they look like, never for another product. The two that were named after
another app are now `ios_light` and `ios_dark`, carrying this palette.

## 2. Colour

Roles resolve from `ThemeConfig` in `ui/theme/ChatyTheme.kt` (`AppColors`, `ChatColors`). The roles no
preset can guarantee on its own are computed in `core/theme/SemanticPalette.kt`:

- tertiary text and message metadata keep their hue and take the smallest alpha that clears the target;
- success text, danger text and the control outline move the smallest distance toward black or white
  that clears it;
- text targets 4.5:1, or 7:1 when the theme's high-contrast switch is on; non-text 3:1, or 4.5:1 with
  high contrast; dark control outlines target 3.4:1 because 3:1 does not read on OLED.

`ThemeContrastTest` asserts every derived role across every preset. A screen reads a role; it never
writes a colour literal.

## 3. The rest of the system

Type, spacing, radius, elevation, motion and component states live in `ui/kit/`:
`ChatyTypeScale.kt`, `ChatySpacing.kt`, `ChatyRadius.kt`, `ChatyElevation.kt`, `ChatyMotionSpec.kt`,
`ChatyComponentState.kt`. Each file carries its own rules at the top, and `ChatyTokenScaleTest` pins the
values so a scale cannot drift.

### Chrome and content

Any surface that scrolls with user data, or grows as a primary reading surface, scales uncapped to the
OS limit by growing its container. Anything pinned to a viewport edge, overlaying active content or
gating navigation is fixed chrome: bounded height, capped at 1.35, single line, with an uncapped
detail view behind it. The two failure modes are opposite, which is why one rule cannot serve both:
uncapped chrome breaks the layout it sits in, and capped content with no other route to the text
breaks the reader.

A capped surface is only compliant while an uncapped view of the same text is reachable from it. For
the chat header's name (`headerTitle`) that view is the contact info screen.

## 4. Rules that are not negotiable

1. No `Color(0x...)`, `Color.White` or `Color.Black` outside `core/theme/`.
2. No `fontSize = N.sp` outside `ui/kit/`; pass a `ChatyTypeRole`.
3. No `RoundedCornerShape(N.dp)` outside `ui/kit/`; use `ChatyRadius`.
4. No `N.dp` for spacing; use `ChatySpacing`. Sizes (touch targets, avatars) stay literal.
5. Every icon-only control has an accessible name and a 48 dp target.
6. `DesignSystemGuardTest` counts violations and fails when a count grows. Lower the baseline in the
   same commit that migrates a screen.
7. Customisation is preserved: 23 presets, per-chat colours, 59 bubble styles and 95 tick styles all
   keep working, because every token resolves from `ThemeConfig` rather than being fixed.
