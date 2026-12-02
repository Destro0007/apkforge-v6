# APKForge v6 — launch checklist

## Already done and tested by CI on every push
- Debug and release (minified, signed) APKs build.
- Both launch on an Android 11 emulator and survive 800 random UI events without an app crash.
- The app's own generator exports all 20 built-in templates; every one compiles.
- The app's generated GitHub workflow runs end to end (debug build, signing, release build).

## You must do before a public release
1. **Create a permanent signing key (once) and keep it safe.** Losing it means you can never update the app.
   ```
   keytool -genkeypair -v -keystore apkforge-release.jks -alias apkforge -keyalg RSA -keysize 2048 -validity 10000
   base64 -w0 apkforge-release.jks    # copy the output
   ```
   In the GitHub repo, go to Settings > Secrets and variables > Actions and add: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. The next CI run signs the release APK with it (the file name ends in `-production` instead of `-test-key`). Back up the .jks and passwords somewhere off GitHub.
2. **Publish the privacy policy** (PRIVACY.md) at a public URL, after filling in the date and contact email.
3. **Google Play** (optional; you can also share the APK from GitHub Releases):
   - Developer account (one-time fee).
   - Upload an **AAB**, not an APK (`gradle bundleRelease`), plus store listing, screenshots, content rating, and the data-safety form (matches the table in PRIVACY.md).
   - Declare `REQUEST_INSTALL_PACKAGES` and `RECORD_AUDIO` usage. Play reviews the install-packages permission closely, so be ready to justify it (installing the APKs the user built) or remove that feature for the Play build.
4. **Test on a real phone** with your own GitHub token and an AI key: onboarding, generate an app, build, install the result. CI cannot do this because it has no real keys.

## Known limits
- AI output quality depends on the model/provider the user picks (free models can produce code that does not compile; the auto-fix loop retries).
- Cloud builds need the user's GitHub account, and use their free Actions minutes.
