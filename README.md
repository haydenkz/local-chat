# LocalChat

A native Android client for any **OpenAI-compatible AI endpoint** — self-hosted on your LAN or in the cloud. Works with Ollama, LM Studio, llama.cpp, vLLM, LiteLLM, OpenRouter, OpenAI, and any server exposing `/v1/models` and `/v1/chat/completions`.

[![Android CI](https://github.com/haydenkz/local-chat/actions/workflows/android.yml/badge.svg)](https://github.com/haydenkz/local-chat/actions/workflows/android.yml)
[![Latest release](https://img.shields.io/github/v/release/haydenkz/local-chat)](https://github.com/haydenkz/local-chat/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

## Features

- **Any OpenAI-compatible backend** — works out of the box with Ollama, LM Studio, llama.cpp, vLLM, LiteLLM, OpenRouter, OpenAI, and custom proxies. Accepts base URLs with or without `/v1`.
- **Streaming chat, Markdown & LaTeX** — smooth incremental streaming with syntax-highlighted fenced code blocks, one-tap code copy, native LaTeX display/inline math rendering, selectable replies, and copy / edit / regenerate per message.
- **Work log & reasoning** — live status, timer, and verbatim streaming thoughts for reasoning models (`reasoning_content` and `reasoning`); expand to inspect every thought and tool call in order. Includes real-time **Skip** support when the server supports `reasoning_control`.
- **On-device Python (zero setup)** — runs real CPython 3.14 directly on your phone inside an isolated `:python` process with a 5-second hard timeout, capped output, and restricted imports/filesystem. No Docker or external sandbox required.
- **Built-in tools** — parallel tool execution with web search (DuckDuckGo with automatic Lite fallback, or your own **SearXNG** instance), SSRF-safe webpage reader (`fetch_url`), weather (Open-Meteo), Wikipedia, calculator, date & time, on-device Python, and downloadable + in-app previewable file creation. Toggle tools individually anytime in **Settings → Tools**.
- **Vision & file input** — attach up to 4 images (EXIF-aware, tap for full-screen preview) or text/code files per message, plus Android **Share-to-app** intake for text, links, and images.
- **Background streaming** — a lightweight foreground service keeps long generations alive when switching apps or locking your screen, with a **Stop** button right in the notification.
- **Sampling & structured output** — system prompt presets, temperature, top-p, penalties, max tokens, seed, stop sequences, reasoning toggle & effort, and validated JSON schema (`response_format`), saved per model.
- **Multi-server & security** — 1-tap server switcher in the drawer, quick endpoint presets during setup, per-server model hiding, and Android Keystore AES-256-GCM encryption for API keys at rest.
- **Local history** — conversations and messages stored in Room with full-text search across titles and message bodies, recency grouping, rename, Markdown export, and automatic model-generated titles.
- **Obsidian & Alabaster design** — OLED-dark and warm-light themes with emerald status accents, custom lightweight stroke icons, floating composer controls, and optional subtle streaming haptics.

## Requirements

- Android 10 (API 29) or newer (64-bit `arm64-v8a` or `x86_64`).
- Any reachable OpenAI-compatible endpoint (local LAN or HTTPS remote).

## Quick start

1. Install the APK from [Releases](https://github.com/haydenkz/local-chat/releases).
2. On first launch, enter your endpoint URL (and optional API key), test the connection, and pick a model.
3. Start chatting. Manage additional endpoints anytime from the drawer → **Settings → Manage servers**.

## Connecting to common servers

LocalChat accepts base URLs with or without a trailing `/v1` and allows cleartext HTTP for LAN addresses.

| Server | Example Base URL | Notes |
| --- | --- | --- |
| **Ollama** | `http://<host>:11434/v1` | Start with `OLLAMA_HOST=0.0.0.0` so your phone can reach it over LAN. |
| **LM Studio** | `http://<host>:1234/v1` | Enable **Serve on Local Network** in LM Studio's Developer tab. |
| **llama.cpp** | `http://<host>:8080` | Start with `--host 0.0.0.0 --jinja`. Extra features below are enabled automatically. |
| **vLLM** | `http://<host>:8000/v1` | Pass `--enable-auto-tool-choice` for tool calling. |
| **OpenRouter** | `https://openrouter.ai/api/v1` | Add your OpenRouter API key. |
| **OpenAI** | `https://api.openai.com/v1` | Add your OpenAI API key. |

> **Android 17+ LAN note:** Android 17 requires the **Nearby devices** (local network) permission before an app can reach private LAN IPs (`192.168.x.x`, `10.x.x.x`, `.local`, etc.). LocalChat prompts automatically when you configure or connect to a LAN server.

### Extra `llama-server` integration

When connected to [llama.cpp](https://github.com/ggml-org/llama.cpp) `llama-server`, LocalChat detects it automatically and enables:

- **Router mode** (`--models-dir` / `--models-preset`): lists model metadata (quantization, size, parameter count, context length) and auto-loads models on selection.
- **Per-model sampler defaults**: seeds temperature, top-k, top-p, min-p, and penalties from `/props?model=…`.
- **Real-time Skip thinking**: arms `reasoning_control` so you can end a long thinking block early via `/v1/chat/completions/control`.
- **Server info**: inspects `/props`, `/slots`, and Prometheus `/metrics` (when `--metrics` is enabled).

Example `llama-server` command:

```bash
llama-server --host 0.0.0.0 --port 8080 --models-dir /path/to/gguf --jinja --metrics
```

## Building from source

Requires **JDK 21** and the **Android SDK** (`platforms;android-37.2`, `build-tools;37.0.0`). No NDK or local Python installation is required.

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Debug builds use the `.debug` application ID suffix so they install side by side with release builds.

## Contributing

Issues and pull requests are welcome. Please run `./gradlew testDebugUnitTest` before opening a PR.
