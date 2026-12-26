---
name: ui-motion-rtl-audit
description: Audit and refine Jetpack Compose UI, design tokens, Arabic RTL layout, typography weights, WCAG contrast, dialog/sheet motion, keyboard behavior, and responsive screen sizes.
---

# UI, Motion, Typography & RTL Audit

## Checklist
1. **Design Tokens:** Ensure `Color.kt`, `DesignTokens.kt`, `DialogTokens.kt`, and `Type.kt` have zero conflicting values. Replace any raw `Color(0x...)` outside `ui/theme/`.
2. **Dark & Light Contrast:** Verify text-on-surface contrast >= 4.5:1 for primary, secondary, tertiary, and brand accent colors in both light and dark modes (e.g., avoid low-contrast `BrandPrimaryDark` on `#121212`/`#1E1E1E` and dim tertiary grays).
3. **Typography & Scaling:**
   - Verify `res/font/` font weight coverage (`cairo.ttf` is currently single-weight static 400). If adding static weights (400/500/600/700), keep APK lean and test API 24+ compatibility.
   - Maintain `letterSpacing = 0.sp` on all Arabic styles.
   - Confirm flexible row/dialog heights and `TextOverflow.Ellipsis` so fontScale 1.3x–1.5x never clips Arabic glyphs.
4. **Dialogs & Bottom Sheets:**
   - Route animations through `MizanDialogTokens` derived from `MizanAnimationTokens`.
   - Ensure `imePadding()`, vertical scroll where content can overflow on small screens (320–360dp wide), and `clearFocus(force = true)` on dismiss.
5. **States & Polish:** Verify Empty, Loading, Error, and Success/Undo states across main list, customer history, trash, backup, settings, security, and license dialogs.
6. **Microcopy:** Remove hardcoded Arabic strings from composables into `res/values/strings.xml`, check canonical terms (`TypographyAndContentContractTest`), and verify `WesternDigits` consistency.
7. **Verification:** Run `TypographyAndContentContractTest`, `WindowMotionContractTest`, `Keyboard*ContractTest`, and `lintDebug`. Document visual checks requiring a real phone honestly as manual QA items.
