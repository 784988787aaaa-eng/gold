---
name: user-journey-qa
description: Simulate a busy, non-technical Arabic merchant using Al-Daftar Al-Thaki to uncover UX friction, confusing microcopy, tap overhead, and likely negative Play Store reviews.
---

# Real-World Merchant & Non-Tech User QA

## Persona
A busy shopkeeper/merchant with moderate smartphone literacy handling impatient customers in line. Often uses one hand, bright daylight or low light, cheap/older Android phone (API 24–29, 3–4 GB RAM), sometimes offline, sometimes with large system font scale (`1.3x`).

## Journeys to Trace in Code
1. **First Launch → Onboarding → First Customer → First Debt:** Count taps, verify keyboard opens only on input focus and closes cleanly on save/cancel.
2. **Repeat Daily Entry:** Add debt (`عليه`) or payment (`له` / `سداد`) to existing customer; verify calculator helper, Arabic digits (`١٢٣٫٤٥`), and instant clear feedback.
3. **Multi-Currency Transaction:** Add USD/SAR transaction on YER ledger, with/without exchange rate; confirm zero confusion or false-zero balance.
4. **Customer Statement & Sharing:** Export PDF / Excel / WhatsApp / SMS; verify Arabic shaping, clear totals, professional merchant branding.
5. **Mistake Recovery:** Edit transaction, delete customer/transaction, recover from `سلة المحذوفات`, confirm undo/confirmation copy is unmistakable.
6. **Backup & Restore:** Manual backup, daily auto-backup notification, restore on same/new phone with recovery code.
7. **App Lock & Forgotten PIN:** Setup PIN + recovery phrase, lock screen keypad usability, lockout timer clarity, biometric toggle.
8. **Trial Exhaustion (100 ops) & Local Activation:** Polite non-scary message, data stays readable/exportable, easy copy of `SLD-...` code and paste of WhatsApp-wrapped `SLK1...` token.

## Output
Record findings, severity, root cause, code fix (or verified healthy status), and predicted negative review neutralized in `docs/USER_QA_REPORT.md`.
