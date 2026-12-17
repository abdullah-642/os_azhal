<div dir="rtl">

# OS azhal — محاكي أزهل

محاكي أندرويد لويندوز بهيئة هاتف حديث وواجهة زجاجية داكنة بهوية **أزهل**: إطار تيتانيوم بزوايا squircle، نظام عربي كامل، شاشة إقلاع بشعار أزهل، وتطبيق منصة أزهل مثبّت جاهزاً. يعمل فوق Android Emulator الرسمي، ويُثبَّت بأمر واحد.

<p align="center">
  <img src="docs/preview.png" width="300" alt="الشاشة الرئيسية في OS azhal">
  &nbsp;&nbsp;
  <img src="docs/boot.png" width="300" alt="شاشة الإقلاع بشعار أزهل">
</p>

## المميزات

| | |
|---|---|
| **الإطار** | هاتف 804×1748 بإطار تيتانيوم نحيف، حواف متساوية، زوايا superellipse، وجزيرة كاميرا عائمة |
| **الواجهة** | شاشة رئيسية زجاجية داكنة: شبكة 4×6، Dock زجاجي، مجلدات، بحث في التطبيقات، ودجت بطارية |
| **الأيقونات** | حزمة أيقونات أزهل مرسومة بالكود للتطبيقات الأساسية، وقناع squircle موحّد مع حافة ضوئية لبقية التطبيقات |
| **العربية** | النظام عربي RTL بأرقام عربية (٠١٢٣) في الساعة والشارات |
| **الإشعارات** | شارات حمراء على الأيقونات بعدد الإشعارات الفعلي |
| **النظام** | اسم الجهاز والطراز `OS azhal Pro Max`، رقم الإصدار `OS azhal 1.0`، وشاشة إقلاع بشعار أزهل |
| **منصة أزهل** | تطبيق «أزهل» يفتح [azhal.io](https://azhal.io) كتطبيق مستقل |
| **الخفة** | دقة خفيفة، تسريع GPU، حركات مختصرة، 2.5GB ذاكرة للجهاز الافتراضي، ونافذة تُضبط تلقائياً على مقاس شاشتك |

## التثبيت عبر Claude Code أو Codex (الأسهل)

افتح [Claude Code](https://claude.com/claude-code) أو Codex على ويندوز، والصق هذا الطلب كما هو:

```text
ثبّت لي محاكي OS azhal من المستودع https://github.com/abdullah-642/os_azhal

1. تأكد أن Android SDK موجود (المسار المعتاد %LOCALAPPDATA%\Android\Sdk) وفيه emulator و platform-tools و cmdline-tools. إن لم يكن موجوداً فأخبرني أن أثبّت Android Studio أولاً وتوقف.
2. نزّل صورة النظام بالأمر:
   sdkmanager "system-images;android-36.1;google_apis;x86_64"
3. انسخ المستودع إلى مجلد التنزيلات:
   git clone https://github.com/abdullah-642/os_azhal
4. من داخل المجلد شغّل:
   powershell -ExecutionPolicy Bypass -File .\start.ps1
   وانتظر حتى يطبع "OS azhal Pro Max is running". أول تشغيل يأخذ نحو عشر دقائق لأنه ينشئ الجهاز ويهيّئه ويعيد تشغيل أندرويد.
5. اقرأ README.md في المستودع إن واجهت أي خطأ، وأخبرني بالنتيجة.
```

المساعد سينفّذ الخطوات ويخبرك عند ظهور الهاتف على الشاشة.

## التثبيت اليدوي

**المتطلبات**

- Windows 10 أو 11 مع تفعيل Virtualization في BIOS
- [Android Studio](https://developer.android.com/studio) (يثبّت Android SDK والمحاكي)
- نحو 8GB مساحة حرة، ويُفضّل 16GB ذاكرة

**الخطوات**

1. من Android Studio افتح **SDK Manager** وثبّت من تبويب SDK Tools: `Android Emulator` و `Android SDK Command-line Tools`.
2. نزّل صورة النظام (نحو 1.9GB). هذه الصورة بالذات هي التي تسمح باسم النظام وشاشة الإقلاع:

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" "system-images;android-36.1;google_apis;x86_64"
   ```

3. انسخ المستودع:

   ```powershell
   git clone https://github.com/abdullah-642/os_azhal
   ```

4. انقر مرتين على **`Start-Azhal.bat`** داخل المجلد، أو:

   ```powershell
   powershell -ExecutionPolicy Bypass -File .\start.ps1
   ```

أول تشغيل ينشئ الجهاز `OS_azhal`، يثبّت الواجهة وتطبيق أزهل والخلفيات، يسمّي النظام، يضع شاشة الإقلاع، ثم يعيد تشغيل أندرويد (نحو عشر دقائق). بعدها يفتح في أقل من دقيقة.

لا تحتاج Python ولا JDK للتشغيل: ملفا APK وكل الصور جاهزة في المستودع.

## الاستخدام

- **سحب يمين ويسار**: التنقل بين الصفحات
- **سحب للأسفل**: لوحة الإشعارات
- **زر «بحث»**: البحث في التطبيقات
- **ضغط مطوّل على أيقونة**: معلومات التطبيق، الحذف، النقل إلى مجلد
- **ضغط مطوّل على مجلد**: إعادة التسمية أو الحذف

## أوامر إضافية

```powershell
.\install.ps1 -Reset               # إعادة الجهاز لحالته الأولى (يمسح بياناته)
.\install.ps1 -HighPerformanceGpu  # تشغيل المحاكي على كرت الشاشة القوي في اللابتوب
.\start.ps1 -QuickBoot             # الاستعادة من snapshot بدل الإقلاع الكامل
.\tools\provision.ps1              # إعادة تطبيق الشاشة الرئيسية والخلفيات والإعدادات
.\tools\brand-system.ps1           # إعادة تطبيق اسم النظام وشاشة الإقلاع
```

## حل المشكلات

- **`Android SDK with the emulator was not found`**: ثبّت Android Studio، أو اضبط المتغير `ANDROID_HOME` على مسار الـ SDK.
- **`No x86_64 system image is installed`**: نفّذ الخطوة 2 من التثبيت اليدوي.
- **المحاكي بطيء أو لا يقلع**: فعّل Virtualization في BIOS، وأغلق البرامج الثقيلة (يحتاج نحو 4GB ذاكرة حرة)، وجرّب `.\install.ps1 -HighPerformanceGpu`.
- **الاسم أو شاشة الإقلاع لم يتغيّرا**: الجهاز أُنشئ على صورة Google Play. نزّل صورة Google APIs ثم `.\install.ps1 -Reset` ثم `.\start.ps1`.
- **الواجهة بقيت إنجليزية**: اللغة تُقرأ عند الإقلاع؛ أغلق المحاكي وشغّله مرة ثانية.

## حدود معروفة

- شعار Android الثابت الذي يظهر لثوانٍ قبل شاشة الإقلاع جزء من المحاكي نفسه ولا يتغيّر.
- شريط الحالة المخصّص يظهر في الشاشة الرئيسية؛ داخل التطبيقات يظهر شريط أندرويد الأصلي.
- صورة Google APIs لا تحتوي متجر Play (خدمات Google موجودة).
- يعمل على ويندوز فقط؛ السكربتات مكتوبة بـ PowerShell.

## التعديل وإعادة البناء

```powershell
python tools\gen_assets.py   # إعادة توليد الإطار والخلفيات وشاشة الإقلاع والأيقونات (يحتاج Pillow)
.\tools\build-apps.ps1       # بناء ملفي APK (يحتاج JDK 11+ و Android build-tools)
```

- اسم النظام: `AzhalName` في `tools/common.ps1`
- رابط المنصة: الثابت `HOME` في `apps/azhal-web/src/io/azhal/app/MainActivity.java`
- الشاشة الرئيسية: `apps/launcher/src/io/azhal/launcher/Home.java`
- مقاس الجهاز والإطار: أعلى ملف `tools/gen_assets.py`

## هيكل المجلد

```
Start-Azhal.bat      تشغيل بنقرة
install.ps1          إنشاء الجهاز الافتراضي
start.ps1            تشغيل + تهيئة أول مرة
skin/azhal_phone     إطار الجهاز
wallpaper/           الخلفيات بدقة كاملة
boot/                شاشة الإقلاع (bootanimation.zip)
brand/               شعارات أزهل المستخدمة
apps/                الكود المصدري للتطبيقين
apks/                التطبيقان جاهزان للتثبيت
tools/               سكربتات البناء والتوليد والتهيئة
```

## كيف يعمل

**الإطار والزوايا**

<p align="center"><img src="docs/corners-before-after.png" width="640" alt="الأركان قبل وبعد"></p>

- يُولَّد الإطار كاملاً من `tools/gen_assets.py` (يُرسم بدقة 4x ثم يُصغَّر). الشاشة 804×1748 والإطار 860×1796: حافة سوداء 10px ومعدن 14px بسماكة واحدة على الجهات الأربع.
- المحاكي يرسم الشاشة مستطيلاً دائماً، لذلك يغطّي `mask.png` أركان المستطيل ببكسلات الإطار نفسه، ويقصّ النظام محتواه بالمنحنى ذاته عبر `cmd statusbar screen-decor` عند كل تشغيل.

**الواجهة الزجاجية**

- `Glass.java` مكوّن واحد لكل الأسطح الزجاجية: تعبئة داكنة شفافة فوق blur (Android 12+)، حافة ضوئية 1dp، وانكسار AGSL اختياري (Android 13+).
- `IconPack.java` يرسم أيقونات أزهل بالكود، و`Home.java` يضع بقية الأيقونات فوق لوح متدرّج بلونها داخل قناع squircle.
- `StatusRow.java` شريط الحالة في الشاشة الرئيسية، و`Notes.java` يعدّ الإشعارات للشارات.

**اسم النظام وشاشة الإقلاع**

- `tools/brand-system.ps1` يعدّل `build.prop` ويضع `boot/bootanimation.zip` في `/product/media` (النسخ الأصلية تبقى بجانبها بلاحقة `.azhal-orig`). يحتاج تشغيلاً بـ `-writable-system`، و`start.ps1` يفعل ذلك تلقائياً.

## الحقوق

شعار أزهل وهويته البصرية ملك لمنصة [أزهل](https://azhal.io). المشروع غير تابع لـ Google؛ Android علامة تجارية لـ Google LLC. أيقونات تطبيقات Google الظاهرة في الصور تأتي من صورة النظام نفسها وليست ضمن هذا المستودع.

</div>
