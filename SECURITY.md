# Security policy

## Reporting a problem in BlackLeg

Please use GitHub's private vulnerability reporting on this repository (**Security** tab, then
**Report a vulnerability**). Do not open a public issue for anything that could be abused before a
fix is available.

Include:

- the version (`blackleg --version`, or the app version from About),
- what you did, what happened, and what you expected,
- a minimal reproduction if you have one.

You can expect an acknowledgement within a few days and a fix or a plan within 30 days for anything
confirmed. Credit is given in the release notes unless you ask otherwise.

## Scope

In scope, for the Android app: crashes, unsafe input handling, cleartext traffic, data stored or
leaked, and dependency vulnerabilities that affect it.

In scope, for the Linux CLI: any way to make it run a tool against a target outside the scope file,
any way to turn a target or a model answer into a shell command, any way to make the model reach a
process without passing the executor, and any way to leak the scope file or a session report.

Out of scope: the third-party services the app queries (Google Public DNS, rdap.org, crt.sh,
ipapi.co, the Internet Archive, NVD). Report those to the service that runs them. Also out of
scope: the fact that the tools can be pointed at public information, which is the entire point.

## What BlackLeg stores

The app stores one value: a boolean recording that you accepted the authorised-use notice. It lives
in a private `SharedPreferences` file and is excluded from cloud backup and device transfer. Query
results are never written to disk.

The CLI writes session reports and step logs under `~/.local/share/blackleg/sessions/`. They contain
the scope file contents, the commands that ran, and the output of those commands. Treat them as
engagement records: they may name a client and describe their systems. Nothing is uploaded.

## Model providers

If you configure a hosted model, the objective text, the scope targets and the tool catalogue go to
that provider on every `ask`. A local model keeps that traffic on your machine. BlackLeg never sends
command output to a model.

## Release signing

APKs published from this repository are signed with the Android debug key so that CI artifacts
install without setup. Verify the SHA-256 of anything you download against the release notes, and
build from source if you need a build you can fully trust.
