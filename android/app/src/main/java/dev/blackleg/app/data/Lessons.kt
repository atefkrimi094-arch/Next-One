package dev.blackleg.app.data

data class LessonSection(val heading: String, val body: String)

data class Lesson(
    val id: String,
    val title: String,
    val tagline: String,
    val minutes: Int,
    val sections: List<LessonSection>,
    val sources: List<Field> = emptyList(),
)

object Lessons {

    fun byId(id: String): Lesson? = all.firstOrNull { it.id == id }

    val all: List<Lesson> = listOf(
        Lesson(
            id = "scope",
            title = "Scope before tools",
            tagline = "The most important document in recon is the one that says what you may touch.",
            minutes = 4,
            sections = listOf(
                LessonSection(
                    "Written permission is the baseline",
                    "Reconnaissance feels harmless because most of it only reads public data. " +
                        "That feeling is not a legal defence. Before you point anything at a target, " +
                        "you want a written scope: which domains, which IP ranges, which cloud accounts, " +
                        "which time window, and who to call if something breaks.",
                ),
                LessonSection(
                    "Scope is also a technical filter",
                    "A good scope lists what is out of bounds, not only what is in bounds. Shared hosting, " +
                        "third-party SaaS, and partner domains are the usual traps. If an asset resolves to a " +
                        "provider you do not have permission to test, stop and ask.",
                ),
                LessonSection(
                    "Keep a log",
                    "Write down what you queried, when, and from which address. If a target's defender asks " +
                        "who generated traffic, a timestamped log turns an awkward conversation into a short one. " +
                        "It also makes your report reproducible.",
                ),
            ),
        ),
        Lesson(
            id = "passive",
            title = "Passive first, active later",
            tagline = "Every question you can answer without touching the target is a question you should answer first.",
            minutes = 5,
            sections = listOf(
                LessonSection(
                    "Passive means nobody sees you",
                    "Passive recon reads data that already exists somewhere else: certificate logs, DNS " +
                        "records, registry data, job posts, source code, archived pages. The target's servers " +
                        "never receive a packet from you. This is why it is the safe place to start, and why " +
                        "most of this app is passive.",
                ),
                LessonSection(
                    "Active means the target can log you",
                    "Port scans, directory brute forcing, and banner grabbing all create traffic on the target. " +
                        "They are legitimate parts of an authorised test, but they need explicit permission and " +
                        "a rate you agreed on. This app deliberately contains no scanner.",
                ),
                LessonSection(
                    "Order of operations",
                    "A practical order is: understand the organisation, enumerate names and addresses passively, " +
                        "map what is publicly exposed, then move to active testing only inside scope. Each step " +
                        "gives the next step better targets and fewer wasted packets.",
                ),
            ),
        ),
        Lesson(
            id = "dns",
            title = "The DNS paper trail",
            tagline = "DNS is a filing cabinet that organisations forget they left open.",
            minutes = 6,
            sections = listOf(
                LessonSection(
                    "Records you will meet",
                    "A records map a name to IPv4 addresses. AAAA does the same for IPv6. CNAME points one " +
                        "name at another, which often reveals the hosting provider. MX lists mail servers and " +
                        "usually the mail security vendor. NS tells you who runs the zone. TXT carries arbitrary " +
                        "text, and that text is where the interesting leaks live.",
                ),
                LessonSection(
                    "TXT records leak more than people expect",
                    "SPF, DKIM, and DMARC live in TXT. So do domain-verification strings for search consoles, " +
                        "SaaS products, and payment providers. Reading them passively tells you which vendors an " +
                        "organisation uses without sending a single packet to the organisation.",
                ),
                LessonSection(
                    "Why DNS over HTTPS",
                    "This app asks Google's public DNS resolver over HTTPS instead of sending raw UDP. It keeps " +
                        "the lookup working on mobile networks that block port 53, and it makes the query easy to " +
                        "log and reproduce. The trade-off is that the resolver sees your queries.",
                ),
                LessonSection(
                    "Zone transfers",
                    "AXFR would dump an entire zone in one request. Modern servers refuse it. It is still worth " +
                        "knowing the term because old internal DNS servers occasionally allow it, and because a " +
                        "refused AXFR is itself a data point.",
                ),
            ),
        ),
        Lesson(
            id = "certificates",
            title = "Certificate Transparency",
            tagline = "Every publicly trusted certificate is published. That is a gift to defenders and to you.",
            minutes = 5,
            sections = listOf(
                LessonSection(
                    "What CT logs are",
                    "Since 2018, browsers require publicly trusted certificates to be submitted to append-only " +
                        "logs. The logs are public. Anyone can search them. The goal was to catch mis-issued " +
                        "certificates; a side effect is a searchable history of hostnames.",
                ),
                LessonSection(
                    "What that reveals",
                    "A certificate lists every name it covers in its subject alternative names. Organisations " +
                        "request certificates for staging, internal tools, and forgotten subdomains. Searching " +
                        "the logs for a domain often returns names that no longer resolve but still exist in " +
                        "someone's inventory.",
                ),
                LessonSection(
                    "Read it with care",
                    "Wildcard entries tell you a whole branch of the tree exists. Old certificates tell you what " +
                        "used to be there. Treat the list as leads, not as a live inventory, and verify anything " +
                        "you intend to report.",
                ),
            ),
            sources = listOf(Field("crt.sh", "https://crt.sh")),
        ),
        Lesson(
            id = "headers",
            title = "Reading security headers",
            tagline = "Response headers are the server telling you what it expects browsers to enforce.",
            minutes = 6,
            sections = listOf(
                LessonSection(
                    "HSTS",
                    "Strict-Transport-Security tells the browser to refuse plain HTTP to this host for a set " +
                        "number of seconds. Without it, the first request of a session can still be downgraded.",
                ),
                LessonSection(
                    "CSP",
                    "Content-Security-Policy is the big one. It restricts where scripts, styles, frames, and " +
                        "connections may come from. A missing CSP does not prove a site is vulnerable to XSS, " +
                        "but it removes a layer that would have limited the damage.",
                ),
                LessonSection(
                    "Framing and sniffing",
                    "X-Frame-Options and the frame-ancestors directive stop other sites embedding yours, which " +
                        "blocks clickjacking. X-Content-Type-Options: nosniff stops browsers guessing a file's " +
                        "type, which blocks a class of upload attacks.",
                ),
                LessonSection(
                    "Information disclosure",
                    "Server and X-Powered-By headers hand an attacker a version number for free. That is not a " +
                        "vulnerability on its own, but it shortens the search for one. A good report mentions it " +
                        "as hardening, not as a finding.",
                ),
            ),
        ),
        Lesson(
            id = "tls",
            title = "What a certificate proves",
            tagline = "A padlock means the connection is encrypted to someone. It does not mean the site is honest.",
            minutes = 5,
            sections = listOf(
                LessonSection(
                    "Three separate questions",
                    "Is the traffic encrypted? Is the certificate valid for this name? Who issued it, and does " +
                        "that issuer check identity? Phishing sites can answer yes to the first two. The third " +
                        "is where domain validation, organisation validation, and extended validation differ.",
                ),
                LessonSection(
                    "Names and dates",
                    "Subject alternative names are the authoritative list of names a certificate covers. " +
                        "The common name is legacy. Validity dates matter, but a short lifetime is now normal " +
                        "and not a warning sign by itself.",
                ),
                LessonSection(
                    "The chain",
                    "A server sends its certificate and usually an intermediate. Your device trusts a root store. " +
                        "If the chain does not reach a trusted root, the connection fails. That is why an expired " +
                        "intermediate can break sites whose leaf certificate looks fine.",
                ),
            ),
        ),
        Lesson(
            id = "law",
            title = "Where the line is",
            tagline = "The same request is research or a crime depending on permission, not on intent.",
            minutes = 6,
            sections = listOf(
                LessonSection(
                    "Access is the trigger",
                    "Most computer misuse laws, including the US Computer Fraud and Abuse Act and the UK Computer " +
                        "Misuse Act, turn on unauthorised access. Reading public data is generally not access. " +
                        "Sending crafted requests to someone else's system usually is, even if the response is " +
                        "an error page.",
                ),
                LessonSection(
                    "Scales and context",
                    "Automated scanning of a service you do not own can be treated as an attack regardless of " +
                        "how gentle you think it is. Volume, intent, and whether you had permission all matter to " +
                        "investigators and to judges. None of them matter to an intrusion detection system.",
                ),
                LessonSection(
                    "Privacy law is separate",
                    "Collecting personal data about people is a different legal problem from touching systems. " +
                        "Under the GDPR and similar regimes, holding identifiable data about someone requires a " +
                        "lawful basis. Do not build a profile of a person because a tool made it easy.",
                ),
                LessonSection(
                    "Practice on things you own",
                    "Spin up a VPS, a home lab, or a deliberately vulnerable target. Everything in this app is " +
                        "safe to run against your own domains and against public infrastructure you were given " +
                        "permission to look at.",
                ),
            ),
        ),
        Lesson(
            id = "disclosure",
            title = "Responsible disclosure",
            tagline = "Finding something is the easy part. Reporting it without causing harm is the skill.",
            minutes = 5,
            sections = listOf(
                LessonSection(
                    "Find the channel first",
                    "Check for security.txt at /.well-known/security.txt, a security page, or a bug bounty " +
                        "programme. If none exists, a short email to a technical contact beats a public post.",
                ),
                LessonSection(
                    "Report the minimum",
                    "Describe the issue, how to reproduce it, and the impact you can demonstrate. Do not " +
                        "include other people's data, do not keep testing after you have proof, and do not " +
                        "publish before a fix or an agreed deadline.",
                ),
                LessonSection(
                    "Give them time",
                    "Ninety days is a common disclosure window. If the vendor is silent, escalate politely " +
                        "before going public. Coordinated disclosure is about reducing risk, not about winning " +
                        "an argument.",
                ),
            ),
            sources = listOf(Field("security.txt", "https://www.rfc-editor.org/rfc/rfc9116")),
        ),
        Lesson(
            id = "opsec",
            title = "OPSEC for learners",
            tagline = "Your research traffic is data about you. Treat it that way.",
            minutes = 4,
            sections = listOf(
                LessonSection(
                    "Separate identities",
                    "Use a dedicated account and a dedicated address for lab work. Do not mix a learning " +
                        "environment with your personal accounts. If something you looked at later becomes " +
                        "relevant to an incident, you want a clean boundary.",
                ),
                LessonSection(
                    "Minimise collection",
                    "Collect what answers the question and delete the rest. Screenshots of other people's data " +
                        "are a liability. A count and a description usually carry the same meaning as the raw " +
                        "records.",
                ),
                LessonSection(
                    "Know what this app sends",
                    "Every lookup goes to a third-party public service: Google DNS for records, rdap.org for " +
                        "registration data, crt.sh for certificates, ipapi.co for address details. Those services " +
                        "see the names you query. The offline toolkit never leaves your device.",
                ),
            ),
        ),
        Lesson(
            id = "assistant",
            title = "Working with the assistant",
            tagline = "A model that can read public records is useful. One that can act is a liability.",
            minutes = 4,
            sections = listOf(
                LessonSection(
                    "What it is",
                    "The assistant is a conversation with a model you choose: Ollama on your own machine, " +
                        "LM Studio, or a hosted provider. It has exactly six things it can do inside this app, " +
                        "and all of them are read-only: DNS, HTTP headers, TLS, certificate logs, email " +
                        "security and IP details.",
                ),
                LessonSection(
                    "What it cannot do",
                    "It cannot open a shell, scan a port, brute force a path, or change a setting. When it " +
                        "wants a lookup it asks the app, the app runs it against the host you named, and the " +
                        "result goes back into the conversation. Everything else is text.",
                ),
                LessonSection(
                    "Ask for interpretation, not just data",
                    "The lookups already print their own results. The model earns its place when you ask what " +
                        "the result means: why a missing Content-Security-Policy matters, whether a certificate " +
                        "issued by a shared CA tells you anything, what an SPF record with ~all implies.",
                ),
                LessonSection(
                    "It leaves the device",
                    "Your question and the lookup results go to the endpoint you configured. On a hosted " +
                        "provider that means someone else's server. Keep it to data you are allowed to share, " +
                        "and prefer a local model when the target is sensitive.",
                ),
                LessonSection(
                    "Treat it as a colleague who has not seen the evidence",
                    "Models invent header names, misread certificate dates and confuse DMARC policies. Check " +
                        "anything that would go into a report against the module that produced the data.",
                ),
            ),
        ),
    )
}
