# CLI: Networks Dictionary client

The command-line interface of the project. It talks to the server only through
`client.DictionaryClient` (DRP v1). It runs the same way on Linux, macOS and Windows.

```text
  N E T W O R K S   D I C T I O N A R Y
  ─────────────────────────────────────

  ● Connected to localhost:5000

● dico › socket

  socket                                                                  4 ms
  ▎ Interface logicielle de communication entre une application et la couche
  ▎ transport, identifiée par une adresse IP et un port. ...

● dico › protocol

  ✗ Aucune définition pour « protocol »
    did you mean  [1] protocole
    type a number to open it

● dico › 1
```

## Files

| File | Role |
|---|---|
| `ConsoleUI.java` | Entry point (`main`), argument parsing, read-eval-print loop, display of responses, automatic reconnection |
| `HelpPrinter.java` | Static screens: welcome banner (title), `/help`, `--help` |
| `Suggestions.java` | Last numbered suggestions, so the user can type `1`, `2`, `3` to open one |
| `Terminal.java` | Everything that depends on the terminal: input, output, colours, symbols, width |

## Build and run

Run these from the project root, the folder that contains `src/`.

**Linux / macOS**

```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out server.DictionaryServer        # terminal 1
java -cp out cli.ConsoleUI                  # terminal 2
```

**Windows (PowerShell)**

```powershell
mkdir out -Force
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp out server.DictionaryServer        # terminal 1
java -cp out cli.ConsoleUI                  # terminal 2
```

The code compiles with Java 8 and later.

## Arguments

```text
java -cp out cli.ConsoleUI [host] [port] [options] [-- word...]
java -cp out cli.ConsoleUI host:port
```

| Argument | Meaning |
|---|---|
| `host`, `port` | Server address (default `localhost` `5000`) |
| `-- word...` | One-shot mode: look the words up, print them and exit (exit code 0 = all found, 1 = some missing, 2 = error) |
| `--color` / `--no-color` | Force colours on or off (auto-detected by default; `NO_COLOR` is respected) |
| `--unicode` / `--ascii` | Force Unicode symbols on or off (auto-detected by default) |
| `-h`, `--help` | Usage |

## In the session

| Input | Action |
|---|---|
| `socket` | Look up a word or expression (`client-serveur`, `réseau informatique`...). Case, accents and `-` are ignored by the server |
| `?convolusion` or `/suggest convolusion` | Words close to the input |
| `1`, `2`, `3` | Open one of the numbered suggestions |
| `/history` | The last 20 words looked up, with result and response time |
| `/stats` | Session statistics (found / not found, average time, errors...) |
| `/connect host[:port]` | Switch server (the current one is kept if the new one is unreachable) |
| `/reconnect` | Reopen the connection |
| `/clear` | Clear the screen |
| `/help`, `/quit` | Help, leave (also Ctrl+D on Linux and macOS, Ctrl+Z then Enter on Windows) |

Commands can be shortened as long as they stay unambiguous: `/h`, `/hist`, `/st`, `/q`.

## Robustness

- **Server not started:** the CLI opens in *offline* mode (red dot, `dico (offline) ›`). The next lookup tries to connect again, so you can start the server and keep typing.
- **Connection dropped:** this happens after the server's 60-second inactivity timeout or a server restart. The CLI reconnects once and replays the request.
- **Errors:** server errors (`400`, `401`, `500`) and network errors are shown on one line. They never end the session.
- **Ctrl+C:** the terminal style is reset and the socket is closed. The CLI sends `QUIT` on exit.

## Windows / Linux compatibility

| Concern | How it is handled |
|---|---|
| Colours | ANSI colours are used on every Unix terminal and on Windows Terminal, VS Code, ConEmu and Git Bash. The legacy `cmd.exe` console gets plain text, so you never see raw escape codes. Colours are disabled when the output is piped |
| Symbols | Box-drawing and `● ✓ ✗ ›` are used only when the console charset can encode them. Otherwise ASCII is used (`+ - \| * x >`) |
| Accents | Input is read through `java.io.Console`, which decodes the Windows console code page correctly |
| Width | `COLUMNS`, then `stty` on Unix, otherwise 80 columns. Text is wrapped to the width |
| Clear screen | ANSI when available, otherwise `cls` on Windows |

> On Windows, run `chcp 65001` before starting the CLI to get the Unicode symbols in the legacy console.
