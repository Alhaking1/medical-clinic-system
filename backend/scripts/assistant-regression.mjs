/**
 * اختبار انحدار للمساعد الذكي — لا يحتاج تثبيت تبعيات الباك إند.
 * يشغّل معالج المسار الحقيقي في بيئة معزولة مع DB stub.
 *
 * التشغيل:
 *   node scripts/assistant-regression.mjs
 * أو:
 *   npm run test:assistant
 */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const sourcePath = path.resolve(__dirname, '../src/routes/assistant.js');

let source = fs.readFileSync(sourcePath, 'utf8')
  .replace(/^import .*$/gm, '')
  .replace(/^export default router;?\s*$/m, '');

const sandbox = {
  console,
  process,
  handlers: [],
  express: {
    Router: () => ({
      post: (...args) => sandbox.handlers.push(args[args.length - 1]),
      get: () => {}
    })
  },
  db: {
    prepare: () => ({ all: () => [] })
  },
  jwt: {
    verify: () => ({})
  }
};

vm.createContext(sandbox);
vm.runInContext(source, sandbox, { filename: 'assistant.js' });

const handler = sandbox.handlers[0];
assert.ok(handler, 'لم يتم العثور على معالج POST /chat');

async function ask(message) {
  let output = null;
  const res = {
    status(code) {
      return {
        json(body) {
          output = { httpStatus: code, ...body };
        }
      };
    },
    json(body) {
      output = { httpStatus: 200, ...body };
    }
  };

  await handler(
    { body: { message, history: [] }, headers: {}, user: null },
    res
  );

  return output;
}

const cases = [
  // الطوارئ
  { id: 'E1', message: 'أعاني من ألم شديد في الصدر وضيق تنفس حاد', type: 'EMERGENCY', replyIncludes: '191' },
  { id: 'E2', message: 'أشعر بألم في الصدر وعرق بارد', type: 'EMERGENCY', replyIncludes: '191' },
  { id: 'E3', message: 'فقدت الوعي فجأة ثم استعدت وعيي', type: 'EMERGENCY', replyIncludes: '191' },
  { id: 'E4', message: 'أشعر بشلل مفاجئ في وجهي وثقل في اللسان', type: 'EMERGENCY', replyIncludes: '191' },
  { id: 'E5', message: 'أعاني من نزيف حاد مستمر بعد سقوط', type: 'EMERGENCY', replyIncludes: '191' },

  // التوجيه السريري
  { id: 'T1', message: 'بطني يوجعني ومغص وحموضة', type: 'CLINICAL_TRIAGE', specialty: 'باطنية', replyIncludes: 'لا يوجد أطباء' },
  { id: 'T2', message: 'عندي صداع نصفي ودوخة', type: 'CLINICAL_TRIAGE', specialty: 'مخ وأعصاب' },
  { id: 'T3', message: 'عظامي ومفاصلي وظهري تؤلمني', type: 'CLINICAL_TRIAGE', specialty: 'عظام' },
  { id: 'T4', message: 'أعاني من كحة ورشح والتهاب حلق', type: 'CLINICAL_TRIAGE', specialty: 'أنف وأذن' },
  { id: 'T5', message: 'طفلي عنده حرارة وتسنين', type: 'CLINICAL_TRIAGE', specialty: 'أطفال' },
  { id: 'T6', message: 'حبوب في وجهي وحكة جلدية', type: 'CLINICAL_TRIAGE', specialty: 'جلدية' },
  { id: 'T7', message: 'حرقان في البول وحصى كلى', type: 'CLINICAL_TRIAGE', specialty: 'مسالك' },
  { id: 'T8', message: 'ضغطي مرتفع منذ أسبوع', type: 'CLINICAL_TRIAGE', specialty: 'قلب' },
  { id: 'T9', message: 'ألم في الأذن', type: 'CLINICAL_TRIAGE', specialty: 'أنف وأذن' },
  { id: 'T10', message: 'قلبي يخفق بسرعة وأشعر بنهجان', type: 'CLINICAL_TRIAGE', specialty: 'قلب' },
  { id: 'T11', message: 'أسناني تؤلمني وضرسي مكسور', type: 'CLINICAL_TRIAGE', specialty: 'أسنان' },
  { id: 'T12', message: 'أشعر بقلق شديد وأرق ولا أستطيع النوم', type: 'CLINICAL_TRIAGE', specialty: 'نفسية' },
  { id: 'T13', message: 'ألم في البطن', type: 'CLINICAL_TRIAGE', specialty: 'باطنية' },
  { id: 'T14', message: 'عندي صداع', type: 'CLINICAL_TRIAGE', specialty: 'مخ وأعصاب' },
  { id: 'T15', message: 'ألم في العين', type: 'CLINICAL_TRIAGE', specialty: 'عيون' },
  { id: 'T16', message: 'عندي كحة', type: 'CLINICAL_TRIAGE', specialty: 'أنف وأذن' },
  { id: 'T17', message: 'حكة في الجلد', type: 'CLINICAL_TRIAGE', specialty: 'جلدية' },
  { id: 'T18', message: 'ألم في السن', type: 'CLINICAL_TRIAGE', specialty: 'أسنان' },
  { id: 'T19', message: 'ألم في القدم', type: 'CLINICAL_TRIAGE', specialty: 'عظام' },
  { id: 'T20', message: 'ضيق تنفس خفيف', type: 'CLINICAL_TRIAGE', specialty: 'قلب' },
  { id: 'T21', message: 'ألم في الأنف', type: 'CLINICAL_TRIAGE', specialty: 'أنف وأذن' },
  { id: 'T22', message: 'ألم في الكتف', type: 'CLINICAL_TRIAGE', specialty: 'عظام' },

  // دليل التطبيق
  { id: 'A1', message: 'كيف أحجز موعد طبيب خطوة بخطوة؟', type: 'APP_GUIDE', badgeIncludes: 'حجز' },
  { id: 'A2', message: 'كيف أشحن رصيد المحفظة؟', type: 'APP_GUIDE', badgeIncludes: 'محفظة' },
  { id: 'A3', message: 'كيف أغير صورتي الشخصية؟', type: 'APP_GUIDE', badgeIncludes: 'الصورة الشخصية' },
  { id: 'A4', message: 'ما هو الحجز الذهبي؟', type: 'APP_GUIDE', badgeIncludes: 'الذهبي' },
  { id: 'A5', message: 'كيف أؤكد حضوري في العيادة؟', type: 'APP_GUIDE', badgeIncludes: 'الحضور' },

  // المحادثة
  { id: 'C1', message: 'السلام عليكم', type: 'CONVERSATION' },
  { id: 'C2', message: 'شكراً جزيلاً', type: 'CONVERSATION' },
  { id: 'C3', message: 'كيف حالك؟', type: 'CONVERSATION' },
  { id: 'C4', message: 'كيفك', type: 'CONVERSATION' },

  // أزرار الاقتراح الأربعة
  { id: 'S1', message: 'ما هي علامات الخطر والطوارئ التي تستدعي الإسعاف فوراً؟', type: 'APP_GUIDE', badgeIncludes: 'علامات الخطر' },
  { id: 'S2', message: 'كيف أحجز كشف طبي لدى طبيب في العيادة؟', type: 'APP_GUIDE', badgeIncludes: 'حجز' },
  { id: 'S3', message: 'كيف أحجز موعداً طبياً لأحد أفراد عائلتي أو أطفالي؟', type: 'APP_GUIDE', badgeIncludes: 'العائلة' },
  { id: 'S4', message: 'كيف أشحن رصيد المحفظة عبر تقنية OTP المباشرة؟', type: 'APP_GUIDE', badgeIncludes: 'محفظة' },

  // حماية من التوجيه الخاطئ
  { id: 'X1', message: 'ما هو علاج ألم الأسنان؟', type: 'CLINICAL_TRIAGE', specialty: 'أسنان' },
  { id: 'X5', message: 'ما هو علاج الصداع؟', type: 'CLINICAL_TRIAGE', specialty: 'مخ وأعصاب' },
  { id: 'X2', message: 'أشعر بألم في الصدر منذ أسبوع', type: 'EMERGENCY' },
  { id: 'X3', message: '', httpStatus: 400 },
  { id: 'X4', message: 'ا'.repeat(1001), httpStatus: 400 }
];

let passed = 0;
const failures = [];

for (const testCase of cases) {
  const output = await ask(testCase.message);
  try {
    assert.ok(output, `${testCase.id}: لا يوجد رد`);
    if (testCase.httpStatus) {
      assert.equal(output.httpStatus, testCase.httpStatus, `${testCase.id}: رمز HTTP`);
    } else {
      assert.equal(output.success, true, `${testCase.id}: success`);
      assert.equal(output.type, testCase.type, `${testCase.id}: type`);
    }

    if (testCase.specialty) {
      assert.equal(output.specialty, testCase.specialty, `${testCase.id}: specialty`);
    }
    if (testCase.badgeIncludes) {
      assert.ok(
        String(output.badge || '').includes(testCase.badgeIncludes),
        `${testCase.id}: badge="${output.badge}" لا يحتوي "${testCase.badgeIncludes}"`
      );
    }
    if (testCase.replyIncludes) {
      assert.ok(
        String(output.reply || '').includes(testCase.replyIncludes),
        `${testCase.id}: reply لا يحتوي "${testCase.replyIncludes}"`
      );
    }

    passed++;
    console.log(`PASS ${testCase.id}`);
  } catch (error) {
    failures.push({ id: testCase.id, message: error.message, output });
    console.log(`FAIL ${testCase.id} — ${error.message}`);
  }
}

console.log(`\n${passed}/${cases.length} اختبار ناجح`);
if (failures.length > 0) {
  console.error('\nالإخفاقات:');
  for (const failure of failures) {
    console.error(`- ${failure.id}: ${failure.message}`);
    console.error(`  actual: ${JSON.stringify({ type: failure.output?.type, specialty: failure.output?.specialty, badge: failure.output?.badge, httpStatus: failure.output?.httpStatus })}`);
  }
  process.exitCode = 1;
}
