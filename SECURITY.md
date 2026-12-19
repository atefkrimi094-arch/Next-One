# Security policy

## Reporting a problem in ReconLab

Please use GitHub's private vulnerability reporting on this repository
(**Security** tab, then **Report a vulnerability**). Do not open a public issue for anything
that could be abused before a fix is available.

Include:

- the app version and Android version,
- what you did, what happened, and what you expected,
- a minimal reproduction if you have one.

You can expect an acknowledgement within a few days and a fix or a plan within 30 days for
anything confirmed. Credit is given in the release notes unless you ask otherwise.

## Scope

In scope: the app itself. That means crashes, unsafe handling of input, cleartext traffic,
data stored or leaked by the app, and dependency vulnerabilities that affect it.

Out of scope: the third-party services the app queries (Google Public DNS, rdap.org, crt.sh,
ipapi.co). Report those to the service that runs them. Also out of scope: the fact that the
app can be used to look up public information, which is the entire point.

## What this app stores

Only one value: a boolean recording that you accepted the authorised-use notice. It lives in
a private `SharedPreferences` file and is excluded from cloud backup and device transfer.

Query results are never written to disk. There is no account system, no analytics and no
crash reporting.

## Release signing

APKs published from this repository are signed with the Android debug key so that CI
artifacts install without setup. Verify the SHA-256 of anything you download against the
release notes, and build from source if you need a build you can fully trust.
