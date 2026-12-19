# The assistant, plugins and MCP

Three surfaces, one rule: the model proposes, the program decides what is allowed.

For education only. The creator of BlackLeg is not responsible for anything done with it.

---

## What each surface can do

| Surface | Talks to a model | Runs a local tool | Calls an MCP server | Loads a plugin |
| --- | --- | --- | --- | --- |
| Linux CLI | `chat`, `ask` | `ask --execute` | `mcp`, `ask --mcp` | yes |
| Windows `.exe` | same code, same commands | same | same | yes |
| Android app | Assistant screen | no | no | no |

The Android app has no shell, so its assistant can only reach the six read-only lookups built into
the app: DNS, HTTP headers, TLS, certificate logs, email security and IP details. The CLI can
reach the tools in its catalogue, and the MCP servers you declare.

---

## Getting the tools

The CLI never installs software by itself. `blackleg setup` maps every catalogue entry to an
official source and a command, and prints it:

```
missing   nmap_top       active
          $ sudo apt install -y nmap
            https://nmap.org/download
```

| Command | Effect |
| --- | --- |
| `blackleg setup` | Print the state of every tool and how to get the missing ones |
| `blackleg setup --script bash` | Print an installer that can be read before it is run |
| `blackleg setup --write setup.sh` | Save that installer to a file |
| `blackleg setup --run` | Run the printed commands, one confirmation each |
| `blackleg setup --run --yes` | Run them without asking |

The same text is inside the program: `blackleg guide`. A machine with no internet still explains
itself.

On Windows most of these tools have no native build. `setup` says so and points at Kali in WSL
rather than naming a package that does not exist. The `.exe` carries its own Python, so the only
thing missing is the external tool.

---

## Plugins

A plugin is one Python file in `~/.local/share/blackleg/plugins/` that defines `TOOLS`:

```python
from blackleg.registry import Tool, ACTIVE

TOOLS = [
    Tool(
        name="whois_lite",
        binary="whois",
        category="registration",
        risk=ACTIVE,
        summary="Registration record, trimmed to the registrar",
        accepts="domain",
        build=lambda target: ["whois", target],
    )
]
```

Loaded tools join the catalogue. They pass the same four checks as the built-ins: the name exists,
the target is in scope, the risk tier is allowed, and the binary is installed.

A plugin that fails to import, declares a bad name, or collides with a built-in is reported and
skipped. The rest still load.

```bash
blackleg plugins list   # what loaded, and why anything did not
blackleg plugins dir    # where files go
```

A plugin is code running with your privileges. Read it before you drop it in.

---

## MCP servers

Model Context Protocol servers are declared in `~/.config/blackleg/config.json`:

```json
{
  "mcp": {
    "servers": {
      "files": {"command": ["npx", "-y", "@modelcontextprotocol/server-filesystem", "/tmp"]}
    }
  }
}
```

The client speaks JSON-RPC over the server's stdin and stdout, using three methods:
`initialize`, `tools/list`, `tools/call`. Each command opens a short session, calls once, and
closes the pipes.

```bash
blackleg mcp servers                 # what is configured
blackleg mcp tools                   # every tool, with the argument that takes a target
blackleg mcp call files read_file --scope scope.json --target example.com
blackleg ask "..." --scope scope.json --mcp
```

### How a target reaches an MCP tool

A step is named `mcp:<server>:<tool>` and carries exactly one target from the scope file. That
target goes into whichever argument the tool calls `target`, `host`, `domain`, `url` or `query`.

A tool with none of those arguments is listed by `mcp tools` but never proposed to the planner.
A step with no target has nothing for the scope guard to check, so it is not a step this program
will run.

### What the guard does and does not cover

The scope check runs before the call, as it does for a local tool. After that, the server decides
what the call is allowed to do. A filesystem server can read files; that is its job, and it is not
bounded by your scope file. Read what you connect, and give each server the least access you can.

---

## Chat

```bash
blackleg chat                  # the default provider
blackleg chat --provider work  # one named in config.json
```

Streams tokens when the endpoint supports server-sent events, and falls back to a single request
when it does not. The transcript stays in memory until `:save` writes it to
`~/.local/share/blackleg/sessions/`.

In chat the model cannot run anything. It describes a command; you decide whether to run it.

---

## The Android assistant

Set the endpoint once, in Assistant, then the settings icon:

- Base URL, for example `http://192.168.1.20:11434/v1` for Ollama on a laptop on the same Wi-Fi,
  or `https://api.example.com/v1` for a hosted provider.
- Model name, for example `llama3.1`.
- API key, only if the endpoint asks for one.

The model can call six functions, all read-only, all limited to the host named in the question.
The app shows each call as it happens. There is no shell and no scanner behind them.

The key is kept in the app's private storage and sent only to the endpoint you name. Prefer a key
with a small budget, and use "Forget this endpoint" on a shared device.

---

## The reference data

One JSON file, `linux/blackleg/data/knowledge.json`, ships inside the `.deb`, the `.exe`, the
standalone binary and the APK. Ten topics, 101 entries, each with a meaning, a reason it matters,
the owner's fix and a source. The app reads a copy in its assets; `tools/sync-knowledge.py`
copies the file and a test fails when the two differ.

| Surface | How it uses the file |
| --- | --- |
| `ask` | The planner receives the entries for the tools in the catalogue |
| `chat` | The system prompt carries a compact brief, and `:knowledge` looks up a term |
| `ask --execute` | The report gains a "What the headers mean" table after a header check |
| `doctor` | Prints the entry count, and says when the file is missing |
| Android assistant | The system prompt carries the brief, and each tool step shows its topic summary |
| Android Reference screen | Browse every topic, from Field notes |

A missing file is a packaging bug, not a normal state: `doctor` says so, and `knowledge` exits
with a message instead of pretending the topic is empty.

---

## Configuration

`~/.config/blackleg/config.json`, with `BLACKLEG_CONFIG` to point elsewhere:

```json
{
  "provider": "ollama",
  "providers": {
    "ollama": {"base_url": "http://localhost:11434/v1", "model": "llama3.1"},
    "work": {
      "base_url": "https://api.example.com/v1",
      "model": "gpt-4o-mini",
      "api_key_env": "WORK_API_KEY"
    }
  },
  "mcp": {"servers": {}}
}
```

`api_key_env` names an environment variable. The key itself is never written to the file. The
environment variables `BLACKLEG_LLM_BASE_URL`, `BLACKLEG_LLM_MODEL` and `BLACKLEG_LLM_API_KEY`
always win over the file.
