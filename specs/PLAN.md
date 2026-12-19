# DroidDive — settled build plan

## Constraint summary
- Phone: Xiaomi 15T Pro, Android 17 CP2A.260605.016, HyperOS 4.0.1.0
- Server: Fedora 45, 8 GB RAM, GTX 1650 Mobile, Tailscale IP 100.69.133.97
- No WebSocket. Plain HTTPS relay. No server-side inference.
- STT/TTS live on the phone (local ONNX). Vision via NVIDIA NIM API only when
  the accessibility tree is insufficient.
- NIM API key on server env var only. Never in the APK.

## Parts

### Part 1 — Phone client (Kotlin)
- Single Activity, floating overlay mic button (hold to talk)
- AccessibilityService: read UI tree, inject `dispatchGesture` taps/types
- Local STT: Whisper tiny/base ONNX (offline)
- Local TTS: Piper/Kokoro ONNX, Android TTS fallback
- HTTP client: send `{text, ui_tree}`, receive `{action, target, text, confirm_required}`

### Part 2 — Server relay (Python)
- FastAPI `POST /act`: phone -> NIM NIM API -> phone
- Planner prompt: UI tree as text + user request -> one atomic action
- Safety gate: send/pay/delete/password requires voice confirmation first
- NIM API key in env, never logged

### Part 3 — HyperOS survival
- Accessibility permission granted
- Battery: Unrestricted
- Display over other apps: allowed
- Autostart enabled if available

### Part 4 — First victory lap
"Open Clock" end-to-end, voice confirmation at each step.

## Definition of done (v1)
Hold mic → say "Open Clock" → phone launches Clock → TTS says "Sure, opening
Clock." Latency < 1.5s on direct tailnet.
