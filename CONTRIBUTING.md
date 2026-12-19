# Contributing

Thanks for taking a look. This project has a narrow purpose: teach passive reconnaissance
through public data, without handing anyone an attack tool.

## What is welcome

- Bug fixes, especially around parsing third-party responses that change shape.
- New passive data sources that answer a question with public records.
- Corrections to the lessons, or new lessons on the same theme.
- Accessibility work: contrast, touch targets, screen reader labels, large font support.
- Translations. Most user-facing text currently lives in Kotlin literals; moving it into
  `strings.xml` as part of a translation is a good first contribution.

## What will be closed

- Port scanners, brute forcers, fuzzers, exploit modules, credential stuffing helpers.
- Anything that collects personal data about individuals, or aggregates people.
- Analytics, advertising or crash-reporting SDKs.
- Features that require an API key or a backend service.

If you are unsure whether an idea fits, open an issue and ask before writing code.

## Workflow

1. Fork the repository and create a branch from `main`.
2. Keep changes focused. One idea per pull request.
3. Run the checks before pushing:

   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleRelease
   ```

4. Describe what changed and why. If the change affects a screen, say how you verified it.
5. New logic belongs in `data/` with a unit test. UI-only changes do not need one.

## Code style

- Kotlin official style, 4-space indentation, no wildcard imports.
- Compose: keep screens thin, put parsing and formatting in `data/`.
- Comments explain *why*, never *what*. If the code needs a paragraph to explain what it
  does, rename something instead.
- No new dependencies without a short justification in the pull request. The current set is
  deliberately small.

## Commit messages

Short imperative subject line, then a body explaining the reason if it is not obvious.

```
Add CAA record support to the DNS screen

crt.sh and Google DNS both return CAA now, and the certificate lesson
refers to it without the app being able to show one.
```

## Licence

By contributing you agree that your work is released under the MIT licence.
