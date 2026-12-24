# Third-Party Notices & Repository Attribution (TONI Backend)

This project preserves the original UI and integrates backend source code inspected from three open-source GitHub repositories on **2026-12-24**.

## 1. `judejulius/jarvis` (commit `855bdd0`)
- **Repository:** https://github.com/judejulius/jarvis
- **License:** GNU General Public License v3.0 (`GPL-3.0-only`)
  - *Copyleft notice:* Because adapted source files from this repository are incorporated, redistributing builds containing them carries GPL-3.0 obligations. Earlier commits up to `746f3a4` were MIT-licensed per upstream `NOTICE`.
- **Reused / Adapted files:**
  - `app/src/main/java/com/example/toni/ai/Endpoints.kt`
  - `app/src/main/java/com/example/toni/ai/RoutePolicy.kt` (`CircuitBreaker`, `RoutePolicy`, Hinglish-aware routing)
  - `app/src/main/java/com/example/toni/ai/SseParser.kt`
  - `app/src/main/java/com/example/toni/device/SensitiveActions.kt`
  - `app/src/main/java/com/example/toni/device/AppActions.kt`
  - `app/src/main/java/com/example/toni/voice/Cpu.kt`
  - `app/src/main/java/com/example/toni/voice/SentenceChunker.kt`
  - `app/src/main/java/com/example/toni/voice/SystemVoice.kt`
  - `app/src/main/java/com/example/toni/persona/ToniPersona.kt` (adapted to **TONI** identity)

## 2. `fazakis/magicphone` (commit `a3a0293`)
- **Repository:** https://github.com/fazakis/magicphone
- **License:** Dual-licensed `MIT OR Apache-2.0` (Copyright 2026 Nikos Fazakis)
- **Reused / Adapted files:**
  - `app/src/main/java/com/example/toni/security/ToniVault.kt` (Android Keystore AES-256-GCM vault with atomic writes & AAD binding)
  - `app/src/main/java/com/example/toni/network/ToniDestinations.kt` (HTTPS/SSRF/origin validation)
  - `app/src/main/java/com/example/toni/device/ToniAccessibilityService.kt` (adapted for `minSdk = 24`)
  - `app/src/main/res/xml/toni_accessibility_service.xml`

## 3. `msnilsen/openwakeword-android` (commit `b49f3ab`)
- **Repository:** https://github.com/msnilsen/openwakeword-android
- **License:** Apache License 2.0 (`Apache-2.0`)
- **Reused / Adapted files:**
  - `app/src/main/java/com/example/toni/wakeword/OpenWakeWord.kt` (extended with `setModelFile` for user-supplied `hey_toni.onnx`)
  - `app/src/main/assets/openwakeword/melspectrogram.onnx` (1.1 MB)
  - `app/src/main/assets/openwakeword/embedding_model.onnx` (1.3 MB)
- **Not bundled:** `hey_jarvis_v0.1.onnx`, `alexa_v0.1.onnx`, `hey_mycroft_v0.1.onnx` (excluded to avoid shipping unrelated wake-word identities; TONI uses Android `SpeechRecognizer` for `"Hey Toni"` phrase detection until a custom `hey_toni.onnx` model is installed).

## Runtime Dependencies
- `com.squareup.okhttp3:okhttp` (Apache-2.0) — HTTPS/REST/local OpenAI-compatible transport and live model fetching
- `com.microsoft.onnxruntime:onnxruntime-android:1.17.1` (MIT) — on-device ONNX inference for custom wake-word models
- `dev.ffmpegkit-maintained:llama-android:0.1.1` (Apache-2.0 / MIT llama.cpp wrapper, `arm64-v8a`) — direct in-app offline GGUF inference without external apps
