---
trigger: always_on
description: Financial accuracy, BigDecimal precision, currency isolation, and atomic DB invariants
---

# Financial Accuracy Rules

1. **Exact arithmetic only:** Use `BigDecimal` for all money, balance, and exchange-rate math. Never introduce `Double`/`Float` as a source of truth.
2. **Preserve existing invariants:** Do not change `FinancialPolicy`, `HabayebFinancialCalculator`, `ExchangeRateHelper`, `CustomerHistoryCalculator`, `PdfReportCalculator`, or `RecurringScheduleCalculator` semantics without passing all existing contract tests (`FullThreeCurrencyLifecycleContractTest`, `FinancialGoldenScenarioIntegrationTest`, `RateEntryToConversionRegressionTest`, `CurrencyDirectionContractTest`, `CurrencyMissingRateSafetyTest`, `CurrencyPrecisionBoundaryTest`).
3. **No silent 1:1 fallback:** A missing or zero exchange rate must never default to `1`. Surface a clear Arabic error.
4. **Currency isolation:** Never mix currencies or invent implicit cross-rates. Unexchanged foreign balances keep customers visible and must never produce a false zero balance.
5. **Historical immutability:** Changing the default currency must never retroactively rewrite historical transaction snapshots (`baseCurrencyCode`, `exchangeRate`, `equivalentAmount`).
6. **Atomic DB writes:** Multi-step balance/customer/transaction/trash/restore mutations must execute inside `database.withTransaction { ... }`.
7. **Characterization first:** Before refactoring any financial or persistence function, ensure unit tests lock down its current behavior, including edge cases (`0`, very large numbers, decimals, edits after save, delete/restore, timezone boundaries, Arabic/Persian digits).
8. **Western digits consistency:** Keep internal parsing accepting Arabic/Persian digits (`٠-٩`, `٫`) while formatting outputs consistently via `WesternDigits` / `HabayebMathHelper.formatSmart`.
