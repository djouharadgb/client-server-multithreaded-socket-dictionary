# What we added to the project

Two clients for the existing server, plus documentation. The server, the protocol and the
dictionary are unchanged.

| Addition | Where | Run it |
|---|---|---|
| Terminal client (CLI) | `src/cli/` | `java -cp out cli.ConsoleUI` |
| Desktop app (Swing) | `src/gui/` | `java -cp out gui.DictionnaireApp` |
| `ping()` in the client API | `src/client/DictionaryClient.java` | used by both clients |
| Run guide | `docs/HOW_TO_RUN.md` | build, run, network, load test |

## 1. Terminal client: `src/cli/`

- **Lookups:** type a word to get its definition in a framed card; `?word` gives close words, and
  typing `1`, `2` or `3` opens a suggestion.
- **Commands:** `/history`, `/stats`, `/ping`, `/connect host:port`, `/reconnect`, `/clear`,
  `/help`, `/quit`. They can be shortened (`/h`, `/q`).
- **One-shot mode** for scripts and load tests: `cli.ConsoleUI host port -- word1 word2`.
- **Robustness:** a live server status in the header, offline start, automatic reconnection.
- **Cross-platform:** colours and Unicode symbols on Linux and Windows, with an ASCII fallback.

Files: `ConsoleUI`, `HelpPrinter`, `Suggestions`, `Terminal`. Details: [../cli/README.md](../cli/README.md).

## 2. Desktop app: `src/gui/`

- **Pages:** Dictionary, History, About, plus a server settings dialog.
- **Every state is designed:** welcome, loading, definition, not found with suggestions, server
  unreachable (with retry), word refused by the server, empty search, empty history.
- **Network:**
  - It uses the real `DictionaryClient` on a background thread, so the UI never freezes.
  - It retries automatically while offline and reconnects if the connection drops.
  - A keep-alive `PING` runs every 20 s, and `QUIT` is sent on close.
- **Saved data:** history and the last server, in `~/.dictionnaire/`.
- **Design system:** colours, fonts and drawn icons (`theme/`), reusable widgets
  (`components/`), animations driven by the Swing timer.

Details: [README.md](README.md).

## 3. Client API: `src/client/DictionaryClient.java`

Added `ping()`, which sends `PING` and expects `212 PONG`. The desktop app uses it as a
keep-alive, and the CLI uses it for `/ping`. Nothing else in the client changed.

## 4. Documentation

- [docs/HOW_TO_RUN.md](../../docs/HOW_TO_RUN.md): every command for Linux and Windows, running
  across several computers, 30-client load test, troubleshooting.
- `src/cli/README.md` and `src/gui/README.md`: what each client does and how its code is organised.

## What was tested

Everything below ran against the real server:
- lookups found, not found, refused (word too long);
- an empty search;
- starting with the server stopped;
- stopping and restarting the server mid-session (automatic reconnection);
- the keep-alive `PING` and the `QUIT` on close (both visible in the server log);
- small window sizes;
- one-shot exit codes.
