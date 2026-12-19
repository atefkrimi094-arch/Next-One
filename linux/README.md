# BlackLeg CLI

For education only. The creator of this tool is not responsible for anything done with it.

A command line for reconnaissance work that has to be defensible afterwards. You write down who
authorised the work, the tool plans the steps with a local or cloud model, and every step is checked
against the scope before a process starts.

Python 3.10 or newer. Standard library only.

---

## Install

Prebuilt files are on the [releases page](https://github.com/atefkrimi094-arch/Next-One/releases/latest):

| File | Platform | Needs |
| --- | --- | --- |
| `blackleg_2.3.0_all.deb` | Debian, Ubuntu, Kali | nothing beyond Python 3.10+ |
| `blackleg-linux-x86_64` | Any x86-64 Linux | nothing |
| `blackleg.exe` | Windows 10 and later | nothing |

```bash
sudo apt install ./blackleg_2.3.0_all.deb    # Debian family, with the man page
chmod +x blackleg-linux-x86_64               # or the standalone binary
./blackleg-linux-x86_64 doctor
```

From source, with pip:

```bash
python3 -m pip install .          # from this directory
blackleg --version
```

Or run it without installing:

```bash
python3 -m blackleg doctor
```

Tools are optional at install time. `blackleg doctor` lists what is missing.

## Building the packages

```bash
./packaging/build-deb.sh          # -> dist/blackleg_<version>_all.deb
```

No root, no debhelper: the script lays out the tree and calls `dpkg-deb`. The package installs
`/usr/bin/blackleg`, the modules under `/usr/lib/python3/dist-packages/blackleg/`, a man page, and
the docs under `/usr/share/doc/blackleg/`.

Frozen binaries are built by PyInstaller from `packaging/entrypoint.py`:

```bash
pip install pyinstaller
python -m PyInstaller --onefile --console --name blackleg --distpath dist packaging/entrypoint.py
```

That produces `dist/blackleg` on Linux and `dist/blackleg.exe` on Windows. PyInstaller cannot cross
compile, so `.github/workflows/release.yml` builds the `.exe` on a Windows runner and the `.deb` and
standalone binary on Ubuntu, then publishes all four artifacts plus one checksum file for any `v*`
tag.

```bash
# Kali: everything is already there.
# Debian or Ubuntu:
sudo apt install nmap whois dnsutils whatweb sslscan nikto gobuster dnsrecon traceroute
```

---

## First run

```bash
blackleg scope new scope.json
$EDITOR scope.json
blackleg scope check scope.json
```

```json
{
  "authorized_by": "A. Krimi, engagement 2026-14",
  "reason": "External perimeter review of the corporate site",
  "targets": ["example.com", "10.20.0.0/24", "*.staging.example.com"],
  "allow_intrusive": false
}
```

Then plan, read the plan, and only then run it:

```bash
blackleg ask "check the TLS setup and web headers" --scope scope.json
blackleg ask "check the TLS setup and web headers" --scope scope.json --execute
```

```
planner: model
  1. curl_headers   example.com                  cheap check of what the site advertises
  2. sslscan        example.com                  certificate and cipher detail
  3. whatweb        example.com                  stack fingerprint

Run 3 step(s) against example.com? [y/N]
```

---

## Commands

| Command | What it does |
| --- | --- |
| `blackleg doctor` | Python, data directory, model endpoint, plugins, MCP servers, and which tools are installed |
| `blackleg guide` | The manual, printed in full; it ships inside the binary |
| `blackleg setup [--script bash\|powershell] [--write PATH] [--run] [--tool NAME]` | What is missing and how to get it. Nothing runs without `--run` |
| `blackleg plugins list\|dir` | Plugin files that loaded, and where to put them |
| `blackleg mcp servers\|tools\|call` | Configured MCP servers, the tools they offer, and a scoped call |
| `blackleg knowledge [TOPIC] [TERM] [--find TEXT] [--list NAME] [--json]` | What the output means, from the data inside the program |
| `blackleg models [--provider NAME]` | What the endpoint says it serves |
| `blackleg chat [--provider NAME] [--no-stream]` | A conversation with the model. Nothing runs |
| `blackleg tools [--risk passive\|active\|intrusive]` | The catalogue with risk tiers |
| `blackleg scope new <path>` | Write a blank scope file, refusing to overwrite |
| `blackleg scope check <path>` | Validate a scope file and print what it allows |
| `blackleg ask <objective> --scope <path>` | Plan only, nothing runs |
| `blackleg ask <objective> --scope <path> --execute` | Plan, confirm, run, write a report |

Options for `ask`:

| Flag | Effect |
| --- | --- |
| `--target <host>` | Use this target instead of the first entry in the scope; must be covered by it |
| `--provider <name>` | Use a provider from `config.json` instead of the default |
| `--mcp` | Offer the configured MCP tools to the planner as well |
| `--execute` | Actually run the steps. Without it, `ask` is a dry run |
| `--allow-intrusive` | Permit intrusive tools, but only if the scope file also allows them |
| `--no-ai` | Skip the model and use the deterministic playbook |
| `--yes` | Skip the confirmation prompt |
| `--json` | Print the plan as JSON, for scripts |

---

## Guard rails

Four checks happen before a process is built, in `Executor.prepare()`:

1. **Known tool.** The name must be in the catalogue. The model cannot invent one.
2. **Target in scope.** Exact host, subdomain of an entry, `*.` wildcard, IP inside a CIDR, or an
   exact IP. Everything else is refused.
3. **Risk tier.** Intrusive tools need `allow_intrusive: true` in the scope *and* `--allow-intrusive`
   on the command line. Two deliberate acts, not one.
4. **Binary present.** A missing tool is a refusal, not a crash.

Then the registry validates the target a second time when it builds the argv list, rejecting
anything that is not a plain host name or IP: no leading dash, no spaces, no shell metacharacters,
no URLs. Commands are lists passed to `subprocess.run` with no shell, so there is nothing to quote
and nothing to escape.

Refusals appear in the report under "Refused before running", with the reason.

---

## Models

Anything that speaks the OpenAI chat completions API works: Ollama, llama.cpp, LM Studio, vLLM, or a
hosted provider.

| Variable | Default | Meaning |
| --- | --- | --- |
| `BLACKLEG_LLM_BASE_URL` | `http://localhost:11434/v1` | API root, without `/chat/completions` |
| `BLACKLEG_LLM_MODEL` | `llama3.1` | Model name as the endpoint knows it |
| `BLACKLEG_LLM_API_KEY` | empty | Sent as a bearer token when set |
| `BLACKLEG_LLM_TIMEOUT` | `90` | Seconds before the plan request is abandoned |

```bash
# Local
ollama pull llama3.1
export BLACKLEG_LLM_BASE_URL=http://localhost:11434/v1
export BLACKLEG_LLM_MODEL=llama3.1

# Hosted
export BLACKLEG_LLM_BASE_URL=https://api.example.com/v1
export BLACKLEG_LLM_MODEL=their-model
export BLACKLEG_LLM_API_KEY=...
```

The model returns JSON only: a list of `{"tool", "target", "why"}` objects. Steps that name an
unknown tool, omit a target, or exceed six entries are dropped. If the endpoint is unreachable or
answers with junk, `ask` falls back to a playbook and says so:

```
planner: playbook
```

Nothing about the model is trusted. It is a planner that proposes; the executor decides.

---

## Getting the tools

`blackleg setup` reads `blackleg/install.py`, which maps every catalogue entry to an official
source and a command per platform. It prints the state of each tool and, for the missing ones, the
download page and the command:

```
missing   nmap_top       active
          $ sudo apt install -y nmap
            https://nmap.org/download
```

Nothing above runs. The three ways to act on it:

| Command | Effect |
| --- | --- |
| `blackleg setup --script bash` | Print an installer that updates `apt` and installs every package, deduplicated |
| `blackleg setup --write setup.sh` | Write that installer to a file and mark it executable |
| `blackleg setup --run [--yes]` | Run the printed commands, one confirmation each |

On Windows the table is honest: `dig`, `host`, `whois`, `sslscan`, `whatweb` and `nikto` have no
native build, so `setup` points at Kali in WSL rather than a `winget` id that does not exist. The
`.exe` carries its own Python, so the only thing ever missing is the external tool.

`blackleg guide` prints the same material inside the program, so a `.deb` installed on a machine
with no internet still explains itself.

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

Loaded tools join the catalogue and pass through the same four checks. A file that fails to import,
defines a bad name, or collides with a built-in is reported and skipped; the rest still load.

```bash
blackleg plugins list    # what loaded, with errors
blackleg plugins dir     # where to put files
```

A plugin is code running with your privileges. Read it before you drop it in.

---

## MCP servers

Model Context Protocol servers are declared in the same `config.json`:

```json
{
  "mcp": {
    "servers": {
      "files": {"command": ["npx", "-y", "@modelcontextprotocol/server-filesystem", "/tmp"]}
    }
  }
}
```

The client speaks JSON-RPC over the server's stdin and stdout: `initialize`, `tools/list`,
`tools/call`. Each command opens a short-lived session, calls once, and closes the pipes.

```bash
blackleg mcp servers                  # what is configured
blackleg mcp tools [--server NAME]    # every tool, and which argument takes the target
blackleg mcp call files read_file --scope scope.json --target example.com
blackleg ask "..." --scope scope.json --mcp   # let the planner choose from them too
```

A step that uses an MCP tool is named `mcp:<server>:<tool>` and carries one target from the scope
file. The target goes into whichever argument the tool calls `target`, `host`, `domain`, `url` or
`query`; a tool with no such argument is listed but never proposed, because a step with no target
has nothing for the scope guard to check.

MCP tools are treated as active. The server decides what the call is allowed to do, not BlackLeg.

---

## Chat

```bash
blackleg chat                 # default provider
blackleg chat --provider work # one from config.json
```

Streams tokens when the endpoint supports server-sent events and falls back to a plain request
when it does not. In here the model cannot run anything: it describes commands, you decide.

| Command | Effect |
| --- | --- |
| `:help` | The list |
| `:models` | Ask the endpoint what it serves |
| `:tools` | The catalogue and what is installed |
| `:knowledge dmarc` | What the reference data says about a term |
| `:clear` | Forget the conversation |
| `:save` | Write the transcript to the data directory |
| `:quit` | Leave |

---

## The reference data

`linux/blackleg/data/knowledge.json` is the source of truth: 101 entries in ten topics, each
with what the thing is, why it matters, what the owner should do, and a source URL. The app
carries a byte-identical copy in `android/app/src/main/assets/`, and a test fails when the two
drift. After editing the file, run:

```bash
python3 tools/sync-knowledge.py
```

| Command | Effect |
| --- | --- |
| `blackleg knowledge` | Topics, entry counts, and the lists |
| `blackleg knowledge headers` | One topic, in full |
| `blackleg knowledge headers hsts` | Entries in that topic that match a term |
| `blackleg knowledge --find dmarc` | Search every topic |
| `blackleg knowledge --list subdomains` | Print a list, one item per line |
| `blackleg knowledge --json` | The same, machine readable |

The planner gets the entries for the tools in the catalogue, and `chat` gets a compact brief.
The lists — subdomains, paths, ports — are prompts for a test plan, not facts.

---

## Sessions and reports

Each `--execute` run writes to `~/.local/share/blackleg/sessions/<timestamp>/`:

| File | Contents |
| --- | --- |
| `report.md` | Authorisation, every command as it ran, exit codes, trimmed output, refusals |
| `steps.jsonl` | One JSON object per step, with the tail of stdout and stderr |

Override the root with `BLACKLEG_HOME`.

---

## Adding a tool

Add one `Tool` entry in `blackleg/registry.py`:

```python
_register(
    Tool(
        name="mytool",
        binary="mytool",
        category="web",
        risk=ACTIVE,
        summary="What it does, in one line",
        accepts="domain or ip",
        build=lambda t: ["mytool", "--quiet", t],
    )
)
```

Rules: build an argv list, never a string; pass the target as its own argument; pick the least
aggressive flags that answer the question; mark it `INTRUSIVE` if it brute forces, fuzzes, or sends
payloads. The tests check that every builder starts with its binary and rejects hostile targets.

---

## Tests

```bash
python3 -m unittest discover -s tests -t . -v
```

Thirty tests over scope matching, target validation, argv construction, plan parsing and the
model-to-playbook fallback. No network, no tools required.
