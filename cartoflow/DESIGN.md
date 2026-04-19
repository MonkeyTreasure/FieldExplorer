# Design System Strategy: The Precision Navigator

## 1. Overview & Creative North Star
**Creative North Star: "The Tactical Cartographer"**

Field reporting is often chaotic. This design system rejects the "cluttered utility" trope of traditional survey apps in favor of a high-end, editorial-inspired precision tool. We are moving away from the "flat blue box" aesthetic of 2015 and toward an experience that feels like a high-end GPS instrument.

The system breaks the "template" look through **Intentional Asymmetry** and **Tonal Depth**. By utilizing a sophisticated Material-based palette and a strict "No-Line" rule, we create a UI that breathes. Elements are not "contained"; they are "situated" within a spatial environment. The goal is to make the field surveyor feel like a precision engineer, not a data entry clerk.

---

## 2. Colors: Tonal Architecture
We use color not just for branding, but as a structural material.

### The "No-Line" Rule
**Explicit Instruction:** Designers are prohibited from using 1px solid borders to section off content. 
*   **How to separate:** Use background shifts. Place a `surface_container_low` section against a `surface` background.
*   **Why:** Lines create visual noise and "trap" the data. Tonal shifts create an infinite, premium feel.

### Surface Hierarchy & Nesting
Treat the UI as physical layers of frosted glass.
*   **Base:** `surface` (#f9f9ff) for the overall application background.
*   **Secondary Context:** `surface_container` (#ecedf7) for side panels or navigation anchors.
*   **Actionable Objects:** `surface_container_lowest` (#ffffff) for cards and input groups. This "lifts" the interactive elements toward the user.

### The "Glass & Gradient" Rule
To elevate the "utility" feel into something "premium":
*   **Floating Panels:** Use `surface_container_lowest` with a 85% opacity and a `20px` backdrop-blur for map overlays.
*   **Action Signature:** CTAs should use a subtle linear gradient from `primary` (#005bbf) to `primary_container` (#1a73e8). This adds "soul" and a tactile, pressed-glass quality to the buttons.

---

### 3. Typography: Editorial Utility
We use **Inter** to bridge the gap between technical legibility and high-end aesthetic.

*   **Display & Headlines:** Use `headline-lg` (2rem) with tight tracking (-0.02em) for report titles. This provides an "Architectural" authority.
*   **Functional Titles:** `title-md` (1.125rem) serves as the primary anchor for form sections.
*   **Data Labels:** `label-md` (0.75rem) should be set in `on_surface_variant` (#414754) for non-intrusive metadata.
*   **The Contrast Play:** Pair a `headline-sm` title with `body-sm` metadata to create a "Big/Small" hierarchy that feels intentional and curated.

---

## 4. Elevation & Depth: Tonal Layering
Traditional drop shadows are banned. We use **Ambient Depth**.

*   **The Layering Principle:** Place a `surface_container_lowest` card on a `surface_container_low` background. The shift from `#ffffff` to `#f2f3fd` creates a natural edge that feels high-end and soft.
*   **Ambient Shadows:** For floating map markers or bottom sheets, use:
    *   `box-shadow: 0 12px 32px rgba(25, 28, 35, 0.06);` 
    *   The shadow is a tint of `on_surface`, never pure black.
*   **The "Ghost Border" Fallback:** If accessibility requires a stroke (e.g., in high-glare field conditions), use `outline_variant` at **15% opacity**. It should be a suggestion of a boundary, not a cage.

---

## 5. Components: Functional Primitives

### Buttons: The Tactile Action
*   **Primary:** Gradient fill (`primary` to `primary_container`), `DEFAULT` (8px) radius. No border. Text: `on_primary`.
*   **Secondary:** `surface_container_high` fill with `on_surface` text.
*   **Tertiary:** Pure text using `primary` color, but with a `surface_container_lowest` hover state.

### Input Fields: The Precision Slot
*   **Styling:** No bottom line. Use a `surface_container_highest` background with a `DEFAULT` (8px) corner radius. 
*   **State:** On focus, the background remains, but a 2px `primary` "Ghost Border" (20% opacity) appears to signal activity.

### Cards & Lists: The Open Feed
*   **Strict Rule:** No dividers. Separate list items using `12px` of vertical white space or by alternating between `surface_container_low` and `surface_container_highest`.
*   **Interaction:** On tap/hover, the card should scale slightly (1.02x) and transition to `surface_container_lowest`.

### Status Chips: The "Signal" Palette
*   **Open (Red):** Use `error_container` background with `on_error_container` text.
*   **Progress (Yellow/Orange):** Use `tertiary_container` (#b36200) background with `on_tertiary_fixed` text.
*   **Close (Green):** Custom tonal shift: Use a desaturated mint background with dark forest text to maintain the premium feel.

### Mapping Overlays
*   **The Floating HUD:** Map controls (Zoom, GPS, Layers) must be grouped in a vertical stack on a `surface_container_lowest` glassmorphic blurred container.

---

## 6. Do’s and Don’ts

### Do:
*   **DO** use whitespace as a separator. If you think you need a line, add 8px of padding instead.
*   **DO** use `surface_bright` for areas requiring maximum focus, like a signature pad or a photo upload preview.
*   **DO** ensure all touch targets for field use are at least `48dp` despite the "clean" look.

### Don't:
*   **DON'T** use pure black (#000000) for text. Use `on_surface` (#191c23) to keep the editorial "ink" feel.
*   **DON'T** use standard Material Design elevation levels (1, 2, 3). Use our **Tonal Layering** (Surface-Container tiers) instead.
*   **DON'T** use 100% opaque borders. They break the fluid, "Modern Utility" illusion.