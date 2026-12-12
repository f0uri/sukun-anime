# قائمة شروط بناء أي تطبيق أندرويد بدون فشل

> هذه القائمة وُلدت من أخطاء حقيقية وقعنا فيها أثناء بناء تطبيقات أندرويد، ومحدّثة ببحث معمّق (2026-12-06) في الوثائق الرسمية (Android Developers، Gradle، Kotlin، GitHub Actions) ومصادر أخرى — كل بند فيها سببه فشل موثّق. تُرفق هذه القائمة مع تعليمات أي تطبيق جديد، ويجب التحقق من كل بند قبل البناء — فقط الشروط التي يجب اتباعها، حتى لا تتكرر نفس الأخطاء.

## 1. القواعد العامة لكل تطبيق

- **لغة البناء:** تطبيقات أندرويد الأصلية بـ Kotlin وليس Flutter (إلا التطبيقات المبنية أصلاً بـ Flutter فتبقى كما هي).
- **OTA دائماً:** في كل تطبيق، أضف تحديثات داخل التطبيق (OTA) — فحص GitHub Releases عند الإطلاق ومقارنة versionCode، وتثبيت التحديث داخل التطبيق. لا تبنِ تطبيقاً بدون OTA إلا إذا قال هو غير ذلك.
- **التصميم أولاً:** أظهر التصميم/المعاينة قبل الدفع أو الدمج، واحصل على موافقته قبل أي تغيير في الواجهة. لا تدمج PR ولا تفتح PR حتى يوافق.
- **لا تدّعِ الاكتمال بدون اختبار:** فحص الكود وحده ليس تحققاً — اختبار هاتفه هو الدليل الوحيد على أن البناء يعمل. لا تقدّم فحصاً برمجياً على أنه "تم التحقق منه".
- **تحقق بنفسك من الحالة البعيدة:** تحقق من ملفات الفرع وصفحات PR بنفسك قبل الادعاء؛ المستودعات تتحرك بسرعة، والنسخ المحلية تصبح قديمة. لا تعتمد على ادعاءات الوكيل.
- **الوكيل:** اختر المستودع صراحة + اضغط "chat" للوصول إلى الوكيل؛ تحقق من الاثنين بإعادة قراءة المحادثة. قراءات الصفحة قد تكون قديمة — لا تستنتج فشل الإرسال من قراءة واحدة. أرسل رسالة واحدة كاملة في مرة واحدة، لا أجزاء متفرقة.
- **رسائل الوكيل لا تبقى إلا إذا كان الوكيل خاملاً:** أي رسالة تُرسل أثناء توليد الوكيل تظهر مباشرة ثم **تختفي من المحادثة المحفوظة** ولا يتصرف عليها الوكيل أبداً (موثّق مرتين 2026-12-06). انتظر حتى يتوقف الوكيل تماماً (لا مؤشر "Working…" ولا زر "Stop generating") ثم أرسل — وتأكد بعدها بإعادة تحميل الصفحة أن الرسالة بقيت في المحادثة.
- **موصّل GitHub لا يستطيع كتابة ملفات workflow:** أي تعديل على `.github/workflows/` عبر الموصّل يفشل بـ 403 «Resource not accessible by integration». عدّل ملفات workflow عبر المتصفح المسجّل (واجهة الويب) أو عبر مسار git الخاص بالوكيل. أما الملفات العادية (مثل `app/build.gradle.kts`) فتعمل عبر الموصّل — استخدم `create_or_update_file` مع SHA الحالي للملف، فهذا يحمي من الكتابة فوق دمج متزامن من الوكيل (يفشل بـ 409 بدل الكتابة الصامتة فوقه).
- **الموافقات:** لا "Always allow" على بطاقات موافقة GitHub؛ فضّل طريق الرفع عبر المتصفح المسجّل. اجمع طلبات الموافقة لتقليل عددها.
- **القيم الطويلة:** لا تكتب قيمة طويلة (base64، معرّفات طويلة) يدوياً أبداً — اجعل أمراً/سكريبت يقرأها من الملف.
- **المستودعات العامة:** المستودعات التي تعتمد على روابط عامة للـ OTA أو للـ kill-switch تبقى PUBLIC — تحويلها إلى خاصة يكسر التحديثات.
- **حدّد وجهة التوزيع صراحة قبل البناء:** Google Play أم GitHub Releases/OTA فقط — لأن Play يرفض targetSdk أقل من 36 منذ 31 آب 2026، بينما OTA يقبل 35. سجّل القرار مع التطبيق حتى لا يفاجئك رفع لاحق إلى Play.

## 2. إعدادات المشروع (Gradle) — شروط البناء

- **المجموعتان الذهبيتان — لا تخلطهما أبداً:**
  - **المجموعة A:** AGP 8.7.x + Gradle 8.9 + JDK 17 + compileSdk/targetSdk 35 + minSdk 26.
  - **المجموعة B:** AGP ‎≥8.9.1 + Gradle ‎≥8.11.1 + JDK 17 + compileSdk/targetSdk 36 + minSdk 26.
  - AGP 8.7 أقصى API له هو 35؛ compileSdk 36 يحتاج AGP ‎≥8.9.1 (وثائق رسمية). لا ترفع إصداراً واحداً وحده أبداً — ارفع المجموعة كاملة.
- **إذا طلبت مكتبة compileSdk أعلى، اخفض إصدار المكتبة أولاً بدل رفع compileSdk** — إذا كان الإصدار الأعلى من المنصة غير متوفر. مثال موثّق (2026-12-06): Coil 3.6.3 تطلب compileSdk 37 لكن منصة `platforms;android-37` **غير موجودة أصلاً** في مستودع Google الرسمي (صفر نتيجة في repository2-1.xml) — الحل كان خفض Coil إلى 3.5.0 (تطلب 36 فقط) **مع المجموعة B كاملة** (AGP 8.9.1 + Gradle 8.11.1)، لا رفع compileSdk وحده.
- **تحقق قبل أن تصدّق:** الحد الأدنى لـ compileSdk في أي مكتبة يُعرف من ملف AAR نفسه — نزّل الـ AAR من Maven Central واقرأ `META-INF/com/android/build/gradle/aar-metadata.properties` (حقل `minCompileSdk`). وتأكد أن إصدار الاعتماد موجود فعلاً في Maven Central قبل تصديق أي خطأ يذكره. وتأكد أن حزمة المنصة/أدوات البناء موجودة في مستودع SDK (`https://dl.google.com/android/repository/repository2-1.xml`) قبل محاولة تثبيتها.
- **بعد كل رفع إصدار اعتماد:** شغّل `./gradlew :app:checkDebugAarMetadata` و `:app:checkDebugDuplicateClasses` — يجب أن يكونا أخضرين. `compileSdk` يجب أن يكون ≥ أكبر `minCompileSdk` في كل الاعتماديات. لا تستخدم `android.experimental.disableCompileSdkChecks=true` إلا كاستثناء موثّق ومؤقت.
- **Kotlin مثبّت كاملاً:** ثبّت Kotlin + Compose Compiler + KSP كمجموعة واحدة في `libs.versions.toml`. **Kotlin ‎≥2.0:** طبّق `org.jetbrains.kotlin.plugin.compose` بنفس إصدار Kotlin بالضبط في الجذر (`apply false`) وفي كل وحدة Compose، واحذف `composeOptions.kotlinCompilerExtensionVersion`. **Kotlin 1.9:** لا تطلب ذلك الـ plugin (لا يوجد إصدار 1.9 منه) — استخدم جدول التوافق الرسمي (مثال: 1.9.25 ↔ 1.5.15). لا تستخدم `suppressKotlinVersionCompatibilityCheck` أبداً — يخفي التحذير ويفشل لاحقاً بلا رقم سطر. **KSP:** إصداره يشارك بادئة إصدار Kotlin؛ ارفع Kotlin و KSP معاً.
- **هدف JVM واحد = 17 في كل مكان:** `compileOptions { sourceCompatibility = VERSION_17; targetCompatibility = VERSION_17 }` + `kotlin { jvmToolchain(17) }`. لا تترك `VERSION_1_8` في أي وحدة.
- **Compose BOM فقط:** أعلن مصنوعات Compose **بدون إصدارات** مع BOM؛ لا تثبّت إصدارات فردية لـ compose-ui/foundation/material3 بجانب BOM.
- **BuildConfig:** AGP 8 يعطّل `buildConfig` افتراضياً — إذا استخدم الكود `BuildConfig` فاضبط `buildFeatures { buildConfig = true }` صراحة، وإلا احذف كل مراجع `BuildConfig`.
- **Lint يفشل البناء من AGP 8.7:** شغّل `./gradlew lintDebug` (أو `lintRelease`) في CI قبل التجميع؛ أصلح الفحص المسمّى أو اكبته في الـ baseline — لا تعطّل lint كلياً.
- **ثبّت كل الإصدارات في `libs.versions.toml`** — لا `+` ولا `latest.*` أبداً. أعلن كل المستودعات مرة واحدة في `settings.gradle.kts` (`google()` أولاً ثم `mavenCentral()` ثم `gradlePluginPortal()`، + JitPack مقيّد بـ `content { includeGroup("com.github.TeamNewPipe") }`).
- **الأسماء متطابقة:** namespace = applicationId = package = مجلد المصدر.
- **gradle.properties:** `android.useAndroidX=true` + `android.nonTransitiveRClass=true` + `android.enableJetifier=true` + `org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8` + `kotlin.daemon.jvmargs=-Xmx2g`. مجموع الذاكرة (daemon + Kotlin + R8) يبقى تحت ~6GB — لا تضع `-Xmx7g`/`8g` أبداً.
- **لا gradlew ولا wrapper jar** — الـ workflow ينزّل Gradle بنفسه (حسب المجموعة الذهبية). احذف `local.properties` بعد فك الضغط؛ أزل CRLF من gradlew إن وُجد؛ `GRADLE_OPTS="-Xmx4096m"`؛ إعادة المحاولة بـ Gradle المثبّت عند فشل الـ wrapper. **وإذا كان المشروع يستخدم wrapper أصلاً:** التزم بكل ملفاته الأربعة (`gradlew`، `gradlew.bat`، `gradle-wrapper.properties`، `gradle-wrapper.jar`) ولا تعدّل `distributionUrl` يدوياً إلا إلى الإصدار المطابق من جدول AGP.
- **الملفات UTF-8**، والـ ZIP فيه الملفات في الجذر بدون مجلد ملفوف.
- **المستودعات:** google() + mavenCentral() فقط، + JitPack فقط عند الحاجة (NewPipe Extractor).
- **ثبّت الإصدارات:** Compose BOM 2024.10.01، activity-compose 1.9.3، core-ktx 1.13.1، Kotlin 2.0.21.
- **لا KSP / Hilt / Room** إلا للضرورة.
- **تعارضات الاعتماديات (Duplicate class):** إذا ظهر «Duplicate class» فاعتماديتان تجلبان نفس الصنف — شغّل `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` لتعرف المسارين، ثم استبعد/وحّد الإصدار (`exclude`/`resolutionStrategy.force`/`constraints`) وأعد البناء نظيفاً. لا تبقِ مكتبة في `libs/` وفي Maven معاً.
- **تعارض الملفات/META-INF:** إذا ظهر «2 files found with path 'META-INF/…'» أضف `packaging { resources { excludes += "META-INF/…" } }` أو `pickFirst` **للمسمّى فقط** بعد التأكد أن النسختين متطابقتان.
- **minSdk:** أبقِ `minSdk=26` (فوق متطلبات AndroidX الحالية: WorkManager 2.11 → 23، 2.12 → 24) **وأعد الفحص عند كل رفع AndroidX**؛ إذا طلبت مكتبة أكثر من 26 فارفع minSdk أو ثبّت المكتبة — لا تضف `tools:overrideLibrary` عشوائياً (يسكت الفحص وقد يعطّل وقت التشغيل).
- **OkHttp / coroutines:** ثبّت الإصدارين في الـ catalog؛ تحقق من شجرة الاعتماديات بعد إضافة Coil 3 (فـ `coil-network-okhttp` يجلب OkHttp الخاص به) — لا تخلط OkHttp 4.x و 5.x.
- **Desugaring — النصفان معاً:** `compileOptions { isCoreLibraryDesugaringEnabled = true }` **و** `dependencies { coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5") }` في وحدة التطبيق — النصف الواحد لا يكفي. **AGP 8.7 ⇒ desugar_jdk_libs 2.x.** إذا استخدم أي كود/مكتبة `java.nio.file.*` فاستخدم `desugar_jdk_libs_nio` بدل العادي. فعّل الـ flag والاعتماد في كل وحدة تلمس `java.time`/`stream`/`nio`. تحقق في CI أن `coreLibraryDesugaring(` موجود إذا كان الـ flag موجوداً.
- **عند خفض إصدار مكتبة، اخفض كل أجزائها معاً إلى نفس الإصدار** — وانتبه أن بعض الأجزاء ملف AAR (يفرض minCompileSdk) وبعضها ملف JAR عادي (لا يفرض شيئاً).
- **NewPipe Extractor:** ليس في Maven Central — JitPack فقط. **ثبّت hash commit كامل (40 حرفاً) لا tag** — JitPack يحذف الـ artifacts أحياناً والـ tag قد يتوقف عن الحل. مستودع JitPack يجب أن يكون في `settings.gradle.kts` (لا في `build.gradle.kts` للوحدة) عند تفعيل `FAIL_ON_PROJECT_REPOS`. لا تستخدم `-SNAPSHOT`/فرع لبناء release. خزّن الاعتماديات بـ `gradle/actions/setup-gradle` (أو cache بمفتاح يشمل `libs.versions.toml`)؛ وسخّن JitPack بفتح صفحة بناء الـ commit المثبّت قبل يوم الإصدار.

## 3. كود Kotlin / Compose — الأخطاء الشائعة (تحقق منها سطراً بسطراً)

- **Coil 3 — كل شيء بـ `coil3`:** الاستيراد الصحيح `coil3.compose.AsyncImage` وليس `coil.compose.AsyncImage` (هذا استيراد Coil 2)، والإحداثيات `io.coil-kt.coil3:*` لا `io.coil-kt:coil`. تحقق في CI بـ grep عن `import coil.` (بدون 3) وعن `io.coil-kt:coil` (بدون `.coil3`) — أي نتيجة تعني فشلاً.
- **Coil 3 — الصور الشبكية لا تعمل بدون عميل HTTP:** `coil-core` لم يعد يجلب صور الشبكة افتراضياً — **أضف `io.coil-kt.coil3:coil-network-okhttp:<نفس إصدار coil-compose>`** (أو `coil-network-ktor3` + محرك). نفس الإصدار لكل مصنوعات Coil 3. تحقق بصورة URL حقيقية، لا drawable محلي فقط.
- **Coil 3 — إعادة التسمية:** `Coil` ← `SingletonImageLoader` (`SingletonImageLoader.setSafe(…)`); `ImageLoaderFactory` على `Application` ← `SingletonImageLoader.Factory`; `AsyncImagePainter.state` أصبح `StateFlow` (`collectAsState()`); `ImageDecoderDecoder` ← `AnimatedImageDecoder`. بعد أي ترحيل Coil 2 ← 3 ابحث عن `Coil.` و `ImageLoaderFactory` و `respectCacheHeaders` (لم يعد محترماً افتراضياً) واحذفها.
- **Coil 3 — إصدار بيانات كوتلن الوصفية يجب أن يطابق المترجم (ينطبق على كل مكتبات كوتلن):** أي مكتبة مبنية ببيانات وصفية أحدث من مترجمك تنهار البناء بخطأ داخلي `FirIncompatibleClassExpressionChecker: source must not be null` أثناء `compileDebugKotlin` — والسجل يسمّي المكتبة المخالفة صراحةً («Module was compiled with an incompatible version of Kotlin. The binary version of its metadata is 2.2.0, expected version is 2.0.0»). موثّق 2026-12-06: Naghma — Coil 3.4.0 فشل مع Kotlin 2.0.21 وحتى 2.1.0؛ خفض Coil إلى 3.2.0 **لم يكفِ وحده** لأن **kotlinx-coroutines 1.11.0 مبني أيضاً ببيانات 2.2.0** — الحل الكامل كان coroutines 1.9.0 (بيانات 1.9.x). القاعدة: إما مكتبات ببيانات ≤ إصدار مترجمك (Coil ≤ 3.2.0 + coroutines ≤ 1.9.0 مع Kotlin 2.0.x)، أو ارفع Kotlin إلى 2.2.x (مع plugin compose بنفس الإصدار) إذا أردت المكتبات الحديثة. لا ترفع أي مكتبة كوتلن وحدها دون التحقق من إصدار بياناتها الوصفية — افحص رأس ملف `.kotlin_module` في الـ jar قبل الاعتماد عليه.
- **ML Kit — مصنوع واحد يطابق الـ API المستخدم، لا أكثر:** (1) Code Scanner (واجهة مفوّضة، بلا إذن كاميرا): `com.google.android.gms:play-services-code-scanner:16.1.0` + `com.google.mlkit.vision.codescanner.*` فقط. (2) Barcode Scanning المدمج: `com.google.mlkit:barcode-scanning:17.3.0` + `com.google.mlkit.vision.barcode.BarcodeScanning`. (3) غير المدمج (Play Services): `com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1`. لا تخلط (2) و (3)؛ ولا تستورد `com.google.android.gms.mlkit.vision.barcode.*` مع المدمج. **النموذج:** للنوعين غير المدمجين أضف في الـ Manifest `<meta-data android:name="com.google.mlkit.vision.DEPENDENCIES" android:value="barcode_ui"/>` للتسليم وقت التثبيت، أو اطلب الوحدة مسبقاً عبر `ModuleInstall`؛ واختبر على جهاز **بدون** النموذج منزّلاً مسبقاً.
- **Room:** طبّق `id("com.google.devtools.ksp")` في `plugins {}` **و** أعلن `ksp("androidx.room:room-compiler:<نفس إصدار room-runtime/room-ktx>")` — كل مصنوعات Room بإصدار واحد بالضبط. لا تخلط `kapt` و `ksp` لنفس المعالج. صدّر الـ schema: مع KSP `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` (أو Room Gradle plugin ‎≥2.6) والتزم بمجلد `schemas/`.
- **Paging 3 / WorkManager:** أعلن `paging-runtime` + `paging-compose` (لـ Compose) و `work-runtime-ktx` معاً؛ و Room + Paging يحتاج مصنوع `room-paging`.
- **APIs تجريبية:** أضف `@OptIn(...)` المحدد عند موضع الاستدعاء — لا كبت عام `@OptIn(ExperimentalApi::class)` يخفي الكسر المستقبلي؛ وثبّت BOM حتى لا يتغير توقيع API تجريبي تحتك.
- **ربط الموارد/الثيم:** كل `parent="…"` في `themes.xml` يجب أن يُحلّ: ثيم Material3 ⇒ مصنوع material3 (BOM) موجود؛ ثيم AppCompat ⇒ مصنوع appcompat موجود؛ لا آباء `android:style/Theme.*` مكتوبة يدوياً وقد أُزيلت. شغّل `./gradlew :app:mergeDebugResources` مبكراً لإظهار أخطاء AAPT.
- **KeyboardOptions:** استخدم `keyboardType = KeyboardType.Uri` مع `import androidx.compose.ui.text.input.KeyboardType` — لا يوجد `ImeType` في Compose.
- **clipboardManager:** `context.clipboardManager` يحتاج `import androidx.core.content.clipboardManager` (core-ktx).
- **NewPipe Downloader:** استخدم `Request.url()` و `httpMethod()` و `headers()` و `dataToSend()`، والباني `Response(code, message, headers, body, url)` بخمسة وسائط.
- **isCoreLibraryDesugaringEnabled:** يجب أن يكون **داخل `compileOptions {}` فقط** — وضعه في المستوى الأعلى داخل `android {}` يفشل إعداد Gradle قبل ترجمة أي كود Kotlin، فلا تنفع بعده أي إصلاحات في الكود.
- **الثيم:** الثيم الأب `android:style/Theme.Material.NoActionBar` (الثيم الخاطئ يكسر بناء أندرويد كاملاً).
- **الـ Manifest:** النشاط الرئيسي `exported = true`؛ بدون AppCompat. وكل مكوّن (`<activity>/<service>/<receiver>`) فيه `<intent-filter>` يجب أن يصرّح بـ `android:exported` — النشاط الرئيسي `true` وكل شيء آخر `false` إلا إذا كان تطبيق آخر يجب أن يبدأه. بعد كل رفع مكتبة أعد قراءة الـ Manifest المدمج (`app/build/intermediates/merged_manifests/debug/…/AndroidManifest.xml` + `manifest-merger-debug-report.txt`).
- **namespace:** كل وحدة أندرويد فيها `android { namespace = "<applicationId/package>" }` في `build.gradle.kts`؛ و `AndroidManifest.xml` **بدون** سمة `package="…"` (AGP 8 ألغاها كمصدر للـ namespace).
- **تعارض دمج الـ Manifest:** إذا تعارضت سمة (مثلاً `application@theme`) أضف `tools:replace="android:theme"` (أو `tools:remove=…`) على عنصر `<application>` **للسمة المتعارضة فقط** مع تعليق يسمّي المكتبة؛ وافحص تقرير الدمج بعد كل رفع مكتبة.
- **الأذونات الصامتة:** أعلن `<uses-permission android:name="android.permission.INTERNET"/>` في manifest التطبيق (المكتبات لا تضيفه موثوقاً) وتأكد أنه في الـ Manifest المدمج. وخدمة foreground (targetSdk 34+) تحتاج `android:foregroundServiceType` + إذن `FOREGROUND_SERVICE_<type>` المطابق. و `POST_NOTIFICATIONS` إذن وقت تشغيل من API 33 — اطلبه خلف بوابة API 33.
- **استيرادات صريحة**، ولا experimental APIs.

## 4. ملف الـ workflow (`.github/workflows/build.yml`)

- يعمل على push إلى main + pull_request.
- JDK 17 Temurin + Gradle حسب المجموعة الذهبية.
- **ممنوع `continue-on-error: true` في خطوة البناء أبداً** — يخفي الخطأ الحقيقي ويظهر "success" بدون APK. تحقق في CI بـ `grep -rn continue-on-error .github/workflows/` — لا `continue-on-error` على أي خطوة بناء/اختبار/توقيع/رفع في وظيفة مطلوبة. خطوات التشخيص التي يجب أن تعمل بعد الفشل تستخدم `if: failure()` / `if: always()` على خطوة **الرفع** فقط، مع بقاء خطوة البناء فاشلة؛ أو خطوة أخيرة `if: failure() || steps.<id>.outcome == 'failure'` ← `exit 1`.
- **احفظ سجل البناء** (`tee /tmp/build.log`) وأظهر الأخطاء عبر `::error::` أو ارفع السجل كـ artifact — لأن سجلات Actions لا يمكن قراءتها بدون صلاحيات admin، وبدون السجل يبقى الإصلاح تخميناً.
- **تثبيت SDK على الـ runner — قواعد 2026-12-06:** **لا تستخدم `android-actions/setup-android@v3` بدون `packages` أبداً** — Google أزالت حزمة `tools` القديمة في 2026-09-15 فتفشل كل تشغيلة بـ «Failed to find package 'tools'». استخدم `android-actions/setup-android@v4` (‎≥4.0.4، والأفضل تثبيته بالـ SHA `be39fa834029ff78f1a44aa3bb0819b8fc2bd8fd`) أو v3 مع `packages` صريح. **لا تستخدم `packages: |` متعدد الأسطر** — الأكشن يمرّر السطرين كاسم حزمة واحدة (فيه سطر جديد في الوسط) فيفشل بـ «Failed to find package 'platforms;android-36 build-tools;36.0.0'» حتى لو كانت الحزم موجودة. مرّر الحزم كسلسلة واحدة مفصولة بمسافات: `packages: "platform-tools platforms;android-<compileSdk> build-tools;<ver>"` (مثال: `platforms;android-35 build-tools;35.0.0` للمجموعة A، و `android-36`/`36.0.0` للمجموعة B). **لا تعتمد على ما هو مثبّت مسبقاً** — تحقق بـ `sdkmanager --list_installed` / `ls $ANDROID_HOME/platforms`. طابق `build-tools` مع AGP (8.7 ← 34.0.0 كحد أدنى؛ 35.0.0 هو الزوج المطابق لـ compileSdk 35). لا تعتمد على المسار `$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager` — مجلد `latest` قد لا يوجد (على الـ runner كان المجلد الفعلي `22.0`)؛ ثبّت cmdline-tools حديث (‎≥20.0) عبر إدخال `cmdline-tools-version` في الأكشن، أو أوجد sdkmanager ديناميكياً (`find "$ANDROID_HOME/cmdline-tools" -name sdkmanager`).
- **التراخيص:** اقبلها غير تفاعلياً عبر الأكشن أو بكتابة ملفات hash؛ **لا تمرّر `yes` إلى sdkmanager مع `pipefail`** — `yes` يموت بـ EPIPE عند خروج sdkmanager أولاً فيصبح كود خروج الخطوة فاشلاً بعد نجاح التنزيل.
- **`ANDROID_HOME` / `ANDROID_SDK_ROOT`:** عيّنها عبر `$GITHUB_ENV` / `$GITHUB_PATH` (أو عبر أكشن الإعداد) لا عبر `export` عادٍ — كل خطوة `run` صدفة جديدة و `export` لا يبقى للخطوة التالية. لا تلتزم بـ `local.properties`؛ على runners أوبونتو الـ SDK في `/usr/local/lib/android/sdk`. أضف مجلد build-tools إلى `$GITHUB_PATH` إذا استدعيت `aidl`/`apksigner` مباشرة. **`aidl` يعيش في `build-tools/<ver>/`** — لا يفيد `apt-get install aidl` أبداً.
- **JDK في CI:** ثبّت `actions/setup-java@v4` بـ `distribution: temurin, java-version: 17`؛ وتأكد أن `./gradlew --version` يظهر JVM 17 قبل البناء؛ لا تضع `org.gradle.java.home` على JDK قديم؛ وشغّل `./gradlew --stop` بعد أي تغيير JDK.
- **`gradlew`:** يجب أن يظهر `git ls-files -s gradlew` القيمة `100755`. أصلحه بـ `git update-index --chmod=+x gradlew` والتزم به؛ **و** أضف خطوة احتياط في الـ workflow `run: chmod +x ./gradlew` قبل أول استدعاء Gradle. أضف `.gitattributes`: `gradlew text eol=lf`، `*.sh text eol=lf`، `* text=auto eol=lf`. **126 = غير قابل للتنفيذ، 127 = غير موجود / مفسّر خاطئ (CRLF)** — شخّص بالكود.
- **مهمة بناء صريحة:** ابنِ بـ `./gradlew assembleDebug` (APK debug) أو `assembleRelease` (APK release) أو `bundleRelease` (AAB) — **لا `./gradlew build` وحده** فهو يترجم ويختبر لكنه لا ينتج APK موثوقاً. ثم تأكد من وجود الملف (`ls -la app/build/outputs/apk/release/` + `test -f …`) **قبل** الرفع؛ واجعل مسار الرفع دقيقاً (`app/build/outputs/apk/release/app-release.apk`، و AAB: `app/build/outputs/bundle/release/app-release.aab`).
- **عند فشل البناء:** اقرأ سجل خطوة الفشل نفسها مباشرة — ذيل السجل قد تطغى عليه تحذيرات التنظيف اللاحقة فتخفي السبب. وحدّد **أي خطوة** فشلت أولاً (خطوة التثبيت أم خطوة البناء) — فالخطأ في خطوة التثبيت يعني مشكلة في الحزم/الأكشن، لا في الكود.
- **قراءة السجل:** سجلات وظائف Actions عبر API تحتاج صلاحيات admin (403 بدونها) — اقرأ سجل خطوة الفشل عبر المتصفح المسجّل. لكن jobs API (نتائج الخطوات) و annotations الخاصة بـ check-run تعمل بدون مصادقة — استخدمها لمعرفة أي خطوة فشلت بالضبط قبل التخمين.
- **لا تبنِ محلياً على هذا الجهاز:** مصافحة Gradle daemon تفشل دائماً هنا («Could not receive a message from the daemon») — البناءات المحلية مستحيلة؛ خذ الخطأ الحقيقي من سجل CI عبر المتصفح المسجّل، لا من محاولة بناء محلية.
- **صلاحيات الـ Release:** أضف على مستوى الـ workflow/الوظيفة `permissions: contents: write` (وفقط ذلك، + `actions: read` عند الحاجة) — بدونها تفشل خطوة إنشاء الـ Release بـ «Resource not accessible by integration» رغم نجاح البناء. وتأكد أن الـ tag يطابق نمط الـ trigger (`v*` مقابل `1.0`) وأن `files:` هو المسار الدقيق.
- **`actions/checkout`:** إذا كان versionCode/versionName مشتقاً من وسوم git فاضبط `fetch-depth: 0` — الافتراضي (1) لا يجلب الوسوم/التاريخ.
- **الكاش:** استخدم `gradle/actions/setup-gradle` (واعٍ بالكاش) أو `actions/cache` على `~/.gradle/caches` + `~/.gradle/wrapper` بمفتاح يشمل `hashFiles('**/*.gradle*', '**/gradle-wrapper.properties', 'gradle/libs.versions.toml')` — مفتاح يتجاهل الـ catalog يعيد كاشاً قديماً بعد رفع الاعتماديات. عند الشك اكسر الكاش (غيّر بادئة المفتاح) بدل تصحيح كاش قديم. وبعد أي رفع toolchain: `./gradlew --stop; ./gradlew clean` محلياً.
- **UTF-8:** ضع `-Dfile.encoding=UTF-8` في `org.gradle.jvmargs` **و** `compileOptions { encoding = "UTF-8" }` (أو `tasks.withType<JavaCompile> { options.encoding = "UTF-8" }`)؛ واضبط `LANG=C.UTF-8` في بيئة الـ workflow.
- **مهلة:** اضبط `timeout-minutes: 30` على الوظيفة — التشغيلة المعلقة تفشل بصوت عالٍ بدل حرق 6 ساعات صامتة (الافتراضي).
- **`actions/upload-artifact@v4` مثبّت** (v3 مهمل)؛ استخدم مسار ملف دقيقاً مع `ls`/`test -f` قبله — glob بلا تطابق يحذّر فقط ولا يفشل.
- **خطوة Release:** `softprops/action-gh-release@v2`، tag مثل `v1.0.0`، الملف `app/build/outputs/apk/debug/app-debug.apk`، وتعمل فقط على push.
- **التوقيع (keystore):** أنشئ JKS حقيقي (RSA 2048، 10,000 يوم) — أول bundle كان PKCS12 غير صالح وفشل. الأسرار الأربعة: ANDROID_KEYSTORE_BASE64، ANDROID_STORE_PASSWORD، ANDROID_KEY_ALIAS، ANDROID_KEY_PASSWORD. كلمة مرور المتجر = كلمة مرور المفتاح، وقيمتها في ملفها فقط (chmod 600) وليس في الشات. **اضبط أسرار الـ keystore قبل أول إصدار** وإلا لن تُثبَّت التحديثات فوق النسخ الموجودة.
- **التوقيع للإنتاج يحتاج أيضاً متغير رابط الـ API الحقيقي** (مثل ANDROID_API_BASE_URL) — بدونه تبقى البناءات موقّعة بمفتاح تحقق مؤقت.
- **تحقق من الـ keystore قبل البناء:** جرّب محلياً أولاً `keytool -list -v -keystore <file> -alias <alias>` بكلمات المرور نفسها التي سيستخدمها Gradle. خزّن الـ keystore كـ secret base64 **في سطر واحد** (`base64 -w 0`)، وفكّه بـ `base64 -d` في CI، وتأكد من SHA-256 للملف المفكوك / `keytool -list` في الـ workflow قبل البناء.
- **الأسرار الأربعة مميزة ومسمّاة:** `KEYSTORE_BASE64`، `KEYSTORE_PASSWORD`، `KEY_ALIAS`، `KEY_PASSWORD`. **لـ PKCS12 اجعل `KEY_PASSWORD` = `KEYSTORE_PASSWORD`؛ ولـ JKS أبقهما كما أُنشئا.** سجّل نوع الـ keystore (JKS مقابل PKCS12) بجانب الأسرار.
- **أنشئ الـ keystore صراحة بـ `-storetype JKS`** إذا كان البناء يتوقع JKS (فـ `keytool` على JDK 17 ينشئ PKCS12 افتراضياً)؛ لا تعيد ترميز secret base64 أصلاً؛ وتأكد أن حجم الملف المفكوك يطابق الأصل.
- **فكّ الـ keystore إلى مسار ثابت** (مثلاً `app/keystore.jks`، في `.gitignore`)، واضبط `storeFile = file("keystore.jks")` نسبة إلى وحدة التطبيق، وتأكد أن `keytool -list -keystore … -alias $ALIAS` ينجح **قبل** `./gradlew`.
- **لا fallback للـ debug في الـ release:** `signingConfig` للـ release يجب أن يشير إلى keystore الـ release، والبناء يجب أن يفشل سريعاً إذا غابت مواد التوقيع — لا `signingConfig = signingConfigs.debug` للـ release. تأكد أن اسم الخرج `app-release.apk` (لا `*-unsigned.apk`) وشغّل `apksigner verify --verbose` عليه في CI.
- **قارن البصمة قبل الرفع إلى Play:** `keytool -printcert -jarfile app-release.aab` SHA-1 مقابل بصمة مفتاح الرفع المتوقعة في Play Console — قبل الرفع. احتفظ بـ keystore قانوني واحد (نسخة احتياطية دون اتصال) ولا تعيد إنشاءه أبداً. إذا ضاع مفتاح الرفع و Play App Signing مفعّل فاطلب إعادة تعيين مفتاح الرفع في Play Console.
- **الأسرار غير متاحة لـ PRs من forks:** قيّد وظيفة الـ release الموقعة بـ `github.event_name != 'pull_request' || github.event.pull_request.head.repo.full_name == github.repository` (أو ابنِ بدون توقيع على fork PRs ووقّع فقط على `main`/الوسوم).
- **لا تلتزم بـ keystore أو كلمات مرور أبداً:** `.gitignore` للـ keystore و `key.properties`؛ الأسرار في GitHub Secrets فقط؛ ودوّرها إذا التزمت بها يوماً.

## 5. شروط عامة إضافية (من أخطاء فعلية)

- **تحقق من آخر حالة للفرع قبل إرسال أي إصلاح** — قد يكون الوكيل طبّقه أصلاً وحده.
- **المصادقة OAuth Device Flow تعمل أصلياً على الهاتف فقط** — GitHub يعيد 422 لـ device/code من الشبكات السحابية. رابط `https://github.com/login/device/code` صحيح — لا "تصلحه".
- **رمز الجلسة يجب حفظه** (تخزين دائم) وليس في الذاكرة فقط؛ TTL للجلسة 30 يوماً مع تجديد منزلق، وليس 24 ساعة — وإلا يطلب التطبيق كود التفعيل عند كل خروج.
- **الأيقونة:** احفظها مع المشروع وطبّقها في كل مسار (رفع/إعادة بناء)، وليس في الذاكرة فقط.
- **شاشة القفل:** لا تُظهر معرّف الجهاز أبداً؛ فشل الاتصال لا يُحسب ضمن محاولات الكود الخاطئ؛ قفل 30 ثانية بعد 5 أكواد خاطئة.
- **الإعدادات:** التزم بقائمة عناصر الإعدادات المتفق عليها بالضبط — لا تضف غيرها.
- **Cloudflare Worker:** Python urllib محظور (خطأ 1010) — استخدم curl. لا تنشر نسخة أكبر مختلفة من الـ Worker تحتاج أسراراً غير موجودة.
- **GitHub API بدون مصادقة محدود (60/ساعة)** على IP مشترك — استخدم raw.githubusercontent.com أو صفحات HTML.
- **تطبيق WebView:** `setJavaScriptEnabled(true)` + `setDomStorageEnabled(true)` إلزاميان.
- **وسوم الإصدار:** بصيغة ثابتة ومتسقة مع الـ OTA (مثال: `apk-v<versionCode>`)، وملف APK بنفس الاسم في كل إصدار.
- **المستودع PUBLIC ضروري للـ OTA** (جلب الـ manifest من رابط عام).
- **اعرض التصميم قبل الدمج** واحصل على الموافقة أولاً.
- **لا تدّعِ حكم أمان بدون مصدر بيانات حقيقي:** تحقق أن النطاق موجود فعلاً في قوائم السمعة؛ الفحص عبر Safe Browsing يحتاج مفتاح API؛ والفحوصات المشروطة بالموافقة يجب أن تكون مفعّلة افتراضياً وإلا فالحكم "آمن" بلا معنى.
- **لا تدمج التصميم المرفوض أبداً** — ادمج فقط التصميم الجديد المعتمد بعد التحقق منه.
- **لقطات الشاشة من الوكيل هي رسوم توضيحية للتصميم** وليست لقطات جهاز — لا تقدّمها على أنها اختبار هاتف.
- **منطق المعركة/اللعبة يتحكم فيه الخادم**، ولا تثق بالعميل أبداً.
- **لا دمج ولا PR حتى يوافق.**
- **عميل الشبكة (OkHttp):** يجب أن يحفظ ملفات تعريف الارتباط (cookie store) لتعمل المصادقة بالجلسات.
- **أسرار البوت:** رمز البوت Secret ومعرّف الشات Variable، والـ Variable يبقى أولاً في سلسلة الاحتياط. لا تغيّر طريقة تخزين الأسرار بعد الاتفاق عليها.
- **إذا كانت النسخة المحلية قديمة (STALE)** — لا تدفع فوق البعيد أبداً؛ اسحب آخر حالة أولاً.
- **لا تغلق PR ليس لك** — ولا تلمس عمل الوكيل الآخر.
- **إذا أُعلن أن تصميم الواجهة مجمّد، لا تغيّره.**
- **لا تضمّن جلسة أو بيانات اعتماد** في secret أو في البناء.
- **Kill switch:** عبر ملف تحكم بعيد (control.json)، مبني على معرّف الجهاز.
- **فشل التنزيل ≠ النسخ:** خطأ المُحلّل الخارجي HTTP 400 «No video found in response» لبعض الروابط — ليس مشكلة هاتف/شبكة؛ والاحتياطي موجود.
- **التسليم عبر OTA داخل التطبيق فقط** (إلا بطلب صريح).
- **حزمة التوقيع في مسارها فقط (chmod 600)**، والـ secret الخاص بها مطلوب قبل بناء الوسوم.
- **مزودات البريد:** الجلسة الميتة تعني إنشاء عنوان جديد تلقائياً؛ رسائل Gmail قد تصل فارغة — يلزم fallback صحيح للمحتوى الفارغ أو مزوّد يفسر Gmail.
- **لا تستخدم prompt قديماً برقم إصدار** — تحقق من حالة المستودع أولاً قبل كتابة أي prompt برقم إصدار.
- **R8 — ابنِ واختبر نسخة الـ release لا الـ debug فقط:** R8 يعمل فقط مع `minifyEnabled=true` (release) — debug أخضر لا يعني release أخضر. CI يجب أن يبني **ويختبر دخانياً** `assembleRelease`، لا debug فقط. احتفظ بـ `mapping.txt` كـ artifact في كل بناء release.
- **R8 — keep rules ضيقة لكل مكتبة reflection:** أضف `-keep` في `app/proguard-rules.pro` لكل مكتبة تعتمد على reflection (Gson، Room، WorkManager، ML Kit/Firebase، NewPipe Extractor)؛ وفضّل `-keepclassmembers` على `-keep` لحزمة كاملة. القواعد المطلوبة لهذه الحزمة:
  ```
  -keep class * extends androidx.room.RoomDatabase { <init>(); }
  -keepclassmembers class * extends androidx.work.InputMerger { <init>(); }
  -keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
  ```
  + قواعد NewPipe Extractor من README الخاص به (احتفظ بـ `org.schabi.newpipe.extractor.**`). استخدم Room ‎≥2.7 / WorkManager ‎≥2.10 / firebase-components ‎≥18.0.1 التي أصلحت مشكلة الـ constructor upstream؛ وفي الإصدارات الأقدم إضافة `<init>();` إلزامية.
- **R8 — اقرأ `missing_rules.txt`:** إذا فشل البناء في `minifyReleaseWithR8` فاقرأ `app/build/outputs/mapping/release/missing_rules.txt` وأضف بالضبط القواعد التي يسردها؛ لا تضف `-dontwarn **` شاملاً (يخفي أخطاء صنف مفقود حقيقية).
- **R8 — `shrinkResources`:** الموارد التي تُبحث بالاسم وقت التشغيل (أيقونة/صوت إشعار، drawable) تُحذف لأنها تبدو غير مستخدمة — احتفظ بها بـ `res/raw/keep.xml` (`tools:keep="@drawable/ic_notification,…"`)؛ واختبر الإشعارات/الأصوات في نسخة release صراحة.
- **R8 — ذاكرة:** R8 أكثر مهمة استهلاكاً للذاكرة؛ انظر قواعد الذاكرة في القسم 2/4. ولا تفعّل `android.enableR8.fullMode` إلا عمداً (أكثر عدوانية — مخاطر keep rules أكبر).
- **R8 — تتبع الأعطال:** ارفع `app/build/outputs/mapping/release/mapping.txt` كـ artifact في كل بناء release؛ واستخدم `retrace` معه لفك تشفير traces المعتمة.
- **versionCode — يزيد صراحة ولا يرجع أبداً:** عدد صحيح يزيد +1 مع كل رفع، بما فيه البناءات الداخلية/التجريبية؛ لا إعادة استخدام ولا إنقاص. التراجع يكون بشحن **الكود القديم** مع versionCode **أعلى** (اشحن للأمام). احتفظ به في مكان واحد (catalog/`build.gradle.kts`) وارفعه في نفس PR الإصدار.
- **versionCode — السقف:** أقل من 2,100,000,000 (سقف Play)؛ وتأكد منه في CI. مخططات التاريخ مثل `yyMMddHHmm` (مثال: 2611091530) تتجاوز السقف و `Int` في Kotlin (2,147,483,647) — استخدم مخططاً يناسب (مثال: `yyMMddNN` أو عدد صحيح متزايد ببساطة).
- **التوقيع نفسه لكل تحديث:** كل تحديث OTA/جانبي لنفس `applicationId` يجب أن يوقَّع بنفس مفتاح النسخة المثبتة — versionCode أعلى لا يساعد، فالتوقيعات تُفحص دائماً. تحقق بـ `apksigner verify` + مقارنة البصمة قبل التوزيع. إذا كان المفتاح خاطئاً فعلى المستخدمين إلغاء التثبيت (وفقدان البيانات) — لا إصلاح موضعي.
- **APK مقابل AAB:** `assembleRelease` ← APK (`app/build/outputs/apk/release/app-release.apk`) لـ GitHub Releases/OTA؛ `bundleRelease` ← AAB (`app/build/outputs/bundle/release/app-release.aab`) لـ Play. ابنِ كليهما وارفع كل واحد إلى مكانه الصحيح؛ ولا توجّه أكشن الـ release إلى مسار الصيغة الأخرى.
- **Play — targetSdk 36+ منذ 31 آب 2026:** بناء أخضر بـ targetSdk 35 يُرفض عند الرفع إلى Play («App must target Android 16 / API level 36 or higher»). إذا كان الـ artifact سيذهب إلى Play فاستخدم المجموعة B — لا تشحن المجموعة A إلى Play بعد 2026-08-31.
- **وقّع كآخر خطوة؛** وتحقق بـ `apksigner verify --verbose` في CI بعد أي إعادة تسمية/نقل — تعديل APK بعد التوقيع يعطي `INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES`.
- **APK موحّد للـ OTA:** لا تقسيمات ABI (`--split-per-abi`) للتوزيع عبر GitHub/OTA — ثبّت APK واحداً موحداً (`assembleRelease` بدون تقسيمات، أو `universalApk=true` للـ bundle)؛ التقسيمات فقط عندما يثبّت الموزّع المجموعة كاملة.
- **حجم صفحة 16KB (Android 15+):** استخدم NDK ‎≥27 (افتراضي AGP 8.7) وأعد بناء/حدّث الاعتماديات الأصلية؛ وتحقق من تقرير Play Console pre-launch.
- **Edge-to-edge:** استدعِ `enableEdgeToEdge()` في `MainActivity.onCreate()` وتعامل مع الـ insets؛ واختبر على محاكي API 35/36 لا بالبناء فقط.
- **HTTPS في كل مكان:** أي مضيف cleartext يحتاج `network_security_config.xml` مقيّداً بذلك المضيف في source set الـ release — لا سماح cleartext عام أبداً.

## 6. مكتبات السلاسة (حسب حاجة التطبيق)

- Coil للصور، Coroutines + Flow للعمل الخلفي، OkHttp للشبكة، WorkManager للتنزيلات الخلفية، Room لقاعدة البيانات، Paging 3 للقوائم الطويلة، Baseline Profiles لسرعة الإقلاع.
- لا عمل ثقيل في Main Thread؛ LazyColumn للقوائم.

## 7. القاعدة الذهبية — التحقق قبل الادعاء

- **لا تقل "اكتمل" إلا بعد:** الفرع مدفوع فعلاً + الـ workflow أخضر + رابط الـ APK يعيد HTTP 200.
- **إذا فشل البناء: لا تخمّن** — اقرأ الخطأ الفعلي من السجل أو من `::error::`، ثم أصلح السبب الجذري.
- **راجع الكود سطراً بسطراً قبل البناء** وأصلح كل مشكلة تجدها، حتى لا يظهر مشكل جديد في كل بناء.
