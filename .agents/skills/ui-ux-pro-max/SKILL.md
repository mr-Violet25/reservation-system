---
name: ui-ux-pro-max
displayName: UI/UX Pro Max
description: AI-powered design intelligence with 80 UI styles, 194 color palettes, 74 font pairings, 141 UX guidelines, and 25 chart types across 22 tech stacks. Use when you need to review, redesign, or improve a web frontend's visual design and layout — including color systems, typography, spacing, component architecture, responsive behavior, accessibility, hero sections, cards, navigation, modals, chat widgets, and imagery — without being tied to a specific JavaScript framework.
version: 2.15.0
author: NextLevelBuilder
license: MIT
homepage: https://uupm.cc
repository: https://github.com/nextlevelbuilder/ui-ux-pro-max-skill
source: nextlevelbuilder/ui-ux-pro-max-skill
sourceType: github
---

# UI/UX Pro Max

AI-powered design intelligence for building professional UI/UX across multiple platforms and frameworks.

**What is covered in this Skill?**

- **80 Searchable UI Styles** (51 active) — Glassmorphism, Claymorphism, Minimalism, Brutalism, Neumorphism, Bento Grid, Dark Mode, AI-Native UI, and more
- **194 Color Palettes** — Industry-specific palettes aligned 1:1 with product types
- **74 Font Pairings** — Curated typography combinations with Google Fonts imports
- **141 UX Guidelines** — Best practices, anti-patterns, accessibility rules, resilient text layout, compact labels, cancellable interactions, web maps, form error handling
- **25 Chart Types** — Recommendations for dashboards and analytics
- **22 Tech Stacks** — React, Next.js, Astro, Vue, Nuxt.js, Nuxt UI, Svelte, SwiftUI, React Native, Flutter, HTML+Tailwind, shadcn/ui, Jetpack Compose, Angular, Laravel, Three.js, JavaFX, WPF, WinUI 3, UWP, Avalonia, Uno Platform
- **194 Reasoning Rules** — Industry-specific design system generation (product type → pattern → style → color → typography → effects → anti-patterns → checklist)

**Scope:** Frontend visual design and layout (HTML/CSS/vanilla JS plus any framework stack). Framework-agnostic — applies to static sites, Express portals like this repo's `/portal`, and any backend-rendered frontend. Business logic and API integration are out of scope unless explicitly requested.

## Constraints

- **DESIGN TOKENS**: Define all colors, spacing, radii, and shadows as CSS custom properties (`:root`) so the theme is maintainable and overridable.
- **MOBILE FIRST**: Write base styles for narrow viewports, then layer `@media` breakpoints (typically 375px, 768px, 1024px, 1440px) upward.
- **CONTRAST**: Ensure text meets WCAG AA contrast (4.5:1 normal, 3:1 large) against its background; test dark footer text on light surfaces and vice versa.
- **FOCUS STATES**: Never remove `:focus-visible` outlines; provide visible keyboard focus on all interactive elements.
- **SKIP LINK**: Provide a skip-to-content link for keyboard users.
- **IMG FALLBACKS**: Always supply `alt` text and `loading="lazy"` for below-the-fold images; provide a placeholder SVG when real photos are missing.
- **REDUCED MOTION**: Respect `prefers-reduced-motion` by disabling/shortening animations.
- **NO EMOJIS AS ICONS**: Use SVG icons (Heroicons/Lucide) instead of emoji.
- **CURSOR POINTER**: Add `cursor: pointer` on all clickable elements.
- **VERIFY**: Open the portal in a browser and test on desktop + mobile viewport before promoting changes.

## When to use this skill

- Redesign website layout or visual design
- Improve UI/UX of a web portal or landing page
- Apply a design system / design tokens to HTML/CSS
- Improve responsive layout and mobile behavior
- Review frontend accessibility and contrast
- Refresh hero, cards, navbar, footer, modal, or chat widget design
- Generate a complete design system for a product type (pattern, style, colors, typography, effects, anti-patterns, checklist)

## Workflow

1. **Audit current design**
   Read existing HTML/CSS/JS. Identify the color system, spacing, typography, component library, breakpoints, and accessibility gaps (contrast, focus states, skip links, alt text).

2. **Generate design system**
   Match the product type to a UI category rule. Apply style priorities (BM25 ranking), filter anti-patterns for the industry, and process decision rules to produce a complete design system: pattern, style, colors, typography, key effects, anti-patterns to avoid, and pre-delivery checklist.

3. **Redesign layout & components**
   Rework HTML structure (semantic sections, hero, grid, cards, footer columns) and CSS (flexbox/grid layouts, responsive breakpoints, component variants) using the generated design tokens.

4. **Add imagery & polish**
   Insert hero/room images with `alt` text and lazy loading; add placeholder SVGs where photos are missing; apply hover/active states and transitions.

5. **Verify accessibility & responsiveness**
   Check contrast, focus states, skip link, ARIA labels, and test across desktop/tablet/mobile viewports.

6. **Report results**
   Summarize what changed (colors, layout, components, breakpoints), what was verified, and any remaining gaps (e.g., real photos to replace placeholders).
