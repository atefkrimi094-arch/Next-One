"""The manual, shipped inside the program.

`blackleg guide` prints this. It is the same text that ships in the .deb, the
.exe and the standalone binary, so the instructions travel with the tool.
"""

from __future__ import annotations

from . import __version__

TEXT = """\
BlackLeg {version}
Reconnaissance planning for people who already hold written authorisation.

This is an educational project. Point it at systems you own or have been
engaged to test. The author of this tool is not responsible for how you use
it, and no scope file makes an unauthorised scan lawful.

---------------------------------------------------------------------------
WHAT IT DOES

  You describe an objective. A model, or a built-in playbook when no model is
  reachable, proposes steps. Each step names one tool from the catalogue and
  one target from your scope file. Four checks run before a process starts:
  the tool exists in the catalogue, the target is in scope, the risk tier is
  allowed, and the binary is installed. Anything else is refused and written
  into the report as a refusal.

  Commands are built as argument lists and started without a shell, so a
  target can never become a second command.

---------------------------------------------------------------------------
FIRST FIVE MINUTES

  1. blackleg doctor
       Python, data directory, model endpoint, and which tools are installed.

  2. blackleg setup
       For every tool that is missing: the official download page and the
       exact command for your platform. Nothing is installed unless you add
       --run. See "GETTING THE TOOLS" below.

  3. blackleg scope new scope.json
       A blank scope file. Fill in who authorised the work, why, and the
       targets. The tool refuses to run against anything else.

  4. blackleg ask "map the public surface" --scope scope.json
       Plans only. Add --execute to run, and answer the confirmation.

  5. Read the report.
       ~/.local/share/blackleg/sessions/<timestamp>/report.md
       The raw steps, with argv and exit codes, sit next to it in steps.jsonl.

---------------------------------------------------------------------------
GETTING THE TOOLS

  blackleg setup                 what is missing, and how to get it
  blackleg setup --script bash   print an installer to read first
  blackleg setup --write x.sh    write that installer to a file
  blackleg setup --run           run the install commands, one confirmation each
  blackleg setup --run --yes     run them without asking

  On Debian, Ubuntu and Kali the .deb pulls in python3 and the commands use
  apt. On Windows most of these tools have no native build; setup says so and
  points at Kali in WSL rather than pretending a winget id exists. The Windows
  .exe carries its own Python, so only the external tools are ever missing.

  The program never installs anything on its own. You run the command, or you
  let it run the exact command it printed.

---------------------------------------------------------------------------
THE MODEL

  Any OpenAI-compatible endpoint: Ollama, llama.cpp, LM Studio, vLLM, or a
  hosted provider. Without one, BlackLeg falls back to a deterministic
  playbook, so the tool is useful offline.

  Environment:
    BLACKLEG_LLM_BASE_URL   default http://localhost:11434/v1
    BLACKLEG_LLM_MODEL      default llama3.1
    BLACKLEG_LLM_API_KEY    bearer token, when the endpoint wants one

  File, ~/.config/blackleg/config.json:
    {{
      "provider": "ollama",
      "providers": {{
        "ollama": {{"base_url": "http://localhost:11434/v1", "model": "llama3.1"}},
        "work":   {{"base_url": "https://api.example.com/v1", "model": "gpt-4o-mini",
                    "api_key_env": "WORK_API_KEY"}}
      }}
    }}

  api_key_env names an environment variable; the key is never written into the
  file. The environment always wins over the file.

  blackleg models [--provider work]   what the endpoint serves
  blackleg chat   [--provider work]   a conversation, with :help for commands

  In chat the model cannot run anything. It describes commands; you decide.
  The transcript is saved with :save.

---------------------------------------------------------------------------
THE REFERENCE DATA

  101 entries in ten topics ship inside the program: ports, DNS
  records, HTTP headers, TLS, email authentication, web paths, fingerprints,
  registration and network path, risk and law, and how to read a session.
  Each entry says what the thing is, why it matters, and what the owner
  should do about it. The app carries the same file.

  The planner and chat send the relevant part of it to the model, so an
  answer about a missing header comes from this file rather than from the
  model's memory. A report also gains a "What the headers mean" table.

  blackleg knowledge                  the topics and the lists
  blackleg knowledge headers          one topic, in full
  blackleg knowledge headers hsts     one entry
  blackleg knowledge --find dmarc     search every topic
  blackleg knowledge --list ports     a plain list, one per line
  blackleg knowledge --json           machine readable

  The lists are subdomains, paths and ports. They are prompts for a test
  plan, not facts: a name is real only when it resolves, and only when you
  are authorised to look.

---------------------------------------------------------------------------
PLUGINS

  A plugin is one Python file in ~/.local/share/blackleg/plugins/ that defines
  TOOLS, a list of Tool objects:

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

  Its tools join the catalogue and pass through the same four checks. A plugin
  is code that runs with your privileges: read it before you drop it in.

  blackleg plugins list   what loaded, and what failed to load
  blackleg plugins dir    where to put files

---------------------------------------------------------------------------
MCP SERVERS

  Model Context Protocol servers are declared in the same config.json:

    "mcp": {{
      "servers": {{
        "files": {{"command": ["npx", "-y", "@modelcontextprotocol/server-filesystem", "/tmp"]}}
      }}
    }}

  blackleg mcp servers   what is configured and whether it starts
  blackleg mcp tools     every tool those servers offer
  blackleg ask "..." --scope scope.json --mcp
                         offer the MCP tools to the planner as well

  A step that uses an MCP tool carries one target from your scope file, handed
  to whichever argument the tool calls target, host, domain, url or query.
  Tools with no such argument are listed but never proposed: a step has to
  carry a target, or the scope guard has nothing to check.

  An MCP server runs with its own authority, not BlackLeg's. Read what you
  connect.

---------------------------------------------------------------------------
THE SCOPE FILE

  {{
    "authorized_by": "who signed off",
    "reason": "why the work is allowed",
    "targets": ["example.com"],
    "allow_intrusive": false
  }}

  Targets are plain host names or addresses. A step against anything else is
  refused before a process is built. Intrusive tools need allow_intrusive in
  the file and --allow-intrusive on the command line; one without the other is
  not enough.

---------------------------------------------------------------------------
WHAT IT WILL NOT DO

  - run a tool that is not in the catalogue
  - run against a target that is not in the scope file
  - run an intrusive tool without both permissions
  - pass a target through a shell
  - install software without being asked
  - scan anything by itself: every run starts with your command

---------------------------------------------------------------------------
TROUBLESHOOTING

  "could not reach the model"   The endpoint is down or the URL is wrong.
                                The playbook planner still works: --no-ai.

  "not installed"               blackleg setup, then blackleg doctor again.

  "not in scope"                The target is missing from the scope file, or
                                it is written differently there.

  A plugin did not load         blackleg plugins list prints the reason.

  Empty report                  The steps were planned but nothing ran; add
                                --execute.
"""


def text() -> str:
    return TEXT.format(version=__version__)
