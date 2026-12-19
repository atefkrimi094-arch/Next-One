package dev.reconlab.app.data

/**
 * A reference table, not a scanner. Knowing which port carries which service is
 * the first thing you need when you read someone else's scan report.
 */
object Ports {
    val common: List<PortEntry> = listOf(
        PortEntry(20, "ftp-data", "TCP", "FTP data channel in active mode"),
        PortEntry(21, "ftp", "TCP", "File Transfer Protocol, cleartext credentials"),
        PortEntry(22, "ssh", "TCP", "Secure Shell, remote administration"),
        PortEntry(23, "telnet", "TCP", "Telnet, cleartext, should be retired"),
        PortEntry(25, "smtp", "TCP", "Mail transfer between servers"),
        PortEntry(53, "dns", "TCP/UDP", "Domain Name System"),
        PortEntry(67, "dhcp-server", "UDP", "DHCP server, hands out addresses"),
        PortEntry(69, "tftp", "UDP", "Trivial FTP, no authentication"),
        PortEntry(80, "http", "TCP", "Plain web traffic"),
        PortEntry(88, "kerberos", "TCP/UDP", "Kerberos authentication"),
        PortEntry(110, "pop3", "TCP", "Mailbox retrieval, cleartext by default"),
        PortEntry(111, "rpcbind", "TCP/UDP", "Portmapper for NFS and friends"),
        PortEntry(123, "ntp", "UDP", "Time synchronisation"),
        PortEntry(135, "msrpc", "TCP", "Windows RPC endpoint mapper"),
        PortEntry(137, "netbios-ns", "UDP", "Windows name service"),
        PortEntry(139, "netbios-ssn", "TCP", "Windows file sharing over NetBIOS"),
        PortEntry(143, "imap", "TCP", "Mailbox access, cleartext by default"),
        PortEntry(161, "snmp", "UDP", "Device management, often default community strings"),
        PortEntry(179, "bgp", "TCP", "Routing between networks"),
        PortEntry(389, "ldap", "TCP", "Directory service, cleartext"),
        PortEntry(443, "https", "TCP", "Web traffic over TLS"),
        PortEntry(445, "smb", "TCP", "Windows file sharing"),
        PortEntry(465, "smtps", "TCP", "SMTP wrapped in TLS"),
        PortEntry(514, "syslog", "UDP", "Log shipping, unauthenticated"),
        PortEntry(587, "submission", "TCP", "Mail submission with authentication"),
        PortEntry(631, "ipp", "TCP", "Printing"),
        PortEntry(636, "ldaps", "TCP", "Directory service over TLS"),
        PortEntry(993, "imaps", "TCP", "IMAP over TLS"),
        PortEntry(995, "pop3s", "TCP", "POP3 over TLS"),
        PortEntry(1080, "socks", "TCP", "SOCKS proxy"),
        PortEntry(1433, "mssql", "TCP", "Microsoft SQL Server"),
        PortEntry(1521, "oracle", "TCP", "Oracle database listener"),
        PortEntry(1723, "pptp", "TCP", "Legacy VPN tunnel"),
        PortEntry(2049, "nfs", "TCP/UDP", "Network file system"),
        PortEntry(2375, "docker", "TCP", "Docker API without TLS, never expose this"),
        PortEntry(3306, "mysql", "TCP", "MySQL or MariaDB"),
        PortEntry(3389, "rdp", "TCP", "Windows Remote Desktop"),
        PortEntry(5432, "postgresql", "TCP", "PostgreSQL"),
        PortEntry(5900, "vnc", "TCP", "Remote desktop, weak authentication by default"),
        PortEntry(6379, "redis", "TCP", "Redis, often unauthenticated"),
        PortEntry(8080, "http-alt", "TCP", "Common alternative web port or proxy"),
        PortEntry(8443, "https-alt", "TCP", "Alternative TLS web port"),
        PortEntry(9200, "elasticsearch", "TCP", "Search API, historically open by default"),
        PortEntry(27017, "mongodb", "TCP", "MongoDB, historically open by default"),
    )
}
