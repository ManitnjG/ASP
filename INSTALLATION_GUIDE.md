# Installation & Release Guide — Freefall Android

## 1. Quick Install (Debug APK)
1. Download the APK from the latest GitHub Release or build locally with:
   ```bash
   ./gradlew :app:assembleDebug
   ```
2. Install onto your Android 10+ device (e.g., OnePlus 11R):
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Launch **Freefall** — built-in Gemini and Offline Demo Mode work immediately without entering an API key.

## 2. Optional System Permissions Setup
- **Microphone**: Requested on first tap of the voice orb for speech recognition.
- **Notifications**: Requested on Android 13+ when starting screen observation.
- **Screen Sharing (`MediaProjection`)**: Requested each session on the **Screen** tab with a visible ongoing notification and Stop button.
- **Accessibility Automation**: Open **Hub → Automation Settings → Open Accessibility Settings** and toggle **Freefall Automation** on to enable live gestures. Without it, Freefall runs safely in the simulated sandbox.

## 3. Signed Release Build Instructions
1. Generate an upload keystore (store safely outside Git):
   ```bash
   keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Export environment variables (or configure GitHub Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD`):
   ```bash
   export KEYSTORE_PATH="$(pwd)/my-upload-key.jks"
   export STORE_PASSWORD="<your-store-password>"
   export KEY_PASSWORD="<your-key-password>"
   ./gradlew :app:assembleRelease
   ```
3. Generate SHA-256 checksum:
   ```bash
   sha256sum app/build/outputs/apk/release/app-release.apk > SHA256SUMS.txt
   ```

## 4. OnePlus 11R Hardware Verification Checklist
- [ ] Cold launch under 1.5s on dark studio theme with zero crashes.
- [ ] Tap voice orb → speak English / Tamil / Hindi / Telugu / Malayalam / Kannada.
- [ ] Say "stop" during response → confirms immediate TTS & task halt.
- [ ] Start **Screen** sharing → verify notification appears and unchanged frames increment `SKIPPED`.
- [ ] Run **Run Demo** on Home → verify Safety Gate confirmation dialog blocks simulated message send until approved.
- [ ] Enable Accessibility Service → verify `SCROLL`, `BACK`, `HOME`, and `TAP` work cleanly.
