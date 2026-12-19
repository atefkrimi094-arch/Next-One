# BlackLeg

[![Android](https://github.com/atefkrimi094-arch/Next-One/actions/workflows/android.yml/badge.svg)](https://github.com/atefkrimi094-arch/Next-One/actions/workflows/android.yml)
[![Linux CLI](https://github.com/atefkrimi094-arch/Next-One/actions/workflows/python.yml/badge.svg)](https://github.com/atefkrimi094-arch/Next-One/actions/workflows/python.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-37E0A0.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-37E0A0.svg)](https://developer.android.com/about/versions/oreo)
[![Python 3.10+](https://img.shields.io/badge/Python-3.10%2B-37E0A0.svg)](https://www.python.org)

BlackLeg is a reconnaissance toolkit for people learning security, in two halves that share one
idea: a target is only touched when it is written down, in advance, in a file you had to sign.

| | What it is | Where |
| --- | --- | --- |
| **Android app** | Passive recon, an offline toolkit and nine field notes, in your pocket | [`android/`](android/) |
| **Linux CLI** | A scope-guarded command line that plans work with a local or cloud model and drives Kali tools | [`linux/`](linux/) |

Both halves are small on purpose. The app reads public records and explains them. The CLI runs
real tools, but only against targets covered by a scope file, and only at the risk tier that file
allows.

---

## The Linux CLI

```bash
cd linux
python3 -m pip install .

blackleg doctor                      # what is installed, and which model is configured
blackleg tools --risk passive        # the catalogue, by risk tier
blackleg scope new scope.json        # a scope file you must fill in
blackleg ask "check the TLS setup" --scope scope.json            # plan only
blackleg ask "check the TLS setup" --scope scope.json --execute  # plan and run
```

A scope file names the person who authorised the work, the reason, and the targets:

```json
{
  "authorized_by": "A. Krimi, engagement 2026-14",
  "reason": "External perimeter review of the corporate site",
  "targets": ["example.com", "10.20.0.0/24"],
  "allow_intrusive": false
}
```

Every step passes four checks before a process is built: the tool exists in the catalogue, the
target is covered by the scope, the risk tier is allowed, and the binary is on `PATH`. Commands
are built as argument lists, never as shell strings, so a target cannot become a second command.
Refusals are recorded in the report rather than silently dropped.

The model is a planner, not a shell. It may choose a tool name, a target from the scope, and one
sentence of reasoning. Anything else is discarded, and the executor re-checks every step anyway.
With no model configured, a deterministic playbook takes over, so the tool works offline.

Point it at anything that speaks the OpenAI chat completions API:

```bash
# Local, via Ollama
export BLACKLEG_LLM_BASE_URL=http://localhost:11434/v1
export BLACKLEG_LLM_MODEL=llama3.1

# Or a hosted provider
export BLACKLEG_LLM_BASE_URL=https://api.example.com/v1
export BLACKLEG_LLM_MODEL=their-model
export BLACKLEG_LLM_API_KEY=...
```

Details: [`linux/README.md`](linux/README.md), [`docs/scope.md`](docs/scope.md),
[`docs/tools.md`](docs/tools.md).

---

## The Android app

Every screen takes a domain or an IP address, asks a public data source a question, and explains
what the answer means. It is deliberately read-only: no port scanning, no brute forcing, no
exploitation, no accounts, no telemetry.

### Passive recon

| Module | What you get | Source |
| --- | --- | --- |
| DNS lookup | A, AAAA, MX, TXT, NS, CNAME, SOA, CAA and PTR records | Google Public DNS over HTTPS |
| Registration data | Registrar, status, nameservers, key dates, network blocks | RDAP via rdap.org |
| Certificate logs | Every name that appears in a certificate issued for a domain | crt.sh |
| HTTP headers | Security header audit, information disclosure, security.txt | The target site over HTTPS |
| TLS certificate | Issuer, subject, SANs, validity, key size, chain length | A direct TLS handshake |
| IP and network | Address, network owner, ASN, coarse location | ipapi.co |

### Read-only probes

| Module | What you get | Source |
| --- | --- | --- |
| HTTP methods | The `Allow` header, and whether TRACE echoes requests back | OPTIONS, HEAD and TRACE only |
| Published files | robots.txt, sitemap.xml, security.txt and humans.txt, with content | The target site over HTTPS |
| Technology | Server, X-Powered-By and signature matches for 25 common products | One homepage request |
| Email security | SPF, DMARC and DKIM checks with a grade out of 100 | DNS TXT and MX records |
| Archive history | Wayback Machine URLs, filtered for the ones worth reading | The Internet Archive CDX API |
| Vulnerability lookup | NVD records by keyword, with CVSS score and severity | The NIST NVD API |

The probes send only safe HTTP methods. POST, PUT, PATCH and DELETE are never used, because they
can change data on a server.

### Offline toolkit

| Module | What you get |
| --- | --- |
| Hash and encode | MD5, SHA-1, SHA-256, SHA-512, Base64, hex, URL encoding, ROT13, binary, plus decoders |
| JWT inspector | Header and claims, with warnings for `alg: none`, missing `exp` and expired tokens |
| Passphrases | Diceware-style generator over 1,700 words (about 10.7 bits each) with entropy maths |
| Port reference | A searchable table of common services |

### Field notes

Nine short lessons cover scope, passive versus active work, DNS, Certificate Transparency,
security headers, TLS, the law, responsible disclosure and OPSEC. A consent screen appears on
first launch and can be reopened from About.

---

## What BlackLeg deliberately does not do

- No exploit modules, no credential harvesting, no evasion.
- No accounts, no analytics, no crash reporting, no advertising SDKs.
- No cleartext traffic in the app; the manifest pins `cleartextTrafficPermitted="false"`.
- No storage of results in the app. Everything lives in memory and disappears when you leave the
  screen. The CLI writes a session report, because that is the deliverable.

---

## Privacy

The app has no backend. Each lookup goes to a third-party public service, and those services see
the name you query: Google Public DNS for DNS, rdap.org for registration, crt.sh for certificates,
ipapi.co for IP details, the Internet Archive for history, NVD for vulnerabilities, and the target
host itself for headers, TLS, files, technology and method probes.

The CLI runs on your machine, sends nothing anywhere except the tools you ask it to run, and calls
a model only if you configure one. If you use a hosted provider, your objective text and scope
targets go to that provider. Use a local model if that matters to you.

---

## Install

### Android, from a release

1. Download `blackleg-<version>.apk` from the Releases page.
2. Allow installation from your browser or file manager when prompted.
3. Open the app and accept the authorised-use notice.

Release APKs in this repository are signed with the Android debug key so CI artifacts install
without extra setup. That is fine for personal testing. Build your own signed APK before
publishing anywhere else.

### Android, from source

Requirements: JDK 17 or newer, Android SDK with platform 35 and build tools 35.

```bash
# the repository is Next-One; the project is BlackLeg
git clone https://github.com/atefkrimi094-arch/Next-One.git
cd Next-One/android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`minSdk` is 26 (Android 8.0), `targetSdk` and `compileSdk` are 35.

### Linux CLI

Four ways to get it, all from the [latest release](https://github.com/atefkrimi094-arch/Next-One/releases/latest):

| File | Platform | Needs |
| --- | --- | --- |
| `blackleg_2.1.0_all.deb` | Debian, Ubuntu, Kali | Python 3.10+ (already there) |
| `blackleg-linux-x86_64` | Any x86-64 Linux | nothing |
| `blackleg.exe` | Windows 10 and later | nothing |
| source | anywhere with Python 3.10+ | a compiler-free `pip install` |

**Debian, Ubuntu, Kali**

```bash
sudo apt install ./blackleg_2.1.0_all.deb
blackleg --version
man blackleg
```

`apt` pulls in `python3` if it is somehow missing. Installs to `/usr/bin/blackleg`, the package to
`/usr/lib/python3/dist-packages/blackleg/`, a man page and `/usr/share/doc/blackleg/`. Remove it with
`sudo apt remove blackleg`.

**Standalone Linux binary**

```bash
chmod +x blackleg-linux-x86_64
./blackleg-linux-x86_64 doctor
```

One file, no Python needed. Useful on a target box you do not want to install anything on.

**Windows**

Download `blackleg.exe` and run it from PowerShell or Command Prompt:

```powershell
.\blackleg.exe doctor
.\blackleg.exe scope new scope.json
.\blackleg.exe ask "check the TLS setup" --scope scope.json --execute
```

Windows ships `curl.exe`, so `curl_headers` works out of the box. `nmap` has a Windows installer;
`dig`, `whois`, `sslscan`, `nikto` and `gobuster` are mostly Linux tools, so expect
`blackleg doctor` to list them as missing. The scope guard, the planner, the playbooks and the
reports all work regardless.

**From source**

```bash
# the repository is Next-One; the project is BlackLeg
git clone https://github.com/atefkrimi094-arch/Next-One.git
cd Next-One/linux
python3 -m pip install .
blackleg doctor
```

On Kali, `nmap`, `whois`, `dnsutils`, `whatweb`, `sslscan`, `nikto`, `gobuster`, `dnsrecon` and
`traceroute` are already installed. On Debian or Ubuntu:

```bash
sudo apt install nmap whois dnsutils whatweb sslscan nikto gobuster dnsrecon traceroute
```

Missing tools are reported and skipped, never silently guessed at.

---

## Tests

```bash
cd android && ./gradlew testDebugUnitTest lintDebug assembleRelease
cd linux   && python3 -m unittest discover -s tests -t .
```

The Android tests cover the parts that can be checked without a network: digests against published
vectors, Base64 and hex round trips, ROT13, JWT warning logic, entropy ordering and target input
cleaning. The Linux tests cover scope matching, target validation, command building and plan
parsing.

---

## Project layout

```
.
├── android/                 the Android app (Kotlin, Compose, Gradle)
│   └── app/src/main/java/dev/blackleg/app/
│       ├── data/            HTTP, models, repository, toolkit, lessons
│       └── ui/              components, navigation, screens, theme
├── linux/                   the CLI (Python, standard library only)
│   ├── blackleg/
│   │   ├── scope.py         authorisation and target matching
│   │   ├── registry.py      the tool catalogue and argv builders
│   │   ├── executor.py      the only place a process is started
│   │   ├── llm.py           OpenAI-compatible client
│   │   ├── planner.py       model planning, with validation
│   │   ├── playbooks.py     deterministic fallback plans
│   │   ├── report.py        markdown session report
│   │   └── cli.py           argument parsing and the ask flow
│   └── tests/
├── docs/                    scope model and tool catalogue notes
└── .github/workflows/       Android and Linux CI
```

Android stack: Kotlin 2.0, Jetpack Compose with Material 3, Navigation Compose, OkHttp,
kotlinx.serialization. No dependency injection framework, no database.

Linux stack: Python standard library only. No SDK, no framework, no vendored client.

### Design notes

- **Input hygiene.** Every target passes through a validator before it reaches a request builder or
  an argv list. Schemes, paths, queries, ports and bracketed IPv6 are stripped or unwrapped, and
  anything that is not a plausible name or address is rejected.
- **Two independent guards.** The CLI checks the target against the scope, and the registry checks
  the target again when it builds the command. A bug in one is not enough to reach a process.
- **Errors are for humans.** Timeouts, DNS failures and TLS failures become one sentence, without
  stack traces or request details.
- **No state on disk in the app.** The only persisted value is the consent flag. The CLI keeps
  session logs because a report has to survive the terminal.

---

## Ethics and the law

Reconnaissance is legal or illegal based on permission, not intent. Reading public records is
generally fine. Sending crafted requests to a system you do not own is not, even if the response is
an error page. Most computer misuse laws, including the US CFAA and the UK Computer Misuse Act,
turn on unauthorised access, and privacy law is a separate problem again.

Use BlackLeg on:

- domains and addresses you own,
- your own lab, VPS or home network,
- assets covered by a scope document you have read and signed,
- public data about your own organisation.

The scope file in the CLI exists to make that list explicit. Do not edit it to say something you
cannot defend.

---

## Contributing

Issues and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first, and note
that pull requests adding exploitation, credential harvesting or evasion features will be closed.

## Security

See [SECURITY.md](SECURITY.md) for how to report a problem with BlackLeg itself.

## Licence

MIT. See [LICENSE](LICENSE).
