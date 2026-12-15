# Dictionnaire à distance: CS Dictionary

Client/server application in Java. A client sends a word over a TCP socket, and the
multithreaded server looks up its definition in a **computer science dictionary** file and sends it back.

- **Server** (`src/server/`): loads the dictionary once, accepts clients on port 5000 and gives each
  one to a thread of a pool (`ExecutorService`).
- **Dictionary** (`src/dictionary/dictionnaire.txt`): 414 computer science terms in French (networks,
  algorithms and data structures, programming, operating systems, architecture, databases,
  software engineering, security, Web, AI, visual computing). Format: `mot:définition`, UTF-8,
  `#` for comments. Lookups ignore case, accents and hyphens; unknown words get up to 3 suggestions.
- **Protocol** (`src/protocol/`): one line of text per request and per response.
  Requests: `LOOKUP <mot>`, `SUGGEST <mot>`, `HELP`, `PING`, `QUIT`.
  Responses: `200` found, `210` suggestions, `404` not found, `400`/`401` bad request, `221` bye…
- **Clients**: terminal client (`src/cli/`), desktop app in Swing (`src/gui/`), or raw `nc localhost 5000`.

## Quick start

```bash
mkdir -p out && javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out server.DictionaryServer          # terminal 1
java -cp out gui.DictionnaireApp              # terminal 2 (or: java -cp out cli.ConsoleUI)
```

Full guide (Windows, several computers, load test, troubleshooting): [docs/HOW_TO_RUN.md](docs/HOW_TO_RUN.md).

**Tests:** `bash tests/run_linux.sh` (or `tests\run_windows.bat`) runs 37 edge-case tests and 4 load tests
against the real server; see [tests/EdgeCases.md](tests/EdgeCases.md).

Client details: [src/cli/README.md](src/cli/README.md), [src/gui/README.md](src/gui/README.md).
