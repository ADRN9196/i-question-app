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

## Chat providers

The chat screen can switch between **LOCAL** (LM Studio's OpenAI-compatible API) and **GEMINI** (Google's Gemini Developer API). Photo-generation workflows are kept separate from this chat-provider setting and should continue to use the local SwarmUI endpoint.

For Gemini, enter your own API key and model name in Settings. The key is encrypted with Android Keystore on the device and is not written into source code. Do not commit API keys to GitHub. Direct client-side API keys can still be exposed on a compromised or reverse-engineered device; for a public production app, Google recommends Firebase AI Logic with App Check.

Chat requests do not add an app-defined system prompt or automatically rewrite the user's text. The text entered is sent unchanged as the newest user message; prior conversation messages are included as context. Gemini chat is sent to Google's service, while Local chat is sent to the configured LM Studio endpoint.
