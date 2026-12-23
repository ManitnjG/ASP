# Security Audit — Freefall Android

## Verified Safeguards
1. **API Key Protection**: Optional BYOK provider keys are encrypted on-device via Android Keystore (`AES/GCM/NoPadding`, 256-bit key) and never logged, printed, or written to source control. Built-in Gemini uses Firebase AI Logic with App Check attestation and zero embedded API keys.
2. **Parameterized Database Queries**: All Room DAO operations use bound parameters (`:id`, `:cutoffMs`, `:providerId`) preventing SQL injection.
3. **Zero WebView / Dynamic Code Loading**: The application uses 100% native Jetpack Compose UI and bundles all executable code in the signed APK.
4. **Network Security & URL Validation**: `EndpointSecurityValidator` restricts endpoints strictly to `https://` (plus explicit local LAN `http://` only when user-enabled for Ollama/LM Studio/vLLM/Whisper), paired with `network_security_config.xml` disabling arbitrary cleartext traffic.
5. **Sensitive Data & Password Redaction**: `PrivacyRedactor` masks `isPassword` nodes and secret/card patterns before passing UI snapshots to any AI provider. Automated text entry into password fields is explicitly blocked.
6. **Least-Privilege Permissions & Visible Consent**: No broad storage permissions (`READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`), no `SYSTEM_ALERT_WINDOW` abuse, no hidden recording, and mandatory ongoing foreground-service notification during screen capture.
7. **Deterministic Safety Gate**: High-risk categories (messages, emails, deletion, payments, purchases, credentials, sensitive forms, irreversible actions) trigger mandatory confirmation dialogs regardless of AI model output.
8. **Backup Hardening**: `android:allowBackup="false"` prevents encrypted keys and local automation logs from leaking to cloud backups.

## Remaining User-Action Items Before Play Distribution
- Replace any debug signing with a private release upload keystore via environment variables / GitHub Secrets.
- Complete Google Play AccessibilityService prominent disclosure review if publishing publicly.
