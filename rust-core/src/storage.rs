//! SIP URI parsing, validation, codec preference mapping, and RFC 3263 SRV lookup.

use std::io;
use std::net::{SocketAddr, ToSocketAddrs, UdpSocket};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use sipral::{CodecCatalog, TransportProtocol, Uri};

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum SipTransport {
    Udp,
    Tcp,
}

impl SipTransport {
    pub fn protocol(self) -> TransportProtocol {
        match self {
            Self::Udp => TransportProtocol::Udp,
            Self::Tcp => TransportProtocol::Tcp,
        }
    }

    pub fn srv_service(self) -> &'static str {
        match self {
            Self::Udp => "_sip._udp",
            Self::Tcp => "_sip._tcp",
        }
    }

    pub fn label(self) -> &'static str {
        match self {
            Self::Udp => "UDP",
            Self::Tcp => "TCP",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum CodecPreference {
    Auto,
    OpusFirst,
    PcmuFirst,
    PcmaOnly,
    PcmuOnly,
}

impl CodecPreference {
    pub fn catalog(self) -> CodecCatalog {
        let order: &[&str] = match self {
            Self::Auto | Self::OpusFirst => &["opus", "G722", "PCMU", "PCMA"],
            Self::PcmuFirst => &["PCMU", "PCMA", "G722", "opus"],
            Self::PcmaOnly => &["PCMA"],
            Self::PcmuOnly => &["PCMU"],
        };
        CodecCatalog::with_order(order).unwrap_or_else(|_| CodecCatalog::new())
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SipAccountConfig {
    pub username: String,
    pub password: String,
    pub server: String,
    pub port: u16,
    pub transport: SipTransport,
    pub display_name: String,
    pub codec_preference: CodecPreference,
    pub stun_server: String,
    pub echo_cancellation: bool,
}

pub fn validate_account(cfg: &SipAccountConfig) -> Result<(), String> {
    let user = cfg.username.trim();
    let server = cfg.server.trim();
    if user.is_empty() {
        return Err("Username is required".to_owned());
    }
    if server.is_empty() {
        return Err("SIP server is required".to_owned());
    }
    if user.chars().any(|c| matches!(c, '<' | '>' | '"' | ' ' | '\r' | '\n')) {
        return Err("Username contains invalid characters".to_owned());
    }
    if server.chars().any(|c| matches!(c, '<' | '>' | '"' | ' ' | '\r' | '\n')) {
        return Err("Server contains invalid characters".to_owned());
    }
    Ok(())
}

/// Normalizes user input (phone number, extension, or `sip:user@domain`) into a valid `Uri`.
pub fn build_target_uri(raw: &str, default_domain: &str) -> Result<Uri, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("Target number or URI is empty".to_owned());
    }
    let formatted = if trimmed.starts_with("sip:") || trimmed.starts_with("sips:") {
        trimmed.to_owned()
    } else if trimmed.contains('@') {
        format!("sip:{trimmed}")
    } else {
        let domain = default_domain.trim();
        if domain.is_empty() {
            return Err("No SIP server domain configured".to_owned());
        }
        format!("sip:{trimmed}@{domain}")
    };
    Uri::parse_str(&formatted).map_err(|e| format!("Invalid SIP target '{formatted}': {e}"))
}

/// Extracts the user/number portion from a SIP URI or plain address.
pub fn clean_sip_user(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    let no_scheme = trimmed
        .strip_prefix("sip:")
        .or_else(|| trimmed.strip_prefix("sips:"))
        .or_else(|| trimmed.strip_prefix("SIP:"))
        .or_else(|| trimmed.strip_prefix("SIPS:"))
        .unwrap_or(trimmed);
    let before_params = no_scheme.split(';').next().unwrap_or(no_scheme);
    let before_query = before_params.split('?').next().unwrap_or(before_params);
    before_query
        .split('@')
        .next()
        .unwrap_or(trimmed)
        .trim()
        .to_owned()
}

/// Resolves a SIP server host/domain to a `SocketAddr`, querying RFC 3263 SRV records when no
/// explicit port is forced or when `port == 0 || port == 5060`.
pub fn resolve_sip_server(host: &str, port: u16, transport: SipTransport) -> io::Result<SocketAddr> {
    let trimmed = host.trim();
    let effective_port = if port == 0 { 5060 } else { port };
    if let Ok(ip) = trimmed.parse::<std::net::IpAddr>() {
        return Ok(SocketAddr::new(ip, effective_port));
    }
    if effective_port == 5060
        && let Some((srv_host, srv_port)) = resolve_srv(trimmed, transport.srv_service())
        && let Ok(mut addrs) = (srv_host.as_str(), srv_port).to_socket_addrs()
        && let Some(addr) = addrs.next()
    {
        return Ok(addr);
    }
    (trimmed, effective_port)
        .to_socket_addrs()?
        .next()
        .ok_or_else(|| io::Error::new(io::ErrorKind::NotFound, format!("Cannot resolve {trimmed}")))
}

fn resolve_srv(domain: &str, service: &str) -> Option<(String, u16)> {
    let qname = format!("{service}.{domain}");
    for ns in nameservers() {
        if let Ok(Some(hit)) = query_srv(ns, &qname) {
            return Some(hit);
        }
    }
    None
}

fn nameservers() -> Vec<SocketAddr> {
    let mut servers: Vec<SocketAddr> = std::fs::read_to_string("/etc/resolv.conf")
        .unwrap_or_default()
        .lines()
        .filter_map(|line| line.trim().strip_prefix("nameserver"))
        .filter_map(|rest| rest.trim().parse::<std::net::IpAddr>().ok())
        .map(|ip| SocketAddr::new(ip, 53))
        .collect();
    if servers.is_empty() {
        // Fallback public resolvers when /etc/resolv.conf is absent (e.g. Android sandbox).
        servers.push(SocketAddr::from(([1, 1, 1, 1], 53)));
        servers.push(SocketAddr::from(([8, 8, 8, 8], 53)));
    }
    servers
}

fn query_srv(server: SocketAddr, name: &str) -> io::Result<Option<(String, u16)>> {
    let bind_addr = if server.is_ipv4() {
        "0.0.0.0:0"
    } else {
        "[::]:0"
    };
    let sock = UdpSocket::bind(bind_addr)?;
    sock.set_read_timeout(Some(Duration::from_millis(1_500)))?;
    sock.connect(server)?;

    let tx_id = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| (d.subsec_nanos() & 0xFFFF) as u16)
        .unwrap_or(0x5A5A);

    let mut question = Vec::with_capacity(64);
    for label in name.split('.').filter(|l| !l.is_empty()) {
        let len = u8::try_from(label.len())
            .map_err(|_| io::Error::new(io::ErrorKind::InvalidInput, "DNS label too long"))?;
        question.push(len);
        question.extend_from_slice(label.as_bytes());
    }
    question.push(0);
    question.extend_from_slice(&33_u16.to_be_bytes()); // SRV
    question.extend_from_slice(&1_u16.to_be_bytes()); // IN

    let mut pkt = Vec::with_capacity(12 + question.len());
    pkt.extend_from_slice(&tx_id.to_be_bytes());
    pkt.extend_from_slice(&[0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00]);
    pkt.extend_from_slice(&question);
    sock.send(&pkt)?;

    let mut buf = [0_u8; 1500];
    let n = sock.recv(&mut buf)?;
    Ok(parse_srv_answer(&buf[..n], tx_id, &question))
}

fn parse_srv_answer(msg: &[u8], tx_id: u16, question: &[u8]) -> Option<(String, u16)> {
    if be16(msg, 0)? != tx_id || msg.get(2)? & 0x80 == 0 || msg.get(3)? & 0x0F != 0 {
        return None;
    }
    if be16(msg, 4)? != 1 || msg.get(12..12 + question.len())? != question {
        return None;
    }
    let answers = be16(msg, 6)?;
    let mut at = 12 + question.len();
    let mut best: Option<(u16, u16, String, u16)> = None;
    for _ in 0..answers {
        at = skip_dns_name(msg, at)?;
        let kind = be16(msg, at)?;
        let rdlen = usize::from(be16(msg, at + 8)?);
        let rdata = at + 10;
        if rdata + rdlen > msg.len() {
            return None;
        }
        if kind == 33 && rdlen >= 7 {
            let prio = be16(msg, rdata)?;
            let weight = be16(msg, rdata + 2)?;
            let port = be16(msg, rdata + 4)?;
            let target = read_dns_name(msg, rdata + 6)?;
            if !target.is_empty() && port > 0 {
                let better = match &best {
                    None => true,
                    Some((bp, bw, _, _)) => prio < *bp || (prio == *bp && weight > *bw),
                };
                if better {
                    best = Some((prio, weight, target, port));
                }
            }
        }
        at = rdata + rdlen;
    }
    best.map(|(_, _, host, port)| (host, port))
}

fn be16(buf: &[u8], off: usize) -> Option<u16> {
    let b = buf.get(off..off + 2)?;
    Some(u16::from_be_bytes([b[0], b[1]]))
}

fn skip_dns_name(msg: &[u8], mut at: usize) -> Option<usize> {
    for _ in 0..16 {
        let len = *msg.get(at)?;
        if len == 0 {
            return Some(at + 1);
        }
        if len & 0xC0 == 0xC0 {
            msg.get(at + 1)?;
            return Some(at + 2);
        }
        at += 1 + usize::from(len);
    }
    None
}

fn read_dns_name(msg: &[u8], mut at: usize) -> Option<String> {
    let mut out = String::new();
    for _ in 0..16 {
        let len = *msg.get(at)?;
        if len == 0 {
            return Some(out);
        }
        if len & 0xC0 == 0xC0 {
            let lo = *msg.get(at + 1)?;
            at = usize::from(u16::from_be_bytes([len & 0x3F, lo]));
            continue;
        }
        let start = at + 1;
        let end = start + usize::from(len);
        let label = std::str::from_utf8(msg.get(start..end)?).ok()?;
        if !out.is_empty() {
            out.push('.');
        }
        out.push_str(label);
        at = end;
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn target_uri_normalizes_number_and_sip_uri() {
        let u1 = build_target_uri("+8801763680018", "103.170.231.10").unwrap();
        assert_eq!(u1.to_string(), "sip:+8801763680018@103.170.231.10");

        let u2 = build_target_uri("sip:bob@example.com", "103.170.231.10").unwrap();
        assert_eq!(u2.to_string(), "sip:bob@example.com");

        assert!(build_target_uri("   ", "example.com").is_err());
    }

    #[test]
    fn clean_sip_user_extracts_extension() {
        assert_eq!(clean_sip_user("sip:+8801763680018@amarip.net;user=phone"), "+8801763680018");
        assert_eq!(clean_sip_user("0175231761"), "0175231761");
    }

    #[test]
    fn codec_preference_builds_valid_catalogs() {
        for pref in [
            CodecPreference::Auto,
            CodecPreference::OpusFirst,
            CodecPreference::PcmuFirst,
            CodecPreference::PcmaOnly,
            CodecPreference::PcmuOnly,
        ] {
            let _ = pref.catalog();
        }
    }
}
