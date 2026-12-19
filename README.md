# ReconLab

[![Android](https://github.com/atefkrimi094-arch/barrad/actions/workflows/android.yml/badge.svg)](https://github.com/atefkrimi094-arch/barrad/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-37E0A0.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-37E0A0.svg)](https://developer.android.com/about/versions/oreo)

**A field guide to passive reconnaissance, in your pocket.**

ReconLab is an Android app for people learning security. Every screen takes a domain or an IP
address, asks a public data source a question, and explains what the answer means. It is
deliberately passive: no port scanning, no brute forcing, no exploitation, no accounts, no
telemetry.

The point is not to give you a button that says "scan". The point is to show you the same
public records a defender sees, and teach you how to read them.

---

## What it does

### Passive recon

| Module | What you get | Source |
| --- | --- | --- |
| DNS lookup | A, AAAA, MX, TXT, NS, CNAME, SOA, CAA and PTR records | Google Public DNS over HTTPS |
| Registration data | Registrar, status, nameservers, key dates, network blocks | RDAP via rdap.org |
| Certificate logs | Every name that appears in a certificate issued for a domain | crt.sh |
| HTTP headers | Security header audit, information disclosure, security.txt | The target site over HTTPS |
| TLS certificate | Issuer, subject, SANs, validity, key size, chain length | A direct TLS handshake |
| IP and network | Address, network owner, ASN, coarse location | ipapi.co |

### Offline toolkit

| Module | What you get |
| --- | --- |
| Hash and encode | MD5, SHA-1, SHA-256, SHA-512, Base64, hex, URL encoding, ROT13, binary, plus decoders |
| JWT inspector | Header and claims, with warnings for `alg: none`, missing `exp` and expired tokens |
| Passphrases | Diceware-style generator over 1,700 words (about 10.7 bits each) with entropy maths, and a password strength estimator |
| Port reference | A searchable table of common services |

### Field notes

Nine short lessons cover scope, passive versus active work, DNS, Certificate Transparency,
security headers, TLS, the law, responsible disclosure and OPSEC.

A consent screen appears on first launch and can be reopened from About.

---

## What it deliberately does not do

- No port scanner, no directory brute forcing, no exploit modules.
- No accounts, no analytics, no crash reporting, no advertising SDKs.
- No cleartext traffic. The manifest pins `cleartextTrafficPermitted="false"`.
- No storage of results. Everything lives in memory and disappears when you leave the screen.

If you want an offensive toolkit, this is the wrong project. If you want to understand what
an offensive toolkit would see, and why it matters, keep reading.

---

## Privacy

Each lookup goes to a third-party public service, and those services see the name you query:

| Feature | Who sees the query |
| --- | --- |
| DNS | Google Public DNS |
| Registration | rdap.org, then the authoritative registry |
| Certificates | crt.sh |
| HTTP headers, TLS | the target host itself |
| IP details | ipapi.co |
| Hash, encode, JWT, passphrases | nobody, it is all local |

There is no backend. The app has no server component and no API keys to leak.

---

## Install

### From a release

1. Download `reconlab-<version>.apk` from the Releases page.
2. Allow installation from your browser or file manager when prompted.
3. Open the app and accept the authorised-use notice.

Release APKs in this repository are signed with the Android debug key so that CI artifacts
install without extra setup. That is fine for personal testing. Build your own signed APK
before publishing anywhere else.

### From source

Requirements: JDK 17 or newer, Android SDK with platform 35 and build tools 35.

```bash
git clone https://github.com/atefkrimi094-arch/barrad.git
cd reconlab
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`minSdk` is 26 (Android 8.0), `targetSdk` and `compileSdk` are 35.

---

## Tests

```bash
./gradlew testDebugUnitTest   # 15 JVM tests over the parsing and crypto helpers
./gradlew lintDebug           # Android lint
./gradlew assembleRelease     # R8, resource shrinking, ~1.4 MB APK
```

The unit tests cover the parts that can be checked without a network: digests against
published vectors, Base64 and hex round trips, ROT13, JWT warning logic, entropy ordering,
and target input cleaning.

---

## Project layout

```
app/src/main/java/dev/reconlab/app/
├── MainActivity.kt          edge-to-edge host, one activity
├── data/
│   ├── Http.kt              OkHttp client, JSON parsing, friendly errors
│   ├── Lessons.kt           the nine field notes
│   ├── Models.kt            result types shared with the UI
│   ├── Ports.kt             static port reference
│   ├── Prefs.kt             consent flag
│   ├── ReconRepository.kt   DNS, RDAP, crt.sh, headers, TLS, IP
│   ├── Targets.kt           input cleaning and validation
│   └── Toolkit.kt           hashes, encodings, JWT, passphrases
└── ui/
    ├── Components.kt        shared Compose building blocks
    ├── Nav.kt               navigation graph
    ├── screens/             one file per feature area
    └── theme/Theme.kt       colour and type scale
```

Stack: Kotlin 2.0, Jetpack Compose with Material 3, Navigation Compose, OkHttp,
kotlinx.serialization. No dependency injection framework, no database, no reflection beyond
what the platform needs.

### Design notes

- **Input hygiene.** Every target passes through `Targets.host()` before it reaches a request
  builder. Schemes, paths, queries, ports and bracketed IPv6 are stripped or unwrapped, and
  anything that is not a plausible name or address is rejected.
- **HTTPS only.** Cleartext is disabled at the platform level, so a mistake in a URL fails
  loudly instead of quietly downgrading.
- **Errors are for humans.** `friendlyMessage()` turns timeouts, DNS failures and TLS failures
  into one sentence, without leaking stack traces or request details.
- **No state on disk.** The only persisted value is the consent flag.
- **R8 in release.** The release build is minified and resource-shrunk. Keep rules for
  kotlinx.serialization live in `app/proguard-rules.pro`.

---

## Ethics and the law

Reconnaissance is legal or illegal based on permission, not intent. Reading public records is
generally fine. Sending crafted requests to a system you do not own is not, even if the
response is an error page. Most computer misuse laws, including the US CFAA and the UK
Computer Misuse Act, turn on unauthorised access, and privacy law is a separate problem again.

Use this app on:

- domains and addresses you own,
- your own lab, VPS or home network,
- assets covered by a scope document you have read and signed,
- public data about your own organisation.

The lessons in the app expand on this. Read them before you use the recon screens.

---

## Contributing

Issues and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first,
and note that pull requests adding scanning, exploitation or credential-harvesting features
will be closed.

## Security

See [SECURITY.md](SECURITY.md) for how to report a problem with the app itself.

## Licence

MIT. See [LICENSE](LICENSE).
