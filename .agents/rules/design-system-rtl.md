---
trigger: always_on
description: Design tokens, typography, RTL layout, motion, contrast, and Arabic microcopy rules
---

# Design System, UI/UX & RTL Rules

1. **Single source of truth for tokens:** All colors live in `ui/theme/Color.kt` (`MizanColors` / `MizanDocumentColors`), spacing/radii/touch targets/elevation/icons/motion in `ui/theme/DesignTokens.kt`, dialog geometry/motion in `ui/theme/DialogTokens.kt` (referencing `MizanAnimationTokens`), and typography in `ui/theme/Type.kt`.
2. **Zero hardcoded colors in screens/components:** Do not use raw `Color(0x...)` outside `ui/theme/`. Consume `MaterialTheme.mizanColors` or `MaterialTheme.colorScheme`.
3. **Accessibility & touch targets:**
   - Minimum interactive target size is `48.dp` (`MizanTouchTarget.minimum`).
   - Maintain WCAG AA contrast (`>= 4.5:1`) for readable text in both light and dark modes (including tertiary labels and dark-mode primary accents).
4. **Arabic RTL & typography invariants:**
   - `letterSpacing = 0.sp` on all Arabic text styles (enforced by `TypographyAndContentContractTest`).
   - Respect system font scaling (`sp` units, flexible heights, `maxLines`/`overflow = TextOverflow.Ellipsis` where needed, no clipped Arabic descenders).
   - Provide real distinct font weights if bundling static `.ttf` files (API 24+ safe).
   - Keep `res/values/strings.xml` as the single home for all user-facing Arabic strings and follow canonical terms (`العميل`, `سلة المحذوفات`, `سداد`, `مصفّى`, `العملة الافتراضية`, `الأصدقاء`).
5. **Deterministic dialog & sheet motion:**
   - `DURATION_DIALOG_EXIT < DURATION_DIALOG_ENTER`, enter `120..200ms`, exit `90..160ms`, standard `<= 300ms`, crossfade `<= 200ms` (enforced by `WindowMotionContractTest`).
   - Keyboard policy: never use `SOFT_INPUT_STATE_ALWAYS_VISIBLE`; always clear focus and hide IME on dialog dismiss/dispose.
6. **Complete UI states:** Every list/screen/async flow must handle Empty, Loading, Error, and Success/Undo clearly and politely in Arabic.
7. **Zero clutter & fast daily entry:** Minimize taps for adding a customer/transaction; keep secondary actions tucked cleanly without obscuring core actions.
