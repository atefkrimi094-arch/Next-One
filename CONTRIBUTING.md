# Contributing

Thanks for taking a look. BlackLeg has a narrow purpose: teach reconnaissance through public data
and authorised work, without handing anyone an attack tool.

## What is welcome

- Bug fixes, especially around parsing third-party responses that change shape.
- New passive data sources, in the app or in the CLI catalogue.
- New catalogue tools that are genuinely useful for authorised work, with a risk tier that matches
  what they do.
- Corrections to the lessons, or new lessons on the same theme.
- Accessibility work in the app: contrast, touch targets, screen reader labels, large fonts.
- Translations. Most user-facing text is still in Kotlin literals; moving it into `strings.xml` as
  part of a translation is a good first contribution.

## What will be closed

- Exploit modules, payload delivery, credential attacks, evasion, post-exploitation.
- Anything that collects personal data about individuals, or aggregates people.
- Analytics, advertising or crash-reporting SDKs.
- Features that require a backend service or an API key baked into the app.
- A catalogue tool that runs without a scope check, or that builds a shell string.

If you are unsure whether an idea fits, open an issue and ask before writing code.

## Workflow

1. Fork the repository and create a branch from `main`.
2. Keep changes focused. One idea per pull request.
3. Run the checks for the half you touched:

   ```bash
   cd android && ./gradlew testDebugUnitTest lintDebug assembleRelease
   cd linux   && python3 -m unittest discover -s tests -t . -v
   ```

4. Describe what changed and why. If the change affects a screen or a command, say how you verified
   it.
5. New logic needs a test. In the app, that means `data/` with a JVM test; in the CLI, a case in
   `linux/tests/`.

## Code style

**Kotlin and Compose**

- Kotlin official style, 4-space indentation, no wildcard imports.
- Keep screens thin; parsing and formatting live in `data/`.
- Comments explain *why*, never *what*. If the code needs a paragraph to explain what it does,
  rename something instead.

**Python**

- Standard library only. No new dependency without a strong reason in the pull request.
- Type hints on public functions, `from __future__ import annotations` at the top.
- Commands are argv lists. Never `shell=True`, never `os.system`, never a formatted string that
  reaches a process.
- Every new tool gets a risk tier and a `check_target()` path. Mark it `INTRUSIVE` if it brute
  forces, fuzzes or sends payloads.

## Commit messages

Short imperative subject line, then a body explaining the reason if it is not obvious.

```
Add CAA record support to the DNS screen

crt.sh and Google DNS both return CAA now, and the certificate lesson
refers to it without the app being able to show one.
```

## Licence

By contributing you agree that your work is released under the MIT licence.
