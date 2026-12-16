# How to run

Run everything from the **project root** (the folder containing `src/`). Requires a JDK 8+.

## 1. Build

Linux / macOS:
```bash
mkdir -p out && javac -encoding UTF-8 -d out $(find src -name "*.java")
```

Windows (PowerShell):
```powershell
mkdir out -Force; javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
```

## 2. Start the server (terminal 1)

```bash
java -cp out server.DictionaryServer
```
Optional: `[port] [threads] [dictionary file]`, e.g. `java -cp out server.DictionaryServer 5000 50`.
Stop it with **Ctrl+C**.

## 3. Start a client (terminal 2)

| Client | Command |
|---|---|
| Desktop app | `java -cp out gui.DictionnaireApp` |
| Terminal (CLI) | `java -cp out cli.ConsoleUI` |
| CLI, one shot | `java -cp out cli.ConsoleUI localhost 5000 -- socket tcp` |
| Raw protocol | `nc localhost 5000` (Linux) / `telnet localhost 5000` (Windows) |

Default server: `localhost:5000`. To use another one, add `host port`, e.g. `java -cp out gui.DictionnaireApp 192.168.1.85 5000`.

## 4. Another computer on the same network

On the server computer:
1. Get its IP: `hostname -I` (Linux) or `ipconfig` (Windows).
2. Open port 5000 in the firewall:
   - Fedora: `sudo firewall-cmd --add-port=5000/tcp`
   - Windows, PowerShell **as admin**:
     ```powershell
     New-NetFirewallRule -DisplayName "Dictionnaire" -Direction Inbound -Protocol TCP -LocalPort 5000 -Action Allow -Profile Any
     ```

On the client computer:
1. Check the connection:
   - Linux: `nc -zv <IP> 5000`
   - Windows: `Test-NetConnection <IP> -Port 5000`
2. Start a client with the server's IP:
   ```bash
   java -cp out gui.DictionnaireApp <IP> 5000
   ```

## 5. Many clients at once (30 clients × 3 words)

Linux:
```bash
for i in $(seq 1 30); do java -cp out cli.ConsoleUI localhost 5000 -- socket tcp udp > /dev/null & done; wait; echo done
```
Windows (expect `Count : 90`):
```powershell
1..30 | ForEach-Object { Start-Job { java -cp "$using:PWD\out" cli.ConsoleUI localhost 5000 -- socket tcp udp } } | Wait-Job | Receive-Job | Select-String "ms" | Measure-Object
```
Start the server with more threads (`... DictionaryServer 5000 50`) so clients don't wait in the queue.

## 6. Automated tests

The `tests/` folder compiles everything, starts the real server in a separate process and runs
37 edge-case tests (dictionary file, network, protocol) plus 4 load tests. Logs go to `tests/results/`.

| System | Command |
|---|---|
| Linux / macOS | `bash tests/run_linux.sh` |
| Windows | `tests\run_windows.bat` |

Add `--full` to include the 60 s idle-timeout test. Catalogue of the cases and latest results:
[tests/EdgeCases.md](../tests/EdgeCases.md).

## Troubleshooting

| Problem | Fix |
|---|---|
| `javac` not found | Install a JDK. Windows: `winget install EclipseAdoptium.Temurin.21.JDK`, then reopen the terminal |
| `Could not find or load main class` | Build first (step 1), from the project root |
| Server: port already in use | Another server is running. Stop it or use another port |
| Client: *Server unreachable* / *Offline* | Server not started, wrong IP, or firewall (step 4) |
| Works locally, not from another PC | Firewall, or Windows network set to *Public* (set it to *Private*) |
| *Did not answer in time* | All server threads busy. Give the server more threads |
| Odd characters in the Windows console | Run `chcp 65001`, or start the CLI with `--ascii` |
