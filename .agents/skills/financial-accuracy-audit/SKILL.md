---
name: financial-accuracy-audit
description: Audit and protect BigDecimal financial arithmetic, multi-currency direction/isolation, rounding, recurring snapshots, Room atomicity, and zero-regression characterization tests.
---

# Financial Accuracy & Zero-Regression Audit

## Procedure
1. **Characterization First:** Run existing financial contract suites (`FullThreeCurrencyLifecycleContractTest`, `FinancialGoldenScenarioIntegrationTest`, `MasterFinancialDomainInvariantsTestSuiteTest`, `StressAndThousandTransactionsInvariantsTest`, `TransactionConcurrencyAndAtomicityTest`).
2. **Audit Hotspots:**
   - `domain/model/FinancialPolicy.kt` — conversion direction, zero/missing rate rejection, scale & rounding mode.
   - `domain/usecase/habayeb/HabayebFinancialCalculator.kt` — customer state, unexchanged foreign balance visibility, totals.
   - `ui/screens/habayeb/utils/ExchangeRateHelper.kt` & `CustomerHistoryCalculator.kt` — running balances, rate display, edge cases.
   - `data/repository/RecurringRepository.kt` & `RecurringScheduleCalculator.kt` — idempotency, timezone/DST boundaries, snapshot immutability.
   - `data/serialization/pdf/` & `data/serialization/excel/` — totals parity with Room & UI, never mixing currencies.
3. **Edge Cases:** Test `0`, negative input rejection, huge amounts (billions), high-precision decimals, edits after save, soft-delete/restore round-trip, Arabic/Persian digits (`١٢٣٫٤٥`), and locale/timezone shifts.
4. **Atomicity:** Confirm every multi-table write wraps inside `database.withTransaction`.
5. **Gate:** Never change financial behavior unintentionally. Any failure in a financial test is a release blocker.
