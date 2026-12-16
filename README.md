# i?

A minimal monochrome Android chat client for a local model served by LM Studio, reachable over a private Tailscale network.

## Features
- Chat opens immediately with the original compact black-and-white layout.
- LM Studio OpenAI-compatible API (`/v1/models` and `/v1/chat/completions`).
- Streaming assistant responses.
- Long-press any message bubble to open a compact action popup with Copy, Delete, and Resend.
- Copy the full conversation from the chat header.
- Clear the current conversation using the eraser control, with confirmation.
- Settings gear is in the upper-right corner of the chat and photo headers.
- Keyboard insets are handled so the input stays accessible while typing.
- Saves the LM Studio and SwarmUI server addresses locally.
- Photo Mode connects to SwarmUI, loads available checkpoints and LoRAs, and submits text-to-image jobs.
- Photo controls include Tall (2:3), Wide (3:2), and Square (1:1), resolution, steps, CFG, and two independent LoRA slots with separate strength controls.
- Choose a destination folder for generated images; the app creates a `.nomedia` marker there when supported by the selected document provider.

## Default server addresses
- LM Studio: `http://100.124.89.10:1234`
- SwarmUI: `http://100.124.89.10:7801`

Change either address in Settings if your endpoints use different addresses or ports. For LM Studio, the app adds `/v1` automatically; do not include `/v1` in that setting. SwarmUI is accessed through its `/API` routes.

## Requirements
- Android 8.0 (API 26) or newer.
- LM Studio running with a model loaded and its local API server enabled.
- Tailscale installed and connected on both devices.
- LM Studio must listen on an interface reachable over Tailscale, not only `127.0.0.1`.

## Build
Open in Android Studio and sync Gradle, then run on an Android device. The project targets SDK 35 and Java 17.

## Limitations
- Chat history is held only in memory and is lost when the app process is restarted.
- The first model returned by LM Studio is selected.
- No API-key setting is included.
- HTTP is enabled for private-network setups. Keep both services on a trusted private network.


## Chat connection (COLIBRI)

Chat Mode connects to JustVugg/colibri through its OpenAI-compatible API. The default app URL is `http://100.124.89.10:8000/v1`, and the configured model ID is `qwen4-35b-a3b-colibri`. The app checks `GET /v1/models` before sending chat requests and streams from `POST /v1/chat/completions`.

COLIBRI's server defaults to listening on `127.0.0.1`, which is reachable only from the PC itself. For phone access over Tailscale, configure COLIBRI to listen on the PC's Tailscale IP (the default shown above assumes that IP is still `100.124.89.10`) and port `8000`. Keep the server restricted to your trusted Tailscale network; do not expose it publicly. If your Tailscale IP or port differs, change the COLIBRI Base URL in the app's Settings.

COLIBRI does not require an API key by default. If you enable `COLI_API_KEY` on the server, the current app client will need an Authorization header feature added before it can connect.
