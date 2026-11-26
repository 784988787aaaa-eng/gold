# دستور مشروع حاسبة الذهب (PROJECT_CONSTITUTION.md)

هذا الملف هو المرجع الإلزامي الأعلى لتطوير وبناء تطبيق **حاسبة الذهب**، ويجب الالتزام بكل قاعدة ومعادلة وتفصيل معماري مذكور فيه من البداية وحتى تسليم النسخة النهائية.

---

## 1. هوية التطبيق وإعدادات المشروع
- **اسم التطبيق (العرض والمنصة):** `حاسبة الذهب`
- **اسم المشروع البرمجي (`rootProject.name`):** `GoldCalculator`
- **حزمة الكود (`namespace`):** `com.example`
- **معرّف التطبيق (`applicationId`):** `com.aistudio.goldcalc.mzkpqr`
- **اللغة والاتجاه:** العربية 100% حصراً مع فرض اتجاه من اليمين إلى اليسار (`LayoutDirection.Rtl`) في كامل التطبيق.
- **الحد الأدنى والأعلى للنظام:** `minSdk = 24`، `targetSdk = 36`، `compileSdk = 36`.

---

## 2. المعمارية الهندسية وتوزيع الطبقات (MVVM + Clean Architecture)
يتبع المشروع معمارية **MVVM** مقسمة إلى وحدات صغيرة ومستقلة (كل ملف أقل من 500 سطر):

1. **طبقة النطاق والحساب المالي (`domain`):**
   - `GoldConstants.kt`: الثوابت العالمية (`OUNCE_TO_GRAMS = 31.1035`، العيارات المعتمدة `24, 22, 21, 18`، العيار الافتراضي `21`).
   - `ArabicNumberNormalizer.kt`: تحويل الأرقام العربية والهندية (`٠-٩`, `۰-۹`) والفواصل العشرية (`,`, `٫`, `،`) إلى أرقام قياسية (`0-9`) ونقطة (`.`) ومنع أي إدخال غير صالح.
   - `GoldCalculatorEngine.kt`: محرك حسابي نقي يعتمد كلياً على `BigDecimal` فقط دون أي اعتماد على إطار أندرويد لتسهيل اختبارات الوحدة.
   - `GoldCalculationModels.kt`: نماذج الإدخال والنتائج (`ConversionMode`, `GoldInput`, `GoldResult`).

2. **طبقة البيانات (`data`):**
   - **تفضيلات الإدخال السريع (`Jetpack DataStore`):** `CalculatorPreferencesRepository.kt` لحفظ آخر القيم الأساسية فورياً عند كل تعديل (سعر الأونصة، سعر الصرف، الزيادة/المصنعية، العيار، وضع التحويل، الوزن، المبلغ، سعر الشراء القديم، معرّف السجل المفتوح).
   - **قاعدة البيانات المحلية (`Room Database`):**
     - `CalculationRecordEntity.kt`
     - `CalculationRecordDao.kt`
     - `GoldDatabase.kt`
     - `RecordsRepository.kt`

3. **طبقة العرض وإدارة الحالة (`ui`):**
   - `ui/theme/`: نظام ألوان هندسي متزن (`Muted Gold` + `Obsidian/Ivory`) وخطوط عربية مدمجة محلياً (`Cairo` و `IBM Plex Sans Arabic`).
   - `ui/state/GoldViewModel.kt`: إدارة `StateFlow`، المزامنة الفورية مع `DataStore`، مراقبة حالة التعديل غير المحفوظ (**Dirty State Guard**)، وتوليد نص المشاركة.
   - `ui/screens/CalculatorScreen.kt`: الشاشة الرئيسية الانسيابية بـ `Scroll` مرن وحماية من تغطية لوحة المفاتيح (`imePadding`).
   - `ui/screens/RecordsScreen.kt`: شاشة السجلات المحفوظة مع التحميل والحذف والمشاركة.
   - `ui/components/`: مكونات هندسية قابلة لإعادة الاستخدام (حقل رقمي بزر مسح سريع `×`، محدد العيار السريع، بطاقة النتائج، حوار التسمية، وحوار حماية التعديلات).

---

## 3. المعادلات المالية وقواعد الدقة الرقمية المطلقة
- **منع الأنواع العائمة:** يُمنع منعاً باتاً استخدام `Float` أو `Double` في أي عملية حسابية أو تحويل أو مقارنة مالية.
- **النوع المعتمد:** `java.math.BigDecimal` فقط، بدقة وسطية لا تقل عن **10 خانات عشرية** (المعتمد **12 خانة** في القسمة الوسطية) مع نمط التقريب `RoundingMode.HALF_UP`.
- **ثابت الأونصة العالمي:** `31.1035` جرام (مطابق لأسعار الشارت المباشر مثل TradingView).
- **العيار الافتراضي:** `21` عند التشغيل الأول وعند بدء سجل جديد.
- **العيارات المدعومة:** `24`، `22`، `21`، `18`.

### الصيغ الرياضية المعتمدة:
1. **سعر الجرام الخام عيار 24 (بالدولار):**
   $$\text{Gram24Usd} = \frac{\text{OuncePriceUsd}}{31.1035}$$
2. **سعر الجرام الخام للعيار المختار (بالعملة المحلية):**
   $$\text{RawGramLocal} = \left(\text{Gram24Usd} \times \frac{\text{Karat}}{24}\right) \times \text{UsdToLocalRate}$$
3. **سعر الجرام شامل الزيادة/المصنعية:**
   $$\text{GramWithFeeLocal} = \text{RawGramLocal} + \text{MakingFeePerGram}$$
4. **التحويل الثنائي التلقائي (جرام ↔ مبلغ محلي):**
   - **وضع الجرام إلى المبلغ (`WEIGHT_TO_AMOUNT`):**
     - $\text{RawTotalLocal} = \text{WeightGrams} \times \text{RawGramLocal}$
     - $\text{FinalTotalLocal} = \text{WeightGrams} \times \text{GramWithFeeLocal}$
   - **وضع المبلغ إلى الجرام (`AMOUNT_TO_WEIGHT`):**
     - $\text{WeightGrams} = \frac{\text{AmountLocal}}{\text{GramWithFeeLocal}}$ (عندما $\text{GramWithFeeLocal} > 0$)
     - $\text{RawTotalLocal} = \text{WeightGrams} \times \text{RawGramLocal}$
     - $\text{FinalTotalLocal} = \text{AmountLocal}$
5. **حاسبة الفارق والربح/الخسارة:**
   - عند إدخال `سعر الشراء القديم (بالنقد المحلي)` $> 0$:
   - القيمة الحالية الصافية للذهب (بدون مصنعية الشراء) = `RawTotalLocal`.
   - $\text{ProfitOrLoss} = \text{RawTotalLocal} - \text{OldPurchasePrice}$
   - $\text{ChangePercent} = \left(\frac{\text{ProfitOrLoss}}{\text{OldPurchasePrice}}\right) \times 100$
   - العرض: لون أخضر هادئ وعلامة `+` للربح، ولون أحمر هادئ وعلامة `-` للخسارة.

---

## 4. هيكل قاعدة البيانات (Room Database)
اسم الجدول: `calculation_records`

| العمود | النوع | الوصف |
|---|---|---|
| `id` | `Long` (PK, Auto) | المعرّف الفريد للسجل |
| `title` | `String` | اسم السجل المخصص أو التاريخ والوقت الافتراضي |
| `ouncePriceUsd` | `String` | سعر الأونصة بالدولار |
| `usdRateLocal` | `String` | سعر صرف الدولار بالمحلي |
| `makingFeePerGram` | `String` | الزيادة/المصنعية للجرام |
| `karat` | `Int` | العيار المختار (`24`, `22`, `21`, `18`) |
| `conversionMode` | `String` | وضع التحويل (`WEIGHT_TO_AMOUNT` أو `AMOUNT_TO_WEIGHT`) |
| `weightGrams` | `String` | الوزن بالجرام |
| `rawGramPriceLocal` | `String` | سعر الجرام الصافي وقت الحفظ |
| `gramPriceWithFeeLocal` | `String` | سعر الجرام شامل الزيادة وقت الحفظ |
| `rawTotalLocal` | `String` | القيمة الخام الإجمالية |
| `finalTotalLocal` | `String` | الإجمالي النهائي |
| `oldPurchasePriceLocal` | `String` | سعر الشراء القديم |
| `profitLossLocal` | `String?` | صافي الربح أو الخسارة |
| `profitLossPercent` | `String?` | نسبة التغير المئوية |
| `createdAtMillis` | `Long` | وقت الإنشاء |
| `updatedAtMillis` | `Long` | وقت آخر تعديل |

*(ملاحظة: تُخزن جميع القيم المالية كنصوص `String` داخل Room للحفاظ على الدقة الكاملة لـ `BigDecimal` دون أي فقدان).*

---

## 5. نظام الشاشات وتجربة المستخدم (Minimalist Engineering UI)
1. **الشريط العلوي الرشيق:** اسم التطبيق + أزرار مباشرة واضحة: `[سجل جديد]`، `[حفظ]`، `[السجلات]`.
2. **الشاشة الرئيسية الواحدة (`CalculatorScreen`):**
   - **بطاقة المعطيات الأساسية:** الأونصة ($)، الدولار (محلي)، زيادة/مصنعية، ومحدد العيار السريع (`24 | 22 | 21 | 18`) مع جعل `21` افتراضياً.
   - **بطاقة التحويل والنتائج:** حقل `الوزن (جرام)` وحقل `المبلغ (محلي)` وبينهما زر تبديل سريع `⇄`، وأسفلهما ملخص رقمي نظيف: `سعر الجرام (صافي)` | `سعر الجرام (شامل الزيادة)` | `الإجمالي النهائي`.
   - **بطاقة حاسبة الفارق والربح:** حقل `سعر الشراء القديم` + عرض فوري للربح/الخسارة والنسبة المئوية + زر مشاركة سريعة للنتيجة.
   - **قواعد الحقول:** كل حقل إدخال مزود بزر مسح سريع (`×`) وتفعيل ذكي تلقائي لوضع التحويل دون حلقات تكرارية.
3. **شاشة السجلات (`RecordsScreen`):**
   - عرض الاسم، العيار، الوزن، الإجمالي، الربح/الخسارة (إن وجدت)، وتاريخ ووقت الحفظ.
   - أزرار تحميل السجل، مشاركته (`Intent.ACTION_SEND`)، أو حذفه.
4. **الحماية الذكية للسجل غير المحفوظ (`Dirty State Guard`):**
   - إذا عدّل المستخدم القيم الحالية دون حفظ ثم طلب فتح سجل آخر أو بدء سجل جديد، يظهر حوار: *"السجل الحالي غير محفوظ، هل تريد حفظه أولاً؟"* مع الخيارات: `[حفظ وفتح]` | `[تجاهل التعديل]` | `[إلغاء]`.

---

## 6. إعدادات البناء والتصغير والتوقيع (Release + CI/CD)
- **التحسين وتقليص الحجم (`R8`):**
  - تفعيل `isMinifyEnabled = true` و `isShrinkResources = true` في `buildTypes.release`.
  - إزالة/تعطيل كافة المكتبات غير المستخدمة (مثل الشبكة و Firebase غير المطلوبين) لتقليص حجم الـ APK لأدنى حد.
  - ضبط قواعد `app/proguard-rules.pro` لحماية كيانات Room و DataStore و Serialization.
- **مسار GitHub Actions (`.github/workflows/release.yml`):**
  - يعمل عند الدفع إلى `main` أو `master`، أو عند دفع وسم `v*`، أو يدوياً (`workflow_dispatch`).
  - يضبط `JDK 21` و `Gradle Cache` وصلاحيات `gradlew`.
  - يشغّل اختبارات الوحدة (`testDebugUnitTest` لـ `GoldCalculatorEngineTest`) للتحقق من معادلات `BigDecimal` قبل التجميع.
  - يقرأ مفتاح التوقيع من أسرار المستودع (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) أو يولّد مفتاح Release مؤقت عبر `keytool` عند غيابها، ثم يبني `assembleRelease` ويسمي الملف `GoldCalc-release.apk` ويرفعه في Artifacts و GitHub Releases.
