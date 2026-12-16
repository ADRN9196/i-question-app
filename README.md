# i?

A minimal monochrome Android chat client for a local model served by COLIBRI, reachable over a private Tailscale network.

## Features
- Chat opens immediately with the original compact black-and-white layout.
- COLIBRI OpenAI-compatible API (`/v1/models` and `/v1/chat/completions`).
- Streaming assistant responses.
- Long-press any message bubble to open a compact action popup with Copy, Delete, and Resend.
- Copy the full conversation from the chat header.
- Clear the current conversation using the eraser control, with confirmation.
- Settings gear is in the upper-right corner of the chat and photo headers.
- Keyboard insets are handled so the input stays accessible while typing.
- Saves the COLIBRI and SwarmUI server addresses locally.
- Photo Mode connects to SwarmUI, loads available checkpoints and LoRAs, and submits text-to-image jobs.
- Photo controls include Tall (2:3), Wide (3:2), and Square (1:1), resolution, steps, CFG, and two independent LoRA slots with separate strength controls.
- Choose a destination folder for generated images; the app creates a `.nomedia` marker there when supported by the selected document provider.

## Default server addresses
- COLIBRI (Android app over Tailscale): `http://100.124.89.10:8790/v1`
- SwarmUI: `http://100.124.89.10:7801`

The COLIBRI browser/local address on the PC may be `http://127.0.0.1:8790`, but an Android phone cannot use the PC's `127.0.0.1`. In the app, use the PC's Tailscale IP with port `8790` and `/v1`. Update the address in Settings if the PC's Tailscale IP differs. SwarmUI is accessed through its `/API` routes.

## Requirements
- Android 8.0 (API 26) or newer.
- COLIBRI running with a model loaded and its API server reachable over Tailscale.
- Tailscale installed and connected on both devices.
- COLIBRI must listen on an interface reachable over Tailscale, not only `127.0.0.1`.

## Build
Open in Android Studio and sync Gradle, then run on an Android device. The project targets SDK 35 and Java 17.

## Limitations
- Chat history is held only in memory and is lost when the app process is restarted.
- The first model returned by LM Studio is selected.
- No API-key setting is included.
- HTTP is enabled for private-network setups. Keep both services on a trusted private network.


## Chat connection (COLIBRI)

Chat Mode connects to JustVugg/colibri through its OpenAI-compatible API. The Android default is `http://100.124.89.10:8790/v1` (the PC's Tailscale address; replace the IP if it changes). The app calls `GET /v1/models` before every message and uses the single model ID returned by the running COLIBRI server. It does not hardcode a model ID, so changing the model loaded in COLIBRI does not require an app update. Settings also displays the currently reported model and provides a refresh action.

COLIBRI's local browser address `http://127.0.0.1:8790` is for use on the PC itself. A phone's `127.0.0.1` points to the phone, not the PC. Configure COLIBRI to listen on the PC's Tailscale interface (or another appropriately restricted private interface) on port `8790`; do not expose the server publicly. If `GET /v1/models` returns no model or more than one model, the app reports an error rather than guessing.

COLIBRI does not require an API key by default. If `COLI_API_KEY` is enabled on the server, the app will need an Authorization header setting before it can connect.
