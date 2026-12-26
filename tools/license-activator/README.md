# مُفعِّل تراخيص «الدفتر الذكي» (Standalone Companion License Activator)

أداة مستقلة تماماً ومعزولة عن حزمة بناء تطبيق Android (`:app`)، تتيح لمالك التطبيق توليد مفاتيح التوقيع **محلياً** وإصدار تراخيص `SLK1` موقّعة رقمياً بخوارزمية **ECDSA P-256 (`secp256r1`)** بدون إنترنت.

## ضمان الأمان الأساسي
- يحتوي التطبيق الرئيسي (`app/src/main/assets/license_local_ec_public.pem`) على **المفتاح العام فقط**.
- **المفتاح الخاص (`keys/*.private.pem`) وسجل العملاء (`data/registry.json`)** محظور رفعهما إلى Git عبر `.gitignore` ولا يخرجان من جهاز المالك أبداً.

## التشغيل (بدون `npm install` — Node.js 18+ فقط)

### 1. الواجهة الرسومية المحلية (أوفلاين)
```bash
cd tools/license-activator
npm start
# افتح http://127.0.0.1:4177
```

### 2. سطر الأوامر (CLI)
```bash
# 1) توليد زوج مفاتيح إنتاج جديد (يُحفظ محلياً في keys/)
node cli.mjs keygen --kid LOCAL2

# 2) طباعة مقتطف المفتاح العام للصقه في app/src/main/assets/license_local_ec_public.pem
node cli.mjs export-pub --kid LOCAL2

# 3) إصدار ترخيص دائم أو تجريبي لعميل
node cli.mjs issue --kid LOCAL2 --device SLD-XXXX-XXXX-XXXX --plan LIFETIME --customer "بقالة الأمانة" --whatsapp

# 4) التحقق من رمز
node cli.mjs verify --kid LOCAL2 --token "SLK1...." --device SLD-XXXX-XXXX-XXXX
```

## تدوير المفاتيح (Key Rotation)
1. ولّد مفتاحاً جديداً بمعرّف جديد مثل `LOCAL3`: `node cli.mjs keygen --kid LOCAL3`.
2. أضف المقتطف `# kid: LOCAL3` والمفتاح العام الجديد داخل `app/src/main/assets/license_local_ec_public.pem` **دون حذف** المفتاح القديم `LOCAL2` حتى تبقى تراخيص العملاء السابقين صالحة 100%.

## الاختبارات (بما فيها التحقق المتقاطع مع Java `SHA256withECDSA`)
```bash
npm test
```
