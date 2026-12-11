# i?

A minimal monochrome Android chat client for a local model served by LM Studio, reachable over your private Tailscale network.

## Features
- Chat opens immediately.
- LM Studio OpenAI-compatible API (`/v1/models` and `/v1/chat/completions`).
- Streaming assistant responses.
- Concise system prompt; no emojis.
- Long-press a message bubble to copy it.\n- Clear Chat in Settings with a confirmation step.
- Saves the LM Studio server address locally.
- Black-and-white interface and lowercase `i?` launcher icon.

## Requirements
- Android 8.0 (API 26) or newer.
- LM Studio running with a model loaded and its local API server enabled.
- Tailscale installed and connected on both devices.
- LM Studio must listen on an interface reachable over Tailscale, not only `127.0.0.1`.

## Connect
1. Start the LM Studio local server (normally port `1234`).
2. Ensure it is reachable from your phone over your tailnet.
3. Open i? → Settings.
4. Enter the server base address, e.g. `http://100.x.y.z:1234`.
5. Save and send a message. The app adds `/v1` automatically; do not include `/v1`.

## Build
Open in Android Studio and let Gradle sync, or run `gradle assembleDebug`.
The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions also builds a debug APK on pushes and manual runs.

## Network security
This initial version permits HTTP for private-network LM Studio setups. HTTP is not encrypted at the application layer. Restrict the LM Studio API to trusted devices on your tailnet and never expose its port publicly. Do not commit private addresses or credentials.

## Limitations
- Chat history is held only in memory; it is lost when the app process is restarted. Clear Chat immediately empties the current conversation and has no recovery option.
- The first model returned by LM Studio is selected.
- No API-key setting is included.
- Test on your target device before release.
