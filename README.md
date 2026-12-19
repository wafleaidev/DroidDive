# DroidDive

OpenAI's Skydive for Android — sovereign phone agent. Voice in, actions out,
brain on your own server inside your Tailscale tailnet.

## Architecture

- **Phone (Kotlin, Android 17):** local STT (Whisper ONNX), local TTS
  (Piper/Kokoro ONNX), AccessibilityService for UI tree reading + gesture
  injection, single floating mic button. Almost no UI.
- **Server (Python, Fedora box at 100.69.133.97):** thin HTTPS relay only.
  Forwards `{text, ui_tree}` to NVIDIA NIM, returns action JSON. No inference
  on your hardware. NIM API key lives on the server only.

## Loop

Hold mic → local STT → text + UI tree → server relay → NIM API → action JSON
→ AccessibilityService taps/types → local TTS speaks confirmation.

## First target

"Open Clock" → server replies `open: com.android.deskclock` → phone launches
Clock → TTS: "Sure, opening Clock." Sub-1.5s target on the direct tailnet link.

## Repo layout

- `phone/` — Android/Kotlin client
- `server/` — Python NIM relay
- `specs/` — plan, safety rules, latency budget
