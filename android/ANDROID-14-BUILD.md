# Booksty 1.6.1 — Android 14 / ARM installation fix

The uploaded 1.6 APK was inspected: minSdk 24, targetSdk 36, package
com.aistudio.booknest.kvnxrm, versionCode 12. Its only native ABI was x86_64;
libandroidx.graphics.path.so and libdatastore_shared_counter.so were absent
for ARM. This is incompatible with ordinary ARM Android phones.

Changes: versionCode 13, versionName 1.6.1; explicit packaging filters for
arm64-v8a, armeabi-v7a, x86_64 and x86; no per-ABI APK splits. Target SDK
stays 36 and minSdk stays 24: lowering the target SDK is not needed for
Android 14 installation. Application ID, signing configuration, data schema
and app functionality are unchanged.

Build a standalone APK, not an emulator deployment artifact. In Android
Studio use Build > Generate Signed Bundle / APK > APK, selecting the same
signing key as the installed app. Alternatively run `gradle :app:assembleRelease`
with the existing release signing configuration and no ABI override. Do not
pass `-Pandroid.injected.build.abi=x86_64` (or restrict the ABI to the emulator).
If using a cloud builder, ensure that its export is a universal or ARM64 APK.

Verify the exported file with `python tools/check_apk_abi.py path/to/app.apk`.
The output must show arm64-v8a and PASS for ARM64 before installation.
Do not uninstall an existing version: keep the same signing certificate and
application ID to preserve local data. No new Supabase changes are required
for this packaging fix; the 1.6 SQL update still applies if not yet run.

Limitations: source/configuration and ZIP integrity checked, not a compiled
APK; Android SDK, Gradle and original signing key are unavailable here.
