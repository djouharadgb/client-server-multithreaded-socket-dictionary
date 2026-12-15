# CLI: Networks Dictionary

Terminal client of the dictionary. It talks to the server through `client.DictionaryClient`
(protocol DRP v1) and works on Linux, macOS and Windows.

```bash
java -cp out cli.ConsoleUI [host] [port] [--no-color] [--ascii] [-- word...]
```
Build and run commands: [docs/HOW_TO_RUN.md](../../docs/HOW_TO_RUN.md).

## Usage

| Type | Effect |
|---|---|
| `socket` | Show the definition |
| `?protocol` | Words close to it |
| `1`, `2`, `3` | Open a numbered suggestion |
| `/history` `/stats` `/ping` | History, session stats, round-trip time |
| `/connect host:port` `/reconnect` | Change server, reconnect |
| `/clear` `/help` `/quit` | Clear the screen, help, leave |

Commands can be shortened: `/h`, `/hist`, `/q`.

## Files

| File | Role |
|---|---|
| `ConsoleUI.java` | Entry point, read loop, display, auto-reconnection |
| `HelpPrinter.java` | Header, welcome, `/help`, `--help` |
| `Suggestions.java` | Numbered suggestions (type `1` to open one) |
| `Terminal.java` | Colours, symbols, cards, input/output, width |

## Behaviour

- **Server down at startup:** the CLI opens offline and connects on the next lookup.
- **Connection dropped** (60 s idle timeout, server restart): it reconnects and replays the request.
- **Colours and Unicode symbols** are auto-detected. They fall back to plain ASCII in the old
  Windows console or when the output is piped. Force them with `--color` or `--ascii`.
