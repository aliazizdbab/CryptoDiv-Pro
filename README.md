# CryptoDiv Pro

Production-quality Android application that detects non-repainting RSI (14, Wilder) and MACD (12/26/9) divergences on **Binance Spot USDT** pairs using public market data only (no trading execution, no API keys).

## Architecture
- **`:core:quant`** — Pure Kotlin JVM module with zero Android dependencies. Houses all indicator math, pivot detection, non-repainting divergence engine, and backtester so Scanner, Chart/Replay, Alerts, and Backtest share one identical implementation.
- **`:app`** — Android application (`com.cryptodivpro.app`) built with Kotlin, Jetpack Compose (Material 3), MVVM + Clean Architecture, Hilt, Coroutines/Flow, Room (explicit migrations), DataStore, Retrofit/OkHttp, WorkManager, and locally bundled TradingView Lightweight Charts v5.x via `WebViewAssetLoader`.

## Setup & Local Build
1. Install JDK 21 and Android SDK (API 37 / Build Tools 36.0.0+).
2. Clone the repository:
   ```bash
   git clone https://github.com/aliazizdbab/CryptoDiv-Pro.git
   cd CryptoDiv-Pro
   ```
3. Run tests, lint, and build debug APK:
   ```bash
   ./gradlew test :app:lintDebug :app:assembleDebug
   ```

## Releasing a New Version
Every release must strictly increase `versionCode` (computed automatically from semver tag `vMAJOR.MINOR.PATCH` as `MAJOR * 10000 + MINOR * 100 + PATCH`).
```bash
git tag v0.1.0
git push origin v0.1.0
```
GitHub Actions (`release.yml`) will automatically:
1. Run all unit tests.
2. Build and sign `CryptoDivPro-<version>.apk` using the permanent release keystore from GitHub Secrets.
3. Compute its SHA-256 checksum and generate `version.json`.
4. Publish both assets to GitHub Releases.

## Keystore Backup (CRITICAL)
Losing the release keystore permanently prevents updating existing installations without uninstalling (which erases user data).
- The permanent release keystore is stored in GitHub Actions Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) and is **never** committed to Git.
- Keep an offline encrypted backup (e.g., password manager + encrypted USB drive) of both the `.jks` file and its credentials (`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
- Signing certificate SHA-256 fingerprint:
  `39:6E:F8:48:6E:E0:FC:E7:3C:EF:3A:76:27:69:9C:B3:0E:C9:92:7F:37:07:D1:E4:33:43:13:E0:43:61:37:29`

## Android Developer Verification (Sideloading)
To ensure sideloaded installs and in-app updates are not blocked on certified Android devices:
1. Open the [Android Developer Console](https://developer.android.com/developer-verification/guides/limited-distribution).
2. Create a free **Limited Distribution Account** (no government ID required; supports up to 50 user-authorized devices via QR/link handshake) or a Full Distribution Account.
3. Register package name `com.cryptodivpro.app` and the SHA-256 signing certificate fingerprint listed above.

---

## العربية — الإعداد، الإصدار، والنسخ الاحتياطي للمفتاح

### الإعداد والبناء محلياً
1. ثبّت **JDK 21** وحزمة **Android SDK (API 37)**.
2. شغّل الاختبارات وبناء نسخة التطوير:
   ```bash
   ./gradlew test :app:lintDebug :app:assembleDebug
   ```

### إصدار نسخة جديدة
يرتفع `versionCode` تلقائياً مع كل وسم إصدار `vMAJOR.MINOR.PATCH`:
```bash
git tag v0.1.0
git push origin v0.1.0
```
يقوم GitHub Actions تلقائياً بتشغيل الاختبارات، بناء ملف APK موقّع، توليد `version.json` مع بصمة `SHA-256`، ونشرهما في GitHub Releases.

### النسخ الاحتياطي لمفتاح التوقيع (هام جداً)
فقدان مفتاح التوقيع (`cryptodivpro-release.jks`) يمنع تحديث التطبيق مستقبلاً دون حذفه وفقدان بيانات المستخدم.
- المفتاح مخزّن في **GitHub Actions Secrets** فقط ولا يُرفع أبداً إلى مستودع Git.
- احتفظ بنسخة احتياطية مشفّرة خارج الإنترنت (في مدير كلمات المرور + قرص USB مشفّر) لملف المفتاح وكلمات المرور.
- بصمة شهادة التوقيع (SHA-256):
  `39:6E:F8:48:6E:E0:FC:E7:3C:EF:3A:76:27:69:9C:B3:0E:C9:92:7F:37:07:D1:E4:33:43:13:E0:43:61:37:29`

### التحقق من مطوري أندرويد (Android Developer Verification)
لضمان عدم حظر تثبيت ملف الـ APK أو تحديثاته على أجهزة أندرويد المعتمدة:
1. سجّل حساب **توزيع محدود (Limited Distribution Account)** مجاني عبر [Android Developer Console](https://developer.android.com/developer-verification/guides/limited-distribution) (بدون بطاقة هوية، ويدعم حتى 50 جهازاً).
2. سجّل اسم الحزمة `com.cryptodivpro.app` وبصمة مفتاح التوقيع المذكورة أعلاه.
