═══════════════════════════════════════════════════════════════════════════
👋 مرحباً بك في فريق تطوير منظومة "طبيبك" (Medical Clinic System)
═══════════════════════════════════════════════════════════════════════════

يرجى قراءة واتباع هذا الدليل الإلزامي للبدء بالعمل البرمجي وتجنب أي تعارضات:

🔗 1. رابط المستودع الرسمي (Repository URL):
https://github.com/Alhaking1/medical-clinic-system.git

📥 2. استنساخ المشروع (Clone):
افتح موجه الأوامر (Terminal) في جهازك ونفّذ التالي:
git clone https://github.com/Alhaking1/medical-clinic-system.git
cd medical-clinic-system

🌿 3. إنشاء فرعك الشخصي (Feature Branch):
الفرع الرئيسي (main) محمي ومقفل ولا يقبل الدفع المباشر. أنشئ دائماً فرعاً لمهمتك بهذه الصيغة:
git checkout -b feature/[اسم-الميزة]-[اسمك]

أمثلة:
git checkout -b feature/wallet-recharge-ali
git checkout -b feature/doctor-schedule-sara

⛔ 4. القواعد الذهبية الصارمة (STRICT RULES):
1. ممنوع الدفع المباشر إلى فرع main نهائياً (ممنوع git push origin main).
2. ممنوع تشغيل أي أوامر تدميرية مثل: (git reset --hard) أو (git push --force).
3. لا تعدل أي ملف خارج نطاق المهمة المسندة إليك لمنع التعارضات مع زملائك.
4. ممنوع منعاً باتاً رفع أو عمل Commit لأي ملف يحتوي مفاتيح سرية (.env).

🎨 5. تنسيق الكود قبل الالتزام (Formatting):
قبل عمل أي commit، يجب تنسيق الكود لضمان اجتياز الفحص الآلي (CI):
- كود بايثون: نفّذ (black .) و (ruff check . --fix).
- كود الواجهات (Frontend/Admin): نفّذ (npx prettier --write .) و (npm run lint).

📝 6. صيغة رسائل الالتزام (Commit Conventions):
اكتب رسائل واضحة ومحددة بالصيغة القياسية:
git commit -m "feat(scope): وصف مختصر للتعديل [by اسمك]"
git commit -m "fix(scope): وصف مختصر للإصلاح [by اسمك]"

مثال:
git commit -m "feat(booking): add slot capacity counter [by ali]"

🚀 7. رفع التعديلات وفتح طلب دمج (Push & Pull Request):
بعد الانتهاء من العمل وتجربته محلياً:
git push -u origin feature/[اسم-الميزة]-[اسمك]

ثم توجه لرابط المستودع على GitHub:
https://github.com/Alhaking1/medical-clinic-system
واضغط على (Compare & pull request) لفتح طلب دمج باتجاه فرع main واطلب مراجعة المشرف.

🔄 8. في حال تأخر فرعك عن التحديثات المدمجة في main:
git checkout feature/[اسم-الميزة]-[اسمك]
git pull origin main --rebase

⚔️ 9. حل التعارضات (Conflict Resolution via VS Code):
إذا ظهر لك تعارض (Merge Conflict):
1. افتح المشروع في Visual Studio Code.
2. ستظهر الملفات المتعارضة باللون الأحمر.
3. اختر (Accept Current Change) لتعديلك، أو (Accept Incoming Change) لتعديل main، أو ادمجهما معاً.
4. بعد حل التعارض:
   git add <الملفات-المعدلة>
   git rebase --continue
   git push --force-with-lease origin feature/[اسم-الميزة]-[اسمك]

📘 للمزيد من التفاصيل، راجع دليل العمل المرفق في المشروع:
TEAM_WORKFLOW.md
═══════════════════════════════════════════════════════════════════════════
