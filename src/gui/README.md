# GUI: Dictionnaire desktop app

Desktop client of the dictionary, in **Java Swing** (included in the JDK, nothing to install).
It uses the real socket client (`client.DictionaryClient`): every definition comes from the server.

```bash
java -cp out gui.DictionnaireApp [host] [port]
```
Build and run commands: [docs/HOW_TO_RUN.md](../../docs/HOW_TO_RUN.md).

## Screens

- **Dictionary:** search, loading, definition, not found (with suggestions), server unreachable
  (with *Try again* and *Change server*), word refused by the server.
- **History:** previous searches; click one to look it up again.
- **About:** how a search travels, protocol details, shortcuts.
- **Connection status** (bottom left): click it to change the server.

Shortcuts: **Enter** look up · **Esc** clear / back · **Ctrl+K** search field · **Ctrl+1/2/3** pages.

## Code

| Folder | Content |
|---|---|
| `DictionnaireApp`, `AppShell` | Window, navigation, shortcuts |
| `service/` | Networking and state: `DictionaryService`, `HistoryStore`, `Settings` |
| `views/` | `DictionaryView`, `HistoryView`, `AboutView`, `ServerDialog` |
| `components/` | Reusable widgets: search field, buttons, chips, sidebar, layouts, animations |
| `theme/` | Colours, fonts, drawn icons and logo |

## How it handles the network

- **Background thread:** all socket calls run on one thread (`dictionary-network`), so the window
  never freezes. Results come back to the Swing thread with `SwingUtilities.invokeLater`.
- **One request at a time:** a double Enter doesn't send the word twice.
- **Server not started:** the status shows *Offline*, the app retries every 5 s and turns green
  by itself.
- **Connection dropped:** the app reconnects and replays the request. A `PING` every 20 s keeps
  the connection alive.
- **Closing the window** sends `QUIT`.
- **Saved data:** history and the last server go in `~/.dictionnaire/`.
