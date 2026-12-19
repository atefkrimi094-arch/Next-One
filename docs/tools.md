# The tool catalogue

Twelve tools, each with a risk tier and an argv builder. The tier decides what has to be true
before it runs.

## Tiers

| Tier | Meaning | Needs |
| --- | --- | --- |
| `passive` | Reads a registry or a resolver. Nothing is sent to the target. | A target in scope |
| `active` | Sends requests to the target: a TCP connect, a TLS handshake, a homepage fetch. | A target in scope |
| `intrusive` | Brute forces or fuzzes: many requests, payloads, a wordlist. | A target in scope, `allow_intrusive` in the scope file, and `--allow-intrusive` on the command line |

## Catalogue

| Name | Tier | What it does | Binary | Accepts |
| --- | --- | --- | --- | --- |
| `dig` | passive | Resolver query in short form | `dig` | domain or ip |
| `host` | passive | Forward and reverse lookups through the system resolver | `host` | domain or ip |
| `whois` | passive | Registration record for a domain or IP network | `whois` | domain or ip |
| `curl_headers` | active | Response headers over HTTPS | `curl` | domain or ip |
| `dnsrecon` | active | Standard DNS enumeration, no brute force | `dnsrecon` | domain |
| `nmap_top` | active | TCP connect scan of the 100 most common ports | `nmap` | domain or ip |
| `nmap_web` | active | TCP connect scan of common web ports with light service detection | `nmap` | domain or ip |
| `sslscan` | active | TLS versions, ciphers and certificate details | `sslscan` | domain or ip |
| `traceroute` | active | Path to the host, numeric only | `traceroute` | domain or ip |
| `whatweb` | active | Technology fingerprint of the homepage | `whatweb` | domain or ip |
| `gobuster_dir` | intrusive | Directory brute force with a small wordlist and ten threads | `gobuster` | domain or ip |
| `nikto` | intrusive | Web server misconfiguration scan, time capped at two minutes | `nikto` | domain or ip |

## Deliberate omissions

BlackLeg does not ship exploitation, credential attacks, payload delivery, evasion or
post-exploitation tooling. That is a scope decision, not an oversight: those tools need a different
kind of authorisation, a different kind of logging, and a human in the loop for every step.

Tools that take a keyword rather than a target, such as `searchsploit`, are also left out, because
the scope model is about targets and a keyword has no scope to check against.

## How commands are built

Every tool has a `build` function that takes a validated target and returns an argv list.

```python
build=lambda t: ["nmap", "-sT", "--top-ports", "100", "-T3", "-Pn", t]
```

- **Lists, not strings.** `subprocess.run(argv, shell=False)` is used everywhere. There is no shell
  to interpret a semicolon, a pipe or a backtick.
- **The target is its own argument.** It is never concatenated into an option, so it cannot be read
  as a flag.
- **Targets are validated twice.** Once by the executor against the scope, once by the registry when
  it builds the command. `check_target()` rejects a leading dash, spaces, shell metacharacters,
  URLs and anything that is not a host name or an IP address.
- **Least aggressive flags.** `nmap -sT` instead of `-sS` so it works without root. `-T3` instead of
  `-T4`. `--top-ports 100` instead of `-p-`. Nikto is time capped. Gobuster uses ten threads and a
  small wordlist.
- **Timeouts.** Every process has a wall clock limit, 300 seconds by default. A timeout is recorded
  as exit code 124 rather than hanging the run.

## Playbooks

When no model is configured, the objective is matched against keywords to pick a sensible sequence:

| Objective mentions | Steps |
| --- | --- |
| tls, ssl, certificate, cipher | `sslscan`, `curl_headers` |
| dns, nameserver, zone, subdomain | `dig`, `host`, `dnsrecon` |
| web, http, site, header, tech | `curl_headers`, `whatweb`, `nmap_web` |
| port, service, scan, network, host | `nmap_top`, `nmap_web` |
| whois, registration, registrar, owner | `whois`, `dig` |
| path, route, trace, hop | `traceroute`, `nmap_top` |
| anything else | `whois`, `dig`, `nmap_top`, `curl_headers`, `whatweb`, `sslscan` |

Playbooks are also the baseline the model has to beat. If a model plan is unusable, the run falls
back to one and the report says `planner: playbook`.
