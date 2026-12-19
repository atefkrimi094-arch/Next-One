"""An interactive session with the model.

Not a planner: this is where you think out loud. The assistant can describe a
command, but it cannot run one. Running stays with `blackleg ask`, which is the
only path that touches a process.
"""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Callable

from . import __version__, config, knowledge, registry
from .llm import LLM, LLMError

SYSTEM = """You are BlackLeg, a reconnaissance assistant for an engineer who holds
written authorisation for the targets they name.

- Be concrete: name the tool, the flags, and what the output would tell them.
- You cannot run anything. Describe what you would run and let the operator decide.
- Ask for the authorisation before helping with a target nobody has named.
- Prefer passive checks first, and say plainly when a step would be intrusive.
"""

HELP = """\
:help      this list
:models    ask the endpoint what models it serves
:knowledge what the reference data says about a term
:tools     list the tool catalogue and what is installed
:clear     forget the conversation so far
:save      write the transcript to the data directory
:quit      leave
"""


def grounded(base: str = SYSTEM) -> str:
    """The system prompt plus the reference data that ships with the program."""
    try:
        return base + "\n\n" + knowledge.brief()
    except LookupError:
        return base


class Transcript:
    def __init__(self, system: str = SYSTEM) -> None:
        self.messages: list[dict] = [{"role": "system", "content": system}]

    def add(self, role: str, content: str) -> None:
        self.messages.append({"role": role, "content": content})

    def drop_last(self) -> None:
        if len(self.messages) > 1:
            self.messages.pop()

    def markdown(self, model: str) -> str:
        stamp = datetime.now(timezone.utc).isoformat(timespec="seconds")
        lines = [f"# BlackLeg chat, {stamp}", f"model: {model}", ""]
        for message in self.messages[1:]:
            speaker = "You" if message["role"] == "user" else "BlackLeg"
            lines.append(f"**{speaker}**")
            lines.append("")
            lines.append(message["content"].strip())
            lines.append("")
        return "\n".join(lines)


def repl(
    llm: LLM,
    provider: str = "",
    out: Callable[..., None] = print,
    ask: Callable[[str], str] = input,
    stream: bool = True,
    system: str = SYSTEM,
) -> int:
    transcript = Transcript(system)
    where = f" ({provider})" if provider else ""
    out(f"blackleg {__version__}{where}: {llm.config.model} at {llm.config.base_url}")
    out(":help for commands, :quit to leave. Nothing you type here runs a command.")

    while True:
        try:
            line = ask("\nyou> ")
        except (EOFError, KeyboardInterrupt):
            out("")
            return 0

        line = line.strip()
        if not line:
            continue

        if line.startswith(":"):
            command = line.lower()
            if command in {":quit", ":q", ":exit"}:
                return 0
            if command == ":help":
                out(HELP)
            elif command == ":clear":
                transcript.messages = transcript.messages[:1]
                out("conversation cleared")
            elif command == ":models":
                try:
                    for name in llm.models():
                        out(f"  {name}")
                except LLMError as exc:
                    out(f"error: {exc}")
            elif command == ":tools":
                for tool in registry.catalogue():
                    mark = "ok " if tool.available() else "-- "
                    out(f"  {mark}{tool.name:<14} {tool.risk:<9} {tool.summary}")
            elif command.startswith(":knowledge"):
                query = line[len(":knowledge"):].strip()
                if not query:
                    out("usage: :knowledge dmarc")
                    continue
                hits = knowledge.find(query)[:3]
                if not hits:
                    out(f"nothing in the reference data matches {query!r}")
                for tid, entry in hits:
                    out(f"  {entry['term']} [{tid}]")
                    out(f"    {entry['meaning']}")
                    out(f"    why: {entry['matters']}")
            elif command == ":save":
                out(f"transcript  {_save(transcript, llm.config.model)}")
            else:
                out(f"unknown command {line}; :help lists them")
            continue

        transcript.add("user", line)
        out("blackleg> ", end="")
        answer = ""
        try:
            if stream:
                pieces = []
                for piece in llm.stream(transcript.messages):
                    pieces.append(piece)
                    out(piece, end="", flush=True)
                answer = "".join(pieces)
            if not answer:
                answer = llm.chat(transcript.messages)
                out(answer, end="")
            out("")
        except LLMError as exc:
            transcript.drop_last()
            out("")
            out(f"error: {exc}")
            continue

        transcript.add("assistant", answer.strip())


def _save(transcript: Transcript, model: str):
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    folder = config.home() / "sessions" / f"{stamp}-chat"
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / "chat.md"
    path.write_text(transcript.markdown(model), encoding="utf-8")
    return path
