# OFFLINE AI VOICE ASSISTANT — MAMO Accounting

## 1. Overview
The **Offline AI Voice Assistant** enables 100% on-device Arabic speech recognition, colloquial dialect & hardware store NLU, offline LLM reasoning (optional GGUF via `llama.cpp`), Arabic voice feedback (Android `TextToSpeech`), and RBAC-guarded ERP execution on SQLite/Room with **zero cloud AI dependencies**.

---

## 2. Architecture & Shared Engine
All microphone entry points — the **Smart Draggable Floating 3D Mic (`DraggableFloatingVoiceMic`)**, the **TopBar Mic trigger**, the **Contextual Quick Overlay (`VoiceQuickOverlaySheet`)**, and the **Full-Screen Assistant (`AiAssistantScreen`)** — share one centralized orchestrator (`VoiceSessionCoordinator`) hosted in `MamoViewModel`.

### End-to-End Offline Pipeline
1. **Screen Context Awareness (`VoiceScreenContext`)**:
   - Every ERP screen reports active section, sub-tab, active search query, and selected category to `VoiceSessionCoordinator`.
2. **Audio Capture (`WavAudioCaptureManager`)**:
   - Captures 16 kHz / 16-bit mono PCM (`AudioRecord`) with real-time RMS audio level metering for the 3D orb & live waveform canvas.
   - Splits long recordings into 5-second rolling chunks (`onChunkReady`) for progressive partial transcripts + auto-stops on sustained silence (~2.1s after speech).
   - Audio buffers/WAVs live only in internal `cacheDir` during transcription and are deleted immediately unless the user explicitly enables consent (`saveAudioConsent`).
3. **Offline Speech-to-Text (`OfflineWhisperSttEngine`)**:
   - Powered by `dev.ffmpegkit-maintained:whisper-android:1.0.0` (`whisper.cpp`, `arm64-v8a`).
   - Supports Arabic (`language = "ar"`) via `.bin` GGML quantized models (`ggml-tiny-q5_1.bin` 32 MB, `ggml-base-q5_1.bin` 60 MB, `ggml-small-q5_1.bin` 190 MB).
4. **Arabic Dialect, Numbers & Hardware Vocabulary Normalizer (`ArabicNumberAndDialectParser`)**:
   - Normalizes Arabic/Eastern numerals (`٠١٢٣٤٥٦٧٨٩`), spoken MSA & colloquial Arabic numbers (`تلاتة` -> 3, `مية وخمسين` -> 150, `ألفين ونص` -> 2500, `دزينة` -> 12), fractions (`نص`, `ربع`), and colloquial intents (`سجل مصروف`, `وريني النواقص`, `بدي فاتورة بيع`).
5. **Hybrid Local NLU + Optional GGUF LLM (`LocalArabicCommandParser` + `OfflineLlamaLlmEngine`)**:
   - **Tier 1 (Zero-Model Instant Engine)**: Always available offline (~0 MB RAM). Handles navigation, search/filter, sales/purchase/expense/stock/debt creation, 16-report queries, and dark/light theme toggles.
   - **Tier 2 (Optional Local GGUF LLM)**: Powered by `dev.ffmpegkit-maintained:llama-android:0.1.1` (`llama.cpp`, `arm64-v8a`), supporting `Qwen 2.5 0.5B Q4` (~400 MB) and `Qwen 2.5 1.5B Q4` (~1.05 GB) for complex compound questions and strict whitelisted JSON tool dispatch.
6. **Mandatory RBAC & Interactive Confirmation Gate (`SafeErpActionExecutor`)**:
   - Enforces app lock state, `StaffRole` (`AUDITOR` blocked from all writes, `CASHIER` blocked from profits/expenses/inventory/admin), and stock/entity validation.
   - Every **Create / Update / Delete** operation produces a `PendingVoiceConfirmation` card (`تأكيد وتنفيذ` / `إلغاء`) — nothing mutates SQLite until explicitly confirmed.
   - Every executed command records an immutable `AuditLogEntity` entry and triggers local backup snapshotting.
7. **Arabic Text-to-Speech (`ArabicTtsSpeaker`)**:
   - Offline-preferring Android `TextToSpeech` with Arabic locale fallback, configurable toggle, auto-speak, and speed rate (`0.8x – 1.4x`).

---

## 3. Dependencies & Model Provisioning
- **Gradle Libraries (`gradle/libs.versions.toml` & `app/build.gradle.kts`)**:
  - `dev.ffmpegkit-maintained:whisper-android:1.0.0` (native `whisper.cpp` AAR)
  - `dev.ffmpegkit-maintained:llama-android:0.1.1` (native `llama.cpp` AAR)
- **Permissions (`AndroidManifest.xml`)**:
  - `<uses-permission android:name="android.permission.RECORD_AUDIO" />` (requested at runtime via `ActivityResultContracts.RequestPermission`).
  - Zero broad storage permissions (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` are never requested). Model import uses Android SAF (`ActivityResultContracts.OpenDocument`).

---

## 4. RAM Management & Recommendations (`OfflineModelManager`)
| Device RAM | Tier | Recommended Whisper STT | Recommended GGUF LLM |
|---|---|---|---|
| ≤ 4 GB | Economic (`FAST_LOW_RAM`) | `ggml-tiny-q5_1.bin` (~32 MB) | `qwen2.5-0.5b` (optional if storage allows) |
| 4–7 GB | Balanced (`BALANCED`) | `ggml-base-q5_1.bin` (~60 MB) | `qwen2.5-0.5b-instruct-q4_k_m.gguf` (~400 MB) |
| 8+ GB | High Accuracy (`HIGH_ACCURACY`) | `ggml-small-q5_1.bin` (~190 MB) | `qwen2.5-1.5b-instruct-q4_k_m.gguf` (~1050 MB) |

- Idle timer automatically unloads Whisper/Llama weights from RAM after inactivity (`idleUnloadSeconds`, default `180s`) or manually via **"تفريغ النماذج من الذاكرة (RAM)"** inside `OfflineModelManagerDialog`.

---

## 5. Updating or Replacing Offline Models in Future Releases
1. Edit `OfflineModelCatalog.SUPPORTED_MODELS` in `app/src/main/java/com/example/voice/OfflineModelManager.kt` to add or update `.bin` (GGML Whisper) or `.gguf` (Llama/Qwen/Gemma) entries.
2. Users can also sideload any compatible quantized `.bin` or `.gguf` file directly offline using **استيراد ملف .bin / .gguf** (validates extension and `GGUF` magic header before copying into `filesDir/ai_models/custom`).
