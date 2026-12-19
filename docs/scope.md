# The scope model

BlackLeg will not run a tool against a target that is not written down in a scope file. The file is
small, plain JSON, and deliberately awkward: it asks for a name and a reason before it asks for a
target.

```json
{
  "authorized_by": "A. Krimi, engagement 2026-14",
  "reason": "External perimeter review of the corporate site",
  "targets": ["example.com", "10.20.0.0/24", "*.staging.example.com"],
  "allow_intrusive": false
}
```

## Fields

| Field | Required | Meaning |
| --- | --- | --- |
| `authorized_by` | yes | A person or a document. Not "me" |
| `reason` | yes | The engagement, ticket or task that covers this work |
| `targets` | yes | Hosts, IP addresses, CIDR ranges or `*.` wildcards |
| `allow_intrusive` | no | Whether brute force and fuzzing tools may run at all |

`blackleg scope check` refuses a file with a missing field, an empty target list, or an entry that
is not a plausible host, IP or network.

## What counts as in scope

A target matches when any of these is true:

| Entry | Matches |
| --- | --- |
| `example.com` | `example.com` and any subdomain, such as `api.example.com` |
| `*.example.com` | The same set, written explicitly |
| `10.20.0.0/24` | Any IPv4 address inside that network |
| `2001:db8::/32` | Any IPv6 address inside that prefix |
| `192.0.2.10` | That address exactly |

It does not match `notexample.com`, `example.com.evil.test`, or an IP address when the entry is a
domain. Subdomain matching is suffix matching on label boundaries, so `aexample.com` never matches
`example.com`.

## Why two flags for intrusive tools

`allow_intrusive` appears twice on purpose: once in the scope file, once on the command line.

- The scope file is written before the work starts, when the operator is thinking about the client's
  authorisation.
- The command line flag is typed at the moment of the run, when the operator is thinking about what
  they are doing.

An intrusive tool needs both. A tired operator cannot brute force a directory listing because they
added `--allow-intrusive` out of habit, and a stale scope file cannot quietly authorise a fuzzing
run nobody asked for.

## What the scope does not do

It does not check that you told the truth. It is a record, not a lock. If you write a target you do
not control into the file, BlackLeg will run, and the report will say exactly what you claimed and
what you ran. That report is the thing you would have to explain later.

Keep scope files with the engagement. They are the audit trail.
