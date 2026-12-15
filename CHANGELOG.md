# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.4.0] - 2026-12-14

### Added

- **Rebranded to LocalChat** with a new adaptive icon (`>_` chat bubble mark with dedicated Material You monochrome layer) and a ground-up **Obsidian & Alabaster UI redesign** with custom lightweight stroke icons (dropping the 72 MB `material-icons-extended` dependency).
- **Universal OpenAI-compatible server support**: works seamlessly with Ollama, LM Studio, vLLM, OpenRouter, OpenAI, LiteLLM, and llama.cpp — handles base URLs with or without `/v1`, falls back to `/v1/models` for health checks, supports `reasoning` as well as `reasoning_content`, requests `stream_options.include_usage`, and only sends llama.cpp extensions to `llama-server`.
- **On-device Python (`run_python`)**: replaced the external Piston sandbox with an embedded CPython 3.14 runtime (via Chaquopy) running inside an isolated `:python` Android process with a 5-second hard timeout, restricted imports/filesystem, capped output, REPL-style trailing expression results, and a runtime check button in **Settings → Tools**.
- **Tool loop overhaul**: parallel tool execution (`async`/`awaitAll`), new SSRF-safe **`fetch_url`** webpage reader tool, DuckDuckGo `202`/CAPTCHA detection with DuckDuckGo Lite fallback and optional **SearXNG** backend, interleaved `reasoning_content` preservation across active tool calls, normalized tool arguments, 12 KB per-tool output caps, and auto-retry without tools when a model rejects function calling.
- **Background streaming (`GenerationService`)**: foreground service keeps long generations alive when switching apps or locking the screen, with a notification **Stop** action.
- **File attachments, in-app preview & Share-to-app**: attach text/code files in the composer, preview generated Markdown/HTML/SVG/code files in-app, share links/text/images from other apps into LocalChat (`ACTION_SEND`), and export conversations as Markdown.
- **Native LaTeX math & incremental streaming markdown**: display equations (`$$...$$` / `\[...\]`) render natively in Compose cards with tap-to-copy LaTeX, inline math (`$...$` / `\(...\)`) renders cleanly without breaking currency or code, and completed streaming blocks settle independently.
- **Real-time Skip thinking** button in the live work log (using llama.cpp's `/v1/chat/completions/control` `reasoning_end` action).
- **Reasoning effort selector** (Default / Low / Medium / High), **system prompt presets**, and working **JSON schema** (`response_format`) validation & enforcement in the Sampling sheet.
- **Copyable code blocks** with language headers, monospace typography, horizontal scrolling, and animated copy confirmation.
- **Drawer & security**: 1-tap server switcher card in the drawer header, full-text search across titles and message bodies, recency grouping (Today / Yesterday / Previous 7 days / Older), long-press Rename / Export / Delete, quick provider presets during onboarding, and Android Keystore AES-256-GCM encryption for stored API keys.
- **Image upgrades**: EXIF-aware attachment encoding via `ImageDecoder`, LRU bitmap caching, and full-screen tap preview.
- **Server editing**: inline **Test connection** button, show/hide API key toggle, and delete confirmation dialog.
- **Context & KV-cache telemetry** display in the top bar subtitle when context size and token counts are available (persisted in Room DB v7).

### Fixed

- Reasoning toggle and title generation now send standard `reasoning_effort: "none"` (plus `chat_template_kwargs.enable_thinking = false` on llama.cpp) instead of an ignored boolean field.
- Single-model servers (and generic OpenAI endpoints) no longer trigger `/models/load` errors when selecting a model.
- Switching servers now resets active conversation, model selection, and reachability state cleanly; fast model switches no longer race `/props`.
- Stopping a generation no longer sends an invalid request to `/v1/chat/completions/control` or leaves orphaned `tool_calls` that break subsequent turns.
- Regenerate and Retry now remove the entire last assistant turn (including tool rounds) rather than only the final row.
- Tool execution now cancels promptly on Stop and no longer swallows `CancellationException`.
- Web search parsing now isolates per-result cards, skips ad blocks, preserves snippet alignment, and decodes HTML entities in the right order.
- File creation now sanitizes path traversal/dot filenames and shares argument extraction with the UI save card (which now writes off the main thread with save feedback).
- Sampling sheet Reset now updates the Seed and Stop text fields, and System Prompt edits apply immediately to the active conversation.
- Status bar and navigation bar icons now update immediately when toggling Light/Dark theme in Settings.
- Finished replies now render via async markdown (removing main-thread scroll jank on long chats), and Room queries are indexed.
- Back button now closes the navigation drawer and navigates backward through onboarding steps.
- Updated Gradle (9.9.2), AGP (9.5.2), Kotlin (2.4.21), KSP (2.3.14), Compose BOM (2026.11.01, `compileSdk` 37.2), OkHttp (5.5.1), kotlinx.serialization (1.13.0), and Markdown renderer (0.46.0).

## [0.3.1] - 2026-09-28

### Fixed

- **Can't connect to a server on the local network on Android 17** (#2). Android
  17 blocks LAN connections unless the app has the "Nearby devices" (local
  network) permission; without it, connecting timed out after 20 seconds. The
  app now asks for this permission when your server is on your local network
  (during setup, and on launch for an existing server) and reconnects once
  it's granted. If the permission is denied, the error now explains how to
  enable it instead of showing a raw timeout.

## [0.3.0] - 2026-09-23

### Added

- **Work log** for each reply: one collapsible section with a live status
  ("Thinking", "Searching the web", …) and a timer, the current thought streaming
  in a fixed-height window, and — expanded — every thought and tool call in order.
- Tool calls appear **while the model is still writing them** (e.g. Python code
  or a file), with present-tense labels while running.
- **Suggestion cards** on an empty chat: ready-to-send prompts that use the
  app's tools (web search, Python, files, Wikipedia); cards for disabled tools
  are hidden.
- **Jump to latest** button when scrolled away from the newest message.
- **Retry** for failed replies, inline and from an error snackbar.
- Long-press a message to **copy** or **edit** it.
- Themed (monochrome) launcher icon layer.

### Changed

- New launcher icon: the orange llama.cpp logo.
- Thoughts are shown **verbatim** — no summaries — and "Thinking" only appears
  when the model actually reasons or calls a tool; a plain reply shows a small
  typing indicator and then streams straight into the chat.
- Updates the model writes between tool calls stay under Thinking instead of
  flashing into the chat.
- The thinking timer is accurate and keeps running while tools execute.
- Scrolling up during generation **stops auto-scroll**; returning to the bottom
  resumes it.
- Expanding and collapsing the work log animates smoothly, in step with the text.
- The composer keeps the keyboard open after sending, keeps your draft across
  rotation, and shows which chat is generating.
- Image attachments are downscaled (max 1024 px) off the main thread, up to 4
  per message.

### Fixed

- **Stop** keeps the partial answer instead of discarding it.
- Tool calls a server returns as `<tool_call>` text are run as tools instead of
  shown as raw markup.
- A tool loop always ends with an answer.
- Failed requests no longer leave empty assistant messages.
- Corrupt settings no longer crash the app, and a failed read can no longer wipe
  saved servers or sampler settings.
- Deleting a chat or adding a message is atomic; deleting a generating chat
  stops it first.
- Network calls cancel promptly; model-list errors are shown in the picker.
- Servers: delete asks for confirmation, and **Test** shows progress.
- Tools: the Piston URL field shows the saved value and no longer loses edits.
- Text fields are no longer hidden behind the keyboard.

## [0.2.1] - 2026-09-23

### Fixed

- Removed the hardcoded default server address; the app no longer ships a
  fixed IP, and the default server starts blank.
- **Base URL** is now validated (http/https scheme and a port in 1–65535) with an
  inline error, so a mistyped port like `500034` is rejected up front instead of
  failing later as a raw connection error.

## [0.2.0] - 2026-09-22

### Added

- Work-mode UI: a live **Thinking** status (elapsed time + expandable summary) and
  compact, collapsible **tool chips**; generated files appear in a section at the
  end of the turn.
- **Python** tool (`run_python`) that executes code in a self-hosted Piston
  sandbox, with timeouts.
- **File creation** tool (`create_file`) — files are downloadable/saveable.
- First-run **setup wizard** (server + model).
- Model-generated **reasoning summaries**.

### Changed

- Web search results show site **favicons** and are grouped per turn.
- The answer streams live again; scrolling up stops auto-follow, and streaming is
  scoped to its own conversation so switching chats works during generation.
- Removed the Completion tab.

### Fixed

- **Wikipedia** tool (URL path encoding produced 404s).
- Chat **titles/summaries** on reasoning models (token budget + reasoning fallback).
- The **end-of-turn scroll jump**.
- Server **metrics** (the endpoint returns Prometheus text, not JSON).

## [0.1.7] - 2026-09-22

### Fixed

- Sampler settings (temperature, top-k/p, min-p, penalties, seed, …) now default
  to the **model's own values** reported by the server (`/props?model=…`), so
  they change when you switch models. Previously they were hardcoded.

### Added

- The sampling sheet shows whether the values are the model's defaults or
  customized, with a **Reset** action to return to the model defaults.

## [0.1.6] - 2026-09-22

### Added

- Per-server option to hide models from the model picker (Servers → edit a
  server → **Models**).

## [0.1.5] - 2026-09-22

### Changed

- Conversation titles are now generated by the model after the first answer.
- Removed the icon from the conversation list.

## [0.1.4] - 2026-09-22

### Added

- Search conversations from the drawer.

### Changed

- Delete a conversation by long-pressing it (with a confirmation dialog); the
  delete button is gone.

## [0.1.3] - 2026-09-22

### Added

- The current date and time is now injected into the system prompt when tools
  are enabled, so the model can resolve relative wording like "latest" or
  "last week" (e.g. "who won the last F1 race").
- Web search results are stamped with the date they were searched.

## [0.1.2] - 2026-09-22

### Added

- New tools: **weather** (Open-Meteo), **Wikipedia**, **calculator** and
  **date & time**.
- **Settings → Tools** page to enable or disable each tool (all on by default).

### Changed

- Tool enable/disable moved out of the sampling sheet into the Tools page.
- Release notes are now taken from this changelog.

## [0.1.1] - 2026-09-22

### Added

- Selecting a model now loads it automatically; the manual load/unload buttons
  are gone.

### Changed

- Assistant turns render as one unit: a single merged **thinking** block, then
  **web search** cards, then the answer. Thinking is no longer split across tool
  iterations, and tool activity is visually separated from the response.
- Per-message stats and actions appear only once the answer is complete.
- Web search: multiple searches in one response are grouped into a single card.
  Collapsed, it shows the result favicons (preloaded with a staggered animation);
  expanded, it lists structured results (favicon, title, host, snippet) and grows
  downward with an animation.
- Markdown headings (H1–H6) are scaled down to fit a message bubble.

### Removed

- The per-message delete button.

## [0.1.0] - 2026-09-22

### Added

- Streaming chat against llama.cpp `llama-server` (OpenAI-compatible API) with
  markdown rendering and syntax-highlighted code blocks.
- Model manager for router (multi-model) servers: lists models with size,
  parameter count, context size and quantization, and auto-loads the selected
  model.
- Per-message stats (model, tokens, duration, tokens/second).
- Collapsible reasoning / "thinking" block for reasoning models.
- Tool calling with a built-in `web_search` tool (DuckDuckGo, no API key).
- Multi-server support with health checks and optional bearer tokens.
- Per-model sampler settings (temperature, top-k/p, min-p, penalties, max
  tokens, seed, stop sequences, system prompt and more).
- Image input for vision-capable models.
- Local conversation history (Room) and settings (DataStore).
- Dark/light theme ported from the llama.cpp web UI (`oklch` → Compose colors).
- Subtle haptics while generating (toggleable).
- GitHub Actions CI and tag-based release workflow.

[Unreleased]: https://github.com/haydenkz/local-chat/compare/v0.4.0...HEAD
[0.4.0]: https://github.com/haydenkz/local-chat/releases/tag/v0.4.0
[0.3.1]: https://github.com/haydenkz/local-chat/releases/tag/v0.3.1
[0.3.0]: https://github.com/haydenkz/local-chat/releases/tag/v0.3.0
[0.2.1]: https://github.com/haydenkz/local-chat/releases/tag/v0.2.1
[0.2.0]: https://github.com/haydenkz/local-chat/releases/tag/v0.2.0
[0.1.7]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.7
[0.1.6]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.6
[0.1.5]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.5
[0.1.4]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.4
[0.1.3]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.3
[0.1.2]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.2
[0.1.1]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.1
[0.1.0]: https://github.com/haydenkz/local-chat/releases/tag/v0.1.0
