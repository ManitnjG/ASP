# Troubleshooting Guide — Freefall Android

## Built-in Gemini returns HTTP 403 / App Check error
- Ensure the device has internet connectivity and was launched from a valid build provisioned with Firebase AI Logic.
- In debug builds, App Check debug tokens must be persisted synchronously (handled automatically in `MainActivity.onCreate()`).

## Accessibility Service turns off after reboot / OEM battery kill
- On OnePlus/OxygenOS and similar devices, exclude **Freefall** from aggressive battery optimization (*Settings → Battery → Battery optimization → Freefall → Don't optimize*).
- Re-open **Hub → Automation Settings → Open Accessibility Settings** and re-enable **Freefall Automation**.

## Speech recognition reports "unavailable"
- Verify Google Speech Services is installed/enabled or switch **Hub → Voice Settings → Speech Recognition Provider** to **Local Whisper Server** and enter your LAN server URL.

## Local Ollama / LM Studio / vLLM HTTP endpoint fails
- Confirm **Hub → Privacy & Security → Allow Local LAN HTTP** is toggled **on**.
- Check Android `network_security_config.xml` if targeting a non-`.local` LAN IP on release builds; prefer HTTPS reverse proxy (e.g., Tailscale/Caddy) for release deployments.

## Screen preview stays blank on certain apps
- Android enforces `FLAG_SECURE` on banking, password manager, and DRM apps. Freefall respects OS protection and masks private screens automatically.
