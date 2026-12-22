//! Tokio-driven `sipral` SIP user agent + RTP media runtime.

use std::collections::HashMap;
use std::fs::File;
use std::io::ErrorKind;
use std::net::{IpAddr, Ipv4Addr, SocketAddr, UdpSocket as StdUdpSocket};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use rand::RngCore;
use sipral::{
    Account, AccountId, CallHandle, Credentials, DEFAULT_DIGIT, Digit, EndpointConfig, Event,
    Input, MediaConfig, MediaEngine, MediaEvent, MediaSession, OutgoingCall, RtcpPlan,
    TransportId, UaEvent, Uri, UserAgent, WallClock, route_to,
};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpStream, UdpSocket};
use tokio::runtime::{Builder, Runtime};
use tokio::sync::mpsc::{UnboundedReceiver, UnboundedSender, unbounded_channel};

use crate::audio::{self, DesktopAudioSession, PcmBridge};
use crate::storage::{
    SipAccountConfig, SipTransport, build_target_uri, clean_sip_user, resolve_sip_server,
    validate_account,
};
use crate::stun;

const TICK_INTERVAL: Duration = Duration::from_millis(5);
const STATS_INTERVAL: Duration = Duration::from_secs(1);
const FRAME_PACE: Duration = Duration::from_millis(20);
const REGISTER_WAIT_TIMEOUT: Duration = Duration::from_millis(1500);
const MAX_APP_SAMPLES: usize = 2_048;
const SSRC_SWITCH_STREAK: u32 = 5;
const RTP_STALL_TIMEOUT: Duration = Duration::from_millis(1_500);
const NAT_KEEPALIVE_INTERVAL: Duration = Duration::from_secs(25);
const NAT_REGISTER_EXPIRES: Duration = Duration::from_secs(90);
const DEFAULT_REGISTER_EXPIRES: Duration = Duration::from_secs(120);
const STUN_BUDGET: Duration = Duration::from_millis(1_500);
const HANGUP_DRAIN_TIMEOUT: Duration = Duration::from_millis(1_500);

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum CallPhase {
    Idle,
    Incoming,
    Dialing,
    Ringing,
    Active,
    Hold,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SipRegistrationState {
    pub registered: bool,
    pub status: String,
    pub account_name: String,
    pub transport: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SipCallState {
    pub phase: CallPhase,
    pub remote_uri: String,
    pub display_name: String,
    pub codec_name: String,
    pub sample_rate: u32,
    pub detail: String,
    pub is_held: bool,
    pub is_muted: bool,
    pub is_recording: bool,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CallQualityStats {
    pub codec_name: String,
    pub sample_rate: u32,
    pub packets_rx: u64,
    pub packets_lost: u64,
    pub jitter_ms: f64,
    pub rtt_ms: f64,
    pub mos: f64,
    /// 0 = connecting, 1 = poor, 2 = fair, 3 = good, 4 = excellent.
    pub signal_level: u8,
}

#[uniffi::export(with_foreign)]
pub trait SipEventListener: Send + Sync {
    fn on_registration_changed(&self, state: SipRegistrationState);
    fn on_call_changed(&self, state: SipCallState);
    fn on_quality_stats(&self, stats: CallQualityStats);
    fn on_recording_changed(&self, recording: bool, path: String);
    fn on_error(&self, message: String);
}

pub enum EngineCmd {
    ConfigureAndRegister(SipAccountConfig),
    Unregister,
    PlaceCall(String),
    PlaceCallWithConfig {
        config: SipAccountConfig,
        target: String,
    },
    AnswerCall,
    HangupCall,
    SetHold(bool),
    Transfer(String),
    SendDtmf(String),
    SetMuted(bool),
    StartRecording(String),
    StopRecording,
    SetAudioDevices {
        input_id: Option<String>,
        output_id: Option<String>,
    },
    NetworkChanged,
    Shutdown,
}

/// Filters out interleaved foreign RTP SSRCs instead of letting the jitter
/// buffer thrash between two streams. Switches active SSRC only after
/// `SSRC_SWITCH_STREAK` consecutive packets from the new source.
struct RtpSsrcFilter {
    active_ssrc: Option<u32>,
    pending_ssrc: Option<(u32, u32)>,
    ignored_foreign: u64,
}

impl RtpSsrcFilter {
    fn new() -> Self {
        Self {
            active_ssrc: None,
            pending_ssrc: None,
            ignored_foreign: 0,
        }
    }

    fn accept(&mut self, ssrc: u32) -> bool {
        match self.active_ssrc {
            None => {
                self.active_ssrc = Some(ssrc);
                true
            }
            Some(active) if active == ssrc => {
                self.pending_ssrc = None;
                true
            }
            Some(_) => {
                let streak = match self.pending_ssrc {
                    Some((pending, count)) if pending == ssrc => count + 1,
                    _ => 1,
                };
                if streak >= SSRC_SWITCH_STREAK {
                    log::info!(
                        "RTP SSRC switched from {:?} to {ssrc:#010x} after {streak} consecutive packets",
                        self.active_ssrc.map(|s| format!("{s:#010x}"))
                    );
                    self.active_ssrc = Some(ssrc);
                    self.pending_ssrc = None;
                    true
                } else {
                    self.pending_ssrc = Some((ssrc, streak));
                    self.ignored_foreign += 1;
                    false
                }
            }
        }
    }
}

/// Extracts the SSRC from a valid RTP packet, returning `None` for RTCP or
/// non-RTP packets (such as muxed RTCP payload types 200..=204).
fn parse_rtp_ssrc(packet: &[u8]) -> Option<u32> {
    if packet.len() < 12 {
        return None;
    }
    if (packet[0] >> 6) != 2 {
        return None;
    }
    let pt = packet[1] & 0x7f;
    if (72..=76).contains(&pt) {
        return None;
    }
    Some(u32::from_be_bytes([
        packet[8], packet[9], packet[10], packet[11],
    ]))
}

/// Grades call quality into a 0..=4 bar level:
/// 0 = connecting, 1 = poor, 2 = fair, 3 = good, 4 = excellent.
fn compute_signal_level(
    packets_rx: u64,
    packets_lost: u64,
    jitter_ms: f64,
    last_rtp_rx: Option<Instant>,
    now: Instant,
) -> u8 {
    if packets_rx == 0 {
        return 0;
    }
    if last_rtp_rx.is_some_and(|last| now.duration_since(last) >= RTP_STALL_TIMEOUT) {
        return 1;
    }
    let total = packets_rx.saturating_add(packets_lost).max(1);
    let loss_pct = (packets_lost as f64 * 100.0) / total as f64;
    if loss_pct < 1.0 && jitter_ms < 20.0 {
        4
    } else if loss_pct < 3.0 && jitter_ms < 40.0 {
        3
    } else if loss_pct < 7.0 && jitter_ms < 70.0 {
        2
    } else {
        1
    }
}

struct MediaSocket {
    rtp: StdUdpSocket,
    rtcp: Option<StdUdpSocket>,
    reserved: Option<StdUdpSocket>,
    rtcp_refused: bool,
    running: bool,
    next_cap: Instant,
    next_play: Instant,
    last_rtp_rx: Option<Instant>,
    ssrc_filter: RtpSsrcFilter,
    inbox: [u8; 2_048],
}

impl MediaSocket {
    fn bind(now: Instant) -> std::io::Result<Self> {
        let (rtp, reserved) = bind_rtp_pair()?;
        rtp.set_nonblocking(true)?;
        reserved.set_nonblocking(true)?;
        Ok(Self {
            rtp,
            rtcp: None,
            reserved: Some(reserved),
            rtcp_refused: false,
            running: false,
            next_cap: now,
            next_play: now,
            last_rtp_rx: None,
            ssrc_filter: RtpSsrcFilter::new(),
            inbox: [0_u8; 2_048],
        })
    }

    fn port(&self) -> std::io::Result<u16> {
        Ok(self.rtp.local_addr()?.port())
    }

    fn send_rtcp(&self, dest: SocketAddr, payload: &[u8]) {
        let sock = self.rtcp.as_ref().unwrap_or(&self.rtp);
        let _ = sock.send_to(payload, dest);
    }

    fn follow_rtcp_plan(&mut self, session: &MediaSession) {
        if self.rtcp.is_some() || self.rtcp_refused {
            return;
        }
        let RtcpPlan::SeparatePort { local, .. } = session.plan().rtcp else {
            self.reserved = None;
            return;
        };
        if let Some(held) = self.reserved.take().filter(|s| {
            s.local_addr().is_ok_and(|a| a.port() == local.port())
        }) {
            self.rtcp = Some(held);
            return;
        }
        match StdUdpSocket::bind(SocketAddr::new(Ipv4Addr::UNSPECIFIED.into(), local.port()))
            .and_then(|s| s.set_nonblocking(true).map(|()| s))
        {
            Ok(s) => self.rtcp = Some(s),
            Err(_) => self.rtcp_refused = true,
        }
    }

    fn receive(&mut self, session: &mut MediaSession, now: Instant) {
        self.follow_rtcp_plan(session);
        loop {
            match self.rtp.recv_from(&mut self.inbox) {
                Ok((n, from)) => {
                    if let Some(ssrc) = parse_rtp_ssrc(&self.inbox[..n]) {
                        if !self.ssrc_filter.accept(ssrc) {
                            continue;
                        }
                        self.last_rtp_rx = Some(now);
                    }
                    let _ = session.receive(&mut self.inbox[..n], from, now);
                }
                Err(e) if e.kind() == ErrorKind::WouldBlock => break,
                Err(_) => break,
            }
        }
        while let Some(rtcp) = &self.rtcp {
            match rtcp.recv_from(&mut self.inbox) {
                Ok((n, from)) => {
                    let _ = session.receive(&mut self.inbox[..n], from, now);
                }
                Err(_) => break,
            }
        }
    }

    fn tick(
        &mut self,
        session: &mut MediaSession,
        bridge: &PcmBridge,
        muted: bool,
        suppress_playback: bool,
        now: Instant,
    ) {
        if !self.running {
            self.running = true;
            self.next_cap = now;
            self.next_play = now;
        }
        self.follow_rtcp_plan(session);
        let frame_len = session.application_frame_samples().clamp(1, MAX_APP_SAMPLES);
        let mut cap_buf = [0_i16; MAX_APP_SAMPLES];
        let mut guard_cap = 0_usize;
        while now >= self.next_cap && guard_cap < 4 {
            guard_cap += 1;
            let slice = &mut cap_buf[..frame_len];
            if muted || !bridge.pop_capture_exact(slice) {
                slice.fill(0);
            }
            if let Ok(Some(datagram)) = session.capture_at_application_rate(slice, now) {
                let _ = self.rtp.send_to(datagram.payload, datagram.destination);
            }
            self.next_cap += FRAME_PACE;
        }
        if now >= self.next_cap {
            self.next_cap = now;
        }

        self.receive(session, now);

        let mut play_buf = [0_i16; MAX_APP_SAMPLES];
        let mut guard_play = 0_usize;
        while now >= self.next_play && guard_play < 4 {
            guard_play += 1;
            let slice = &mut play_buf[..frame_len];
            let _ = session.playback_at_application_rate(slice);
            if !suppress_playback {
                bridge.push_playback(slice);
            }
            self.next_play += FRAME_PACE;
        }
        if now >= self.next_play {
            self.next_play = now;
        }
    }
}

fn bind_rtp_pair() -> std::io::Result<(StdUdpSocket, StdUdpSocket)> {
    for _ in 0..64 {
        let rtp = StdUdpSocket::bind("0.0.0.0:0")?;
        let port = rtp.local_addr()?.port();
        if port % 2 != 0 || port == u16::MAX {
            continue;
        }
        if let Ok(rtcp) = StdUdpSocket::bind(SocketAddr::new(Ipv4Addr::UNSPECIFIED.into(), port + 1))
        {
            return Ok((rtp, rtcp));
        }
    }
    let rtp = StdUdpSocket::bind("0.0.0.0:0")?;
    let rtcp = StdUdpSocket::bind("0.0.0.0:0")?;
    Ok((rtp, rtcp))
}

struct PendingDial {
    target: String,
    started_at: Instant,
}

struct ActiveEndpoint {
    config: SipAccountConfig,
    remote_addr: SocketAddr,
    local_addr: SocketAddr,
    nat_contact: Option<SocketAddr>,
    transport_id: TransportId,
    agent: UserAgent,
    engine: MediaEngine,
    account_id: AccountId,
    registered: bool,
    pending_dial: Option<PendingDial>,
    media: HashMap<CallHandle, MediaSocket>,
    active_call: Option<CallHandle>,
    call_state: SipCallState,
    recording_path: Option<String>,
    sip_udp: Option<Arc<UdpSocket>>,
    tcp_tx: Option<UnboundedSender<Vec<u8>>>,
    audio_session: Option<DesktopAudioSession>,
    input_device: Option<String>,
    output_device: Option<String>,
    #[cfg(not(target_os = "android"))]
    ringback_sample_offset: u64,
    #[cfg(not(target_os = "android"))]
    ringback_next_play: Option<Instant>,
    _io_abort: Vec<tokio::task::AbortHandle>,
}

impl ActiveEndpoint {
    fn media_ip(&self) -> IpAddr {
        self.nat_contact
            .map(|c| c.ip())
            .unwrap_or_else(|| self.local_addr.ip())
    }
}

pub struct EngineHandle {
    cmd_tx: UnboundedSender<EngineCmd>,
    bridge: Arc<PcmBridge>,
    muted: Arc<AtomicBool>,
    _runtime: Runtime,
}

impl EngineHandle {
    pub fn start(listener: Arc<dyn SipEventListener>) -> Result<Self, String> {
        let runtime = Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()
            .map_err(|e| format!("tokio runtime: {e}"))?;

        let (cmd_tx, cmd_rx) = unbounded_channel();
        let bridge = Arc::new(PcmBridge::new());
        let muted = Arc::new(AtomicBool::new(false));

        let bridge_worker = Arc::clone(&bridge);
        let muted_worker = Arc::clone(&muted);
        runtime.spawn(async move {
            run_engine_loop(cmd_rx, listener, bridge_worker, muted_worker).await;
        });

        Ok(Self {
            cmd_tx,
            bridge,
            muted,
            _runtime: runtime,
        })
    }

    pub fn send(&self, cmd: EngineCmd) {
        let _ = self.cmd_tx.send(cmd);
    }

    pub fn set_muted(&self, muted: bool) {
        self.muted.store(muted, Ordering::Relaxed);
        self.send(EngineCmd::SetMuted(muted));
    }

    pub fn push_capture_pcm(&self, samples: &[i16]) {
        self.bridge.push_capture(samples);
    }

    pub fn pop_playback_pcm(&self, frame_samples: usize) -> Vec<i16> {
        let mut out = vec![0_i16; frame_samples.min(MAX_APP_SAMPLES)];
        self.bridge.pop_playback_or_zero(&mut out);
        out
    }
}

impl Drop for EngineHandle {
    fn drop(&mut self) {
        let _ = self.cmd_tx.send(EngineCmd::Shutdown);
    }
}

fn random_seed() -> [u8; 32] {
    let mut seed = [0_u8; 32];
    rand::thread_rng().fill_bytes(&mut seed);
    seed
}

fn unix_seconds_now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_or(0, |d| d.as_secs())
}

async fn setup_endpoint(
    cfg: SipAccountConfig,
    input_device: Option<String>,
    output_device: Option<String>,
    sip_in_tx: UnboundedSender<(Vec<u8>, SocketAddr)>,
    listener: &Arc<dyn SipEventListener>,
) -> Result<ActiveEndpoint, String> {
    validate_account(&cfg)?;
    let remote_addr = resolve_sip_server(&cfg.server, cfg.port, cfg.transport)
        .map_err(|e| format!("DNS resolution failed: {e}"))?;
    let local_ip = route_to(remote_addr).unwrap_or(IpAddr::V4(Ipv4Addr::UNSPECIFIED));

    let transport_id = TransportId(1);
    let now = Instant::now();
    let mut agent = UserAgent::new(EndpointConfig::default(), random_seed())
        .map_err(|e| format!("UserAgent init: {e}"))?;
    let engine = MediaEngine::new(
        cfg.codec_preference.catalog(),
        MediaConfig::default(),
        WallClock::from_unix(now, unix_seconds_now(), 0),
        random_seed(),
    );

    let mut abort_handles = Vec::new();
    let mut nat_contact: Option<SocketAddr> = None;
    let (local_addr, sip_udp, tcp_tx) = match cfg.transport {
        SipTransport::Udp => {
            let udp = Arc::new(
                UdpSocket::bind(SocketAddr::new(local_ip, 0))
                    .await
                    .or_else(|_| StdUdpSocket::bind("0.0.0.0:0").and_then(|s| {
                        s.set_nonblocking(true)?;
                        UdpSocket::from_std(s)
                    }))
                    .map_err(|e| format!("SIP UDP bind: {e}"))?,
            );
            let local = udp.local_addr().map_err(|e| format!("local_addr: {e}"))?;
            let stun_server = cfg.stun_server.trim();
            if !stun_server.is_empty() && stun::is_private_ip(local.ip()) {
                nat_contact = discover_nat(&udp, local, stun_server).await;
            }
            let udp_rx = Arc::clone(&udp);
            let tx = sip_in_tx.clone();
            let h = tokio::spawn(async move {
                let mut buf = vec![0_u8; 65_535];
                while let Ok((n, from)) = udp_rx.recv_from(&mut buf).await {
                    if tx.send((buf[..n].to_vec(), from)).is_err() {
                        break;
                    }
                }
            })
            .abort_handle();
            abort_handles.push(h);
            (local, Some(udp), None)
        }
        SipTransport::Tcp => {
            let stream = TcpStream::connect(remote_addr)
                .await
                .map_err(|e| format!("SIP TCP connect: {e}"))?;
            let local = stream.local_addr().map_err(|e| format!("local_addr: {e}"))?;
            let (mut reader, mut writer) = stream.into_split();
            let (out_tx, mut out_rx) = unbounded_channel::<Vec<u8>>();
            let h_write = tokio::spawn(async move {
                while let Some(bytes) = out_rx.recv().await {
                    if writer.write_all(&bytes).await.is_err() {
                        break;
                    }
                }
            })
            .abort_handle();
            let tx = sip_in_tx.clone();
            let h_read = tokio::spawn(async move {
                let mut buf = vec![0_u8; 65_535];
                loop {
                    match reader.read(&mut buf).await {
                        Ok(0) | Err(_) => break,
                        Ok(n) => {
                            if tx.send((buf[..n].to_vec(), remote_addr)).is_err() {
                                break;
                            }
                        }
                    }
                }
            })
            .abort_handle();
            abort_handles.push(h_write);
            abort_handles.push(h_read);
            (local, None, Some(out_tx))
        }
    };

    let advertised_addr = nat_contact.unwrap_or(local_addr);
    let _ = agent.receive(
        Input::TransportBound {
            transport: transport_id,
            protocol: cfg.transport.protocol(),
            local: advertised_addr,
            remote: (cfg.transport == SipTransport::Tcp).then_some(remote_addr),
        },
        now,
    );

    let domain = cfg.server.trim();
    let user = cfg.username.trim();
    let aor = Uri::parse_str(&format!("sip:{user}@{domain}"))
        .map_err(|e| format!("AOR URI: {e}"))?;
    let registrar = Uri::parse_str(&format!("sip:{domain}"))
        .map_err(|e| format!("Registrar URI: {e}"))?;
    let contact = Uri::parse_str(&format!("sip:{user}@{advertised_addr}"))
        .map_err(|e| format!("Contact URI: {e}"))?;

    let behind_nat = nat_contact.is_some() || stun::is_private_ip(local_addr.ip());
    let mut account = Account::new(aor, registrar, contact, transport_id, remote_addr)
        .expires(if behind_nat {
            NAT_REGISTER_EXPIRES
        } else {
            DEFAULT_REGISTER_EXPIRES
        });
    if behind_nat && cfg.transport == SipTransport::Udp {
        account = account
            .keepalive(NAT_KEEPALIVE_INTERVAL)
            .map_err(|e| format!("Keepalive config: {e}"))?;
    }
    if !cfg.password.is_empty() {
        account = account.credentials(Credentials::new(user, &cfg.password));
    }
    let account_id = agent.add_account(account);
    agent
        .register(account_id, now)
        .map_err(|e| format!("REGISTER failed: {e}"))?;

    listener.on_registration_changed(SipRegistrationState {
        registered: false,
        status: "Connecting...".to_owned(),
        account_name: user.to_owned(),
        transport: cfg.transport.label().to_owned(),
    });

    let call_state = SipCallState {
        phase: CallPhase::Idle,
        remote_uri: String::new(),
        display_name: String::new(),
        codec_name: String::new(),
        sample_rate: 8_000,
        detail: String::new(),
        is_held: false,
        is_muted: false,
        is_recording: false,
    };

    let mut ep = ActiveEndpoint {
        config: cfg,
        remote_addr,
        local_addr,
        nat_contact,
        transport_id,
        agent,
        engine,
        account_id,
        registered: false,
        pending_dial: None,
        media: HashMap::new(),
        active_call: None,
        call_state,
        recording_path: None,
        sip_udp,
        tcp_tx,
        audio_session: None,
        input_device,
        output_device,
        #[cfg(not(target_os = "android"))]
        ringback_sample_offset: 0,
        #[cfg(not(target_os = "android"))]
        ringback_next_play: None,
        _io_abort: abort_handles,
    };
    while let Some(tx) = ep.agent.poll_transmit() {
        send_sip_transmit(&ep, tx.destination, tx.payload.to_vec());
    }
    Ok(ep)
}

async fn discover_nat(socket: &UdpSocket, local: SocketAddr, primary: &str) -> Option<SocketAddr> {
    let fallback = if primary.eq_ignore_ascii_case("stun.cloudflare.com:3478") {
        "stun.l.google.com:19302"
    } else {
        "stun.cloudflare.com:3478"
    };
    let attempt = tokio::time::timeout(STUN_BUDGET, async {
        let first = try_stun(socket, primary).await;
        let second = try_stun(socket, fallback).await;
        (first, second)
    })
    .await;
    match attempt {
        Ok((first, second)) => {
            if let Some(mapped) = stun::cone_mapping(local, &[first, second]) {
                log::info!("SIP STUN cone NAT mapped={mapped} (local={local})");
                Some(mapped)
            } else {
                if first.is_some() || second.is_some() {
                    log::info!("SIP STUN symmetric NAT detected (first={first:?}, second={second:?}); keeping local Contact");
                } else {
                    log::info!("SIP STUN unavailable: no binding response");
                }
                None
            }
        }
        Err(_) => {
            log::info!("SIP STUN unavailable: timed out");
            None
        }
    }
}

async fn try_stun(socket: &UdpSocket, server: &str) -> Option<SocketAddr> {
    let target = if server.contains(':') {
        server.to_owned()
    } else {
        format!("{server}:3478")
    };
    let want_ipv4 = socket.local_addr().map(|a| a.is_ipv4()).unwrap_or(true);
    let peer = tokio::net::lookup_host(&target)
        .await
        .ok()?
        .find(|address| address.is_ipv4() == want_ipv4)?;
    let (request, transaction) = stun::binding_request();
    socket.send_to(&request, peer).await.ok()?;
    let mut buffer = [0_u8; 512];
    loop {
        let (length, from) = socket.recv_from(&mut buffer).await.ok()?;
        if from != peer {
            continue;
        }
        if let Some(mapped) = stun::parse_response(&buffer[..length], &transaction) {
            return Some(mapped);
        }
    }
}

async fn best_effort_unregister(mut ep: ActiveEndpoint) {
    if ep.registered {
        let _ = ep.agent.unregister(ep.account_id, Instant::now());
        let mut transmits = Vec::new();
        while let Some(tx) = ep.agent.poll_transmit() {
            transmits.push((tx.destination, tx.payload.to_vec()));
        }
        if let Some(udp) = &ep.sip_udp {
            for (dest, payload) in transmits {
                let _ = udp.send_to(&payload, dest).await;
            }
            tokio::time::sleep(Duration::from_millis(40)).await;
        } else if let Some(tcp_tx) = &ep.tcp_tx {
            for (_, payload) in transmits {
                let _ = tcp_tx.send(payload);
            }
            tokio::time::sleep(Duration::from_millis(50)).await;
        }
    }
    abort_endpoint(ep);
}

fn send_sip_transmit(ep: &ActiveEndpoint, destination: SocketAddr, payload: Vec<u8>) {
    if let Some(udp) = &ep.sip_udp {
        let udp = Arc::clone(udp);
        tokio::spawn(async move {
            let _ = udp.send_to(&payload, destination).await;
        });
    } else if let Some(tcp_tx) = &ep.tcp_tx {
        let _ = tcp_tx.send(payload);
    }
}

async fn send_sip_transmit_now(
    sip_udp: Option<Arc<UdpSocket>>,
    tcp_tx: Option<UnboundedSender<Vec<u8>>>,
    destination: SocketAddr,
    payload: Vec<u8>,
) {
    if let Some(udp) = sip_udp {
        let _ = udp.send_to(&payload, destination).await;
    } else if let Some(tx) = tcp_tx {
        let _ = tx.send(payload);
    }
}

/// Waits briefly for in-flight SIP BYE/CANCEL/486 transactions to complete (or be retransmitted)
/// before tearing down the socket during unregister.
async fn drain_terminating_calls(
    ep: &mut ActiveEndpoint,
    sip_in_rx: &mut UnboundedReceiver<(Vec<u8>, SocketAddr)>,
) {
    let deadline = tokio::time::Instant::now() + HANGUP_DRAIN_TIMEOUT;
    let mut drain_tick = tokio::time::interval(TICK_INTERVAL);
    drain_tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);

    while !ep.agent.calls().is_empty() && tokio::time::Instant::now() < deadline {
        let now = Instant::now();
        let mut transmits = Vec::new();
        while let Some(tx) = ep.agent.poll_transmit() {
            transmits.push((tx.destination, tx.payload.to_vec()));
        }
        for (dest, payload) in transmits {
            send_sip_transmit_now(ep.sip_udp.clone(), ep.tcp_tx.clone(), dest, payload).await;
        }
        while ep.engine.poll_event(&mut ep.agent, now).is_some() {}
        if ep.agent.calls().is_empty() {
            break;
        }
        tokio::select! {
            _ = tokio::time::sleep_until(deadline) => break,
            maybe_pkt = sip_in_rx.recv() => {
                if let Some((bytes, from)) = maybe_pkt {
                    let input = match ep.config.transport {
                        SipTransport::Udp => Input::Datagram {
                            transport: ep.transport_id,
                            remote: from,
                            local: ep.local_addr,
                            data: &bytes,
                        },
                        SipTransport::Tcp => Input::StreamData {
                            transport: ep.transport_id,
                            data: &bytes,
                        },
                    };
                    let _ = ep.agent.receive(input, Instant::now());
                } else {
                    break;
                }
            }
            _ = drain_tick.tick() => {
                ep.agent.handle_timeout(Instant::now());
            }
        }
    }
    let mut transmits = Vec::new();
    while let Some(tx) = ep.agent.poll_transmit() {
        transmits.push((tx.destination, tx.payload.to_vec()));
    }
    for (dest, payload) in transmits {
        send_sip_transmit_now(ep.sip_udp.clone(), ep.tcp_tx.clone(), dest, payload).await;
    }
}

fn abort_endpoint(ep: ActiveEndpoint) {
    for h in &ep._io_abort {
        h.abort();
    }
}

fn same_account_endpoint(a: &SipAccountConfig, b: &SipAccountConfig) -> bool {
    a.username == b.username
        && a.password == b.password
        && a.server == b.server
        && a.port == b.port
        && a.transport == b.transport
        && a.codec_preference == b.codec_preference
        && a.stun_server == b.stun_server
        && a.echo_cancellation == b.echo_cancellation
}

fn reset_call_state_to_idle(
    ep: &mut ActiveEndpoint,
    detail: String,
    listener: &Arc<dyn SipEventListener>,
) {
    ep.call_state = SipCallState {
        phase: CallPhase::Idle,
        remote_uri: String::new(),
        display_name: String::new(),
        codec_name: String::new(),
        sample_rate: 8_000,
        detail,
        is_held: false,
        is_muted: false,
        is_recording: false,
    };
    listener.on_call_changed(ep.call_state.clone());
}

fn finish_active_call(
    ep: &mut ActiveEndpoint,
    detail: String,
    bridge: &Arc<PcmBridge>,
    muted: &Arc<AtomicBool>,
    listener: &Arc<dyn SipEventListener>,
) {
    if let Some(call) = ep.active_call.take() {
        ep.media.remove(&call);
    }
    ep.pending_dial = None;
    ep.audio_session = None;
    #[cfg(not(target_os = "android"))]
    {
        ep.ringback_sample_offset = 0;
        ep.ringback_next_play = None;
    }
    bridge.clear();
    muted.store(false, Ordering::Relaxed);
    if let Some(path) = ep.recording_path.take() {
        listener.on_recording_changed(false, path);
    }
    reset_call_state_to_idle(ep, detail, listener);
}

fn queue_pending_dial(
    ep: &mut ActiveEndpoint,
    target: &str,
    remote_uri: String,
    muted: &AtomicBool,
    listener: &Arc<dyn SipEventListener>,
    now: Instant,
) {
    ep.pending_dial = Some(PendingDial {
        target: target.to_owned(),
        started_at: now,
    });
    ep.call_state = SipCallState {
        phase: CallPhase::Dialing,
        remote_uri,
        display_name: clean_sip_user(target),
        codec_name: String::new(),
        sample_rate: 8_000,
        detail: "Connecting...".to_owned(),
        is_held: false,
        is_muted: muted.load(Ordering::Relaxed),
        is_recording: false,
    };
    listener.on_call_changed(ep.call_state.clone());
}

fn start_outgoing_call(
    ep: &mut ActiveEndpoint,
    target: &str,
    muted: &AtomicBool,
    listener: &Arc<dyn SipEventListener>,
    now: Instant,
) {
    let err_msg = match build_target_uri(target, &ep.config.server) {
        Ok(uri) => match MediaSocket::bind(now) {
            Ok(media) => {
                let port = media.port().unwrap_or(0);
                let local_media = SocketAddr::new(ep.media_ip(), port);
                let outgoing = OutgoingCall::new(uri.clone())
                    .to_address(ep.transport_id, ep.remote_addr);
                match ep
                    .engine
                    .place(&mut ep.agent, ep.account_id, outgoing, local_media, now)
                {
                    Ok(call) => {
                        ep.media.insert(call, media);
                        ep.active_call = Some(call);
                        ep.call_state = SipCallState {
                            phase: CallPhase::Dialing,
                            remote_uri: uri.to_string(),
                            display_name: clean_sip_user(target),
                            codec_name: String::new(),
                            sample_rate: 8_000,
                            detail: "Dialing...".to_owned(),
                            is_held: false,
                            is_muted: muted.load(Ordering::Relaxed),
                            is_recording: false,
                        };
                        listener.on_call_changed(ep.call_state.clone());
                        return;
                    }
                    Err(e) => format!("Place call failed: {e}"),
                }
            }
            Err(e) => format!("RTP socket bind failed: {e}"),
        },
        Err(e) => e,
    };

    listener.on_error(err_msg.clone());
    if ep.call_state.phase != CallPhase::Idle {
        reset_call_state_to_idle(ep, err_msg, listener);
    }
}

async fn run_engine_loop(
    mut cmd_rx: UnboundedReceiver<EngineCmd>,
    listener: Arc<dyn SipEventListener>,
    bridge: Arc<PcmBridge>,
    muted: Arc<AtomicBool>,
) {
    let mut endpoint: Option<ActiveEndpoint> = None;
    let (_dead_tx, mut sip_in_rx) = unbounded_channel::<(Vec<u8>, SocketAddr)>();
    let mut selected_in: Option<String> = None;
    let mut selected_out: Option<String> = None;
    let mut tick = tokio::time::interval(TICK_INTERVAL);
    tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
    let mut last_stats = Instant::now();

    loop {
        tokio::select! {
            Some(cmd) = cmd_rx.recv() => {
                match cmd {
                    EngineCmd::Shutdown => break,
                    EngineCmd::ConfigureAndRegister(cfg) => {
                        if let Some(old) = endpoint.take() {
                            best_effort_unregister(old).await;
                        }
                        bridge.clear();
                        let (tx, rx) = unbounded_channel();
                        sip_in_rx = rx;
                        match setup_endpoint(cfg, selected_in.clone(), selected_out.clone(), tx, &listener).await {
                            Ok(ep) => endpoint = Some(ep),
                            Err(err) => {
                                listener.on_error(err.clone());
                                listener.on_registration_changed(SipRegistrationState {
                                    registered: false,
                                    status: err,
                                    account_name: String::new(),
                                    transport: String::new(),
                                });
                            }
                        }
                    }
                    EngineCmd::Unregister => {
                        if let Some(mut ep) = endpoint.take() {
                            if let Some(call) = ep.active_call.take() {
                                let now = Instant::now();
                                let res = if ep.call_state.phase == CallPhase::Incoming {
                                    ep.agent.reject(call, sipral::StatusCode::BUSY_HERE, now)
                                } else {
                                    ep.agent.hangup(call, now)
                                };
                                if let Err(err) = res {
                                    log::warn!("unregister hangup/reject failed: {err}");
                                }
                                ep.media.remove(&call);
                                ep.pending_dial = None;
                                ep.audio_session = None;
                                #[cfg(not(target_os = "android"))]
                                {
                                    ep.ringback_sample_offset = 0;
                                    ep.ringback_next_play = None;
                                }
                                muted.store(false, Ordering::Relaxed);
                                if let Some(path) = ep.recording_path.take() {
                                    listener.on_recording_changed(false, path);
                                }
                                reset_call_state_to_idle(&mut ep, "Disconnected".to_owned(), &listener);
                            } else if ep.pending_dial.take().is_some() {
                                ep.media.clear();
                                ep.audio_session = None;
                                #[cfg(not(target_os = "android"))]
                                {
                                    ep.ringback_sample_offset = 0;
                                    ep.ringback_next_play = None;
                                }
                                muted.store(false, Ordering::Relaxed);
                                if let Some(path) = ep.recording_path.take() {
                                    listener.on_recording_changed(false, path);
                                }
                                reset_call_state_to_idle(&mut ep, "Disconnected".to_owned(), &listener);
                            }
                            if !ep.agent.calls().is_empty() {
                                drain_terminating_calls(&mut ep, &mut sip_in_rx).await;
                            }
                            let _ = ep.agent.unregister(ep.account_id, Instant::now());
                            let mut transmits = Vec::new();
                            while let Some(tx) = ep.agent.poll_transmit() {
                                transmits.push((tx.destination, tx.payload.to_vec()));
                            }
                            if let Some(udp) = &ep.sip_udp {
                                for (dest, payload) in transmits {
                                    let _ = udp.send_to(&payload, dest).await;
                                }
                            } else if let Some(tcp_tx) = &ep.tcp_tx {
                                for (_, payload) in transmits {
                                    let _ = tcp_tx.send(payload);
                                }
                                tokio::time::sleep(Duration::from_millis(50)).await;
                            }
                            let username = ep.config.username.clone();
                            let transport = ep.config.transport.label().to_owned();
                            abort_endpoint(ep);
                            bridge.clear();
                            let (_dead_tx, rx) = unbounded_channel();
                            sip_in_rx = rx;
                            listener.on_registration_changed(SipRegistrationState {
                                registered: false,
                                status: "Offline".to_owned(),
                                account_name: username,
                                transport,
                            });
                        } else {
                            listener.on_registration_changed(SipRegistrationState {
                                registered: false,
                                status: "Offline".to_owned(),
                                account_name: String::new(),
                                transport: String::new(),
                            });
                        }
                    }
                    EngineCmd::PlaceCall(target) => {
                        if let Some(ep) = endpoint.as_mut() {
                            if ep.active_call.is_some() || ep.pending_dial.is_some() {
                                listener.on_error("Call already active".to_owned());
                            } else if ep.registered {
                                start_outgoing_call(ep, &target, &muted, &listener, Instant::now());
                            } else {
                                match build_target_uri(&target, &ep.config.server) {
                                    Ok(uri) => queue_pending_dial(
                                        ep,
                                        &target,
                                        uri.to_string(),
                                        &muted,
                                        &listener,
                                        Instant::now(),
                                    ),
                                    Err(e) => listener.on_error(e),
                                }
                            }
                        } else {
                            listener.on_error("No SIP account configured".to_owned());
                        }
                    }
                    EngineCmd::PlaceCallWithConfig { config, target } => {
                        let parsed_uri = match build_target_uri(&target, &config.server) {
                            Ok(uri) => uri,
                            Err(e) => {
                                listener.on_error(e);
                                continue;
                            }
                        };

                        let should_recreate = endpoint.as_ref().is_some_and(|ep| {
                            ep.active_call.is_none()
                                && ep.pending_dial.is_none()
                                && !same_account_endpoint(&ep.config, &config)
                        });
                        if should_recreate && let Some(old) = endpoint.take() {
                            abort_endpoint(old);
                            bridge.clear();
                        }

                        if endpoint.is_none() {
                            let (tx, rx) = unbounded_channel();
                            sip_in_rx = rx;
                            match setup_endpoint(
                                config,
                                selected_in.clone(),
                                selected_out.clone(),
                                tx,
                                &listener,
                            )
                            .await
                            {
                                Ok(mut ep) => {
                                    queue_pending_dial(
                                        &mut ep,
                                        &target,
                                        parsed_uri.to_string(),
                                        &muted,
                                        &listener,
                                        Instant::now(),
                                    );
                                    endpoint = Some(ep);
                                }
                                Err(err) => {
                                    listener.on_error(err.clone());
                                    listener.on_registration_changed(SipRegistrationState {
                                        registered: false,
                                        status: err,
                                        account_name: String::new(),
                                        transport: String::new(),
                                    });
                                }
                            }
                        } else if let Some(ep) = endpoint.as_mut() {
                            if ep.active_call.is_some() || ep.pending_dial.is_some() {
                                listener.on_error("Call already active".to_owned());
                            } else if ep.registered {
                                start_outgoing_call(ep, &target, &muted, &listener, Instant::now());
                            } else {
                                queue_pending_dial(
                                    ep,
                                    &target,
                                    parsed_uri.to_string(),
                                    &muted,
                                    &listener,
                                    Instant::now(),
                                );
                            }
                        }
                    }
                    EngineCmd::AnswerCall => {
                        if let Some(ep) = endpoint.as_mut()
                            && let Some(call) = ep.active_call
                        {
                            let now = Instant::now();
                            match MediaSocket::bind(now) {
                                Ok(media) => {
                                    let port = media.port().unwrap_or(0);
                                    let local_media = SocketAddr::new(ep.media_ip(), port);
                                    if let Err(e) = ep.engine.answer(&mut ep.agent, call, local_media, now) {
                                        listener.on_error(format!("Answer failed: {e}"));
                                    } else {
                                        ep.media.insert(call, media);
                                    }
                                }
                                Err(e) => listener.on_error(format!("RTP bind failed: {e}")),
                            }
                        }
                    }
                    EngineCmd::HangupCall => {
                        if let Some(ep) = endpoint.as_mut() {
                            if ep.pending_dial.take().is_some() && ep.active_call.is_none() {
                                finish_active_call(ep, "Canceled".to_owned(), &bridge, &muted, &listener);
                            } else if let Some(call) = ep.active_call {
                                let now = Instant::now();
                                let res = if ep.call_state.phase == CallPhase::Incoming {
                                    ep.agent.reject(call, sipral::StatusCode::BUSY_HERE, now)
                                } else {
                                    ep.agent.hangup(call, now)
                                };
                                if let Err(err) = res {
                                    log::warn!("hangup/reject failed: {err}");
                                }
                                let mut transmits = Vec::new();
                                while let Some(tx) = ep.agent.poll_transmit() {
                                    transmits.push((tx.destination, tx.payload.to_vec()));
                                }
                                for (dest, payload) in transmits {
                                    send_sip_transmit_now(ep.sip_udp.clone(), ep.tcp_tx.clone(), dest, payload).await;
                                }
                                finish_active_call(ep, "Ended".to_owned(), &bridge, &muted, &listener);
                            } else if ep.call_state.phase != CallPhase::Idle {
                                finish_active_call(ep, "Ended".to_owned(), &bridge, &muted, &listener);
                            }
                        }
                    }
                    EngineCmd::SetHold(held) => {
                        if let Some(ep) = endpoint.as_mut()
                            && let Some(call) = ep.active_call
                        {
                            let now = Instant::now();
                            let res = if held {
                                ep.agent.hold(call, now)
                            } else {
                                ep.agent.resume(call, now)
                            };
                            if let Err(e) = res {
                                listener.on_error(format!("Hold change failed: {e}"));
                            }
                        }
                    }
                    EngineCmd::Transfer(target) => {
                        if let Some(ep) = endpoint.as_mut()
                            && let Some(call) = ep.active_call
                        {
                            match build_target_uri(&target, &ep.config.server) {
                                Ok(uri) => {
                                    if let Err(e) = ep.agent.transfer(call, &uri, Instant::now()) {
                                        listener.on_error(format!("Transfer failed: {e}"));
                                    }
                                }
                                Err(e) => listener.on_error(e),
                            }
                        }
                    }
                    EngineCmd::SendDtmf(digits) => {
                        if let Some(ep) = endpoint.as_mut()
                            && let Some(call) = ep.active_call
                            && let Some(mut session) = ep.engine.session(call)
                        {
                            for ch in digits.chars() {
                                if let Some(d) = Digit::from_char(ch) {
                                    let _ = session.send_dtmf(d, DEFAULT_DIGIT);
                                }
                            }
                        }
                    }
                    EngineCmd::SetMuted(is_muted) => {
                        if let Some(ep) = endpoint.as_mut() {
                            ep.call_state.is_muted = is_muted;
                            listener.on_call_changed(ep.call_state.clone());
                        }
                    }
                    EngineCmd::StartRecording(path) => {
                        if let Some(ep) = endpoint.as_mut()
                            && let Some(call) = ep.active_call
                            && let Some(mut session) = ep.engine.session(call)
                        {
                            match File::create(&path) {
                                Ok(file) => {
                                    if let Err(e) = session.start_recording(Box::new(file)) {
                                        listener.on_error(format!("Recording failed: {e}"));
                                    } else {
                                        ep.recording_path = Some(path.clone());
                                        ep.call_state.is_recording = true;
                                        listener.on_recording_changed(true, path);
                                        listener.on_call_changed(ep.call_state.clone());
                                    }
                                }
                                Err(e) => listener.on_error(format!("Create recording file: {e}")),
                            }
                        }
                    }
                    EngineCmd::StopRecording => {
                        if let Some(ep) = endpoint.as_mut()
                            && let Some(call) = ep.active_call
                            && let Some(mut session) = ep.engine.session(call)
                        {
                            let _ = session.stop_recording();
                            let path = ep.recording_path.take().unwrap_or_default();
                            ep.call_state.is_recording = false;
                            listener.on_recording_changed(false, path);
                            listener.on_call_changed(ep.call_state.clone());
                        }
                    }
                    EngineCmd::SetAudioDevices { input_id, output_id } => {
                        selected_in = input_id;
                        selected_out = output_id;
                        if let Some(ep) = endpoint.as_mut() {
                            ep.input_device = selected_in.clone();
                            ep.output_device = selected_out.clone();
                        }
                    }
                    EngineCmd::NetworkChanged => {
                        if let Some(old) = endpoint.take() {
                            let cfg = old.config.clone();
                            best_effort_unregister(old).await;
                            bridge.clear();
                            let (tx, rx) = unbounded_channel();
                            sip_in_rx = rx;
                            match setup_endpoint(cfg, selected_in.clone(), selected_out.clone(), tx, &listener).await {
                                Ok(ep) => endpoint = Some(ep),
                                Err(err) => listener.on_error(err),
                            }
                        }
                    }
                }
            }
            Some((bytes, from)) = sip_in_rx.recv() => {
                if let Some(ep) = endpoint.as_mut() {
                    let now = Instant::now();
                    let input = match ep.config.transport {
                        SipTransport::Udp => Input::Datagram {
                            transport: ep.transport_id,
                            remote: from,
                            local: ep.local_addr,
                            data: &bytes,
                        },
                        SipTransport::Tcp => Input::StreamData {
                            transport: ep.transport_id,
                            data: &bytes,
                        },
                    };
                    let _ = ep.agent.receive(input, now);
                }
            }
            _ = tick.tick() => {
                if let Some(ep) = endpoint.as_mut() {
                    let now = Instant::now();
                    while let Some(tx) = ep.agent.poll_transmit() {
                        send_sip_transmit(ep, tx.destination, tx.payload.to_vec());
                    }
                    while let Some(event) = ep.engine.poll_event(&mut ep.agent, now) {
                        handle_sipral_event(ep, event, &listener, &bridge, &muted, now);
                    }
                    if ep
                        .pending_dial
                        .as_ref()
                        .is_some_and(|p| now.duration_since(p.started_at) >= REGISTER_WAIT_TIMEOUT)
                        && let Some(pending) = ep.pending_dial.take()
                    {
                        start_outgoing_call(ep, &pending.target, &muted, &listener, now);
                    }
                    ep.engine.handle_timeout(now);
                    ep.agent.handle_timeout(now);

                    let is_muted = muted.load(Ordering::Relaxed);
                    #[cfg(not(target_os = "android"))]
                    let play_local_ringback = ep.call_state.phase == CallPhase::Ringing
                        && ep.audio_session.is_some()
                        && ep.ringback_next_play.is_some()
                        && !ep
                            .active_call
                            .and_then(|c| ep.media.get(&c))
                            .is_some_and(|m| m.last_rtp_rx.is_some());
                    #[cfg(target_os = "android")]
                    let play_local_ringback = false;

                    let active_calls: Vec<CallHandle> = ep.engine.active().collect();
                    for call in active_calls {
                        if let Some(mut session) = ep.engine.session(call)
                            && let Some(media) = ep.media.get_mut(&call)
                        {
                            media.tick(&mut session, &bridge, is_muted, play_local_ringback, now);
                        }
                    }
                    #[cfg(not(target_os = "android"))]
                    if play_local_ringback
                        && let Some(audio) = &ep.audio_session
                        && let Some(next_play) = ep.ringback_next_play
                    {
                        let sample_rate = audio.sample_rate.max(8_000);
                        let frame_len = ((sample_rate as usize) * 20 / 1_000).clamp(1, MAX_APP_SAMPLES);
                        let mut frame = [0_i16; MAX_APP_SAMPLES];
                        let mut next = next_play;
                        let mut guard = 0_usize;
                        while now >= next && guard < 4 {
                            guard += 1;
                            let slice = &mut frame[..frame_len];
                            audio::fill_ringback_frame(slice, ep.ringback_sample_offset, sample_rate);
                            ep.ringback_sample_offset =
                                ep.ringback_sample_offset.saturating_add(frame_len as u64);
                            bridge.push_playback(slice);
                            next += FRAME_PACE;
                        }
                        ep.ringback_next_play = Some(if now >= next { now } else { next });
                    }
                    while let Some((call, dest, payload)) = ep.engine.poll_rtcp(now) {
                        if let Some(media) = ep.media.get(&call) {
                            media.send_rtcp(dest, &payload);
                        }
                    }
                    while let Some((call, dest, payload)) = ep.engine.poll_farewell() {
                        if let Some(media) = ep.media.get(&call) {
                            media.send_rtcp(dest, &payload);
                        }
                    }
                    while let Some(tx) = ep.agent.poll_transmit() {
                        send_sip_transmit(ep, tx.destination, tx.payload.to_vec());
                    }

                    if now.duration_since(last_stats) >= STATS_INTERVAL {
                        last_stats = now;
                        if let Some(call) = ep.active_call
                            && let Some(session) = ep.engine.session(call)
                        {
                            let s = session.statistics(now);
                            let mos = s.voip_metrics.as_ref().map_or(4.3, |v| f64::from(v.mos_lq) / 10.0);
                            let jitter_ms = s.quality.jitter.as_secs_f64() * 1000.0;
                            let last_rx = ep.media.get(&call).and_then(|m| m.last_rtp_rx);
                            let signal_level = compute_signal_level(
                                s.quality.received,
                                s.quality.lost,
                                jitter_ms,
                                last_rx,
                                now,
                            );
                            listener.on_quality_stats(CallQualityStats {
                                codec_name: s.codec.encoding_name().to_owned(),
                                sample_rate: session.sample_rate(),
                                packets_rx: s.quality.received,
                                packets_lost: s.quality.lost,
                                jitter_ms,
                                rtt_ms: s.round_trip.map_or(0.0, |d| d.as_secs_f64() * 1000.0),
                                mos,
                                signal_level,
                            });
                        }
                    }
                }
            }
        }
    }
    if let Some(ep) = endpoint.take() {
        abort_endpoint(ep);
    }
}

fn handle_sipral_event(
    ep: &mut ActiveEndpoint,
    event: Event,
    listener: &Arc<dyn SipEventListener>,
    bridge: &Arc<PcmBridge>,
    muted: &Arc<AtomicBool>,
    now: Instant,
) {
    match event {
        Event::Signalling(UaEvent::Registered { .. }) => {
            ep.registered = true;
            listener.on_registration_changed(SipRegistrationState {
                registered: true,
                status: "Connected".to_owned(),
                account_name: ep.config.username.clone(),
                transport: ep.config.transport.label().to_owned(),
            });
            if let Some(pending) = ep.pending_dial.take() {
                start_outgoing_call(ep, &pending.target, muted, listener, now);
            }
        }
        Event::Signalling(UaEvent::RegistrationFailed { reason, status, .. }) => {
            ep.registered = false;
            let code = status.map(|s| format!(" ({s})")).unwrap_or_default();
            listener.on_registration_changed(SipRegistrationState {
                registered: false,
                status: format!("{reason}{code}"),
                account_name: ep.config.username.clone(),
                transport: ep.config.transport.label().to_owned(),
            });
            if let Some(pending) = ep.pending_dial.take() {
                start_outgoing_call(ep, &pending.target, muted, listener, now);
            }
        }
        Event::Signalling(UaEvent::Unregistered { .. }) => {
            ep.registered = false;
            listener.on_registration_changed(SipRegistrationState {
                registered: false,
                status: "Offline".to_owned(),
                account_name: ep.config.username.clone(),
                transport: ep.config.transport.label().to_owned(),
            });
        }
        Event::Signalling(UaEvent::IncomingCall { call, identity, .. }) => {
            if ep.active_call.is_some() || ep.pending_dial.is_some() {
                let _ = ep.agent.reject(call, sipral::StatusCode::BUSY_HERE, now);
                return;
            }
            let (remote_uri, display_name) = match identity {
                Some(id) => (
                    String::from_utf8_lossy(&id.from_uri).into_owned(),
                    String::from_utf8_lossy(&id.from_display).trim().to_owned(),
                ),
                None => (String::new(), String::new()),
            };
            let _ = ep.agent.ring(call, None, now);
            ep.active_call = Some(call);
            ep.call_state = SipCallState {
                phase: CallPhase::Incoming,
                remote_uri: remote_uri.clone(),
                display_name: if display_name.is_empty() {
                    clean_sip_user(&remote_uri)
                } else {
                    display_name
                },
                codec_name: String::new(),
                sample_rate: 8_000,
                detail: "Ringing...".to_owned(),
                is_held: false,
                is_muted: false,
                is_recording: false,
            };
            listener.on_call_changed(ep.call_state.clone());
        }
        Event::Signalling(UaEvent::CallProgress { call, status, .. }) if Some(call) == ep.active_call => {
            #[cfg(not(target_os = "android"))]
            let was_ringing = ep.call_state.phase == CallPhase::Ringing;
            ep.call_state.phase = CallPhase::Ringing;
            ep.call_state.detail = format!("Ringing ({status})");
            #[cfg(not(target_os = "android"))]
            if !was_ringing {
                if ep.audio_session.is_none() {
                    match audio::start_streams(
                        Arc::clone(bridge),
                        ep.input_device.as_deref(),
                        ep.output_device.as_deref(),
                    ) {
                        Ok(session_audio) => {
                            let app_rate = session_audio.sample_rate;
                            if let Some(mut sess) = ep.engine.session(call) {
                                let _ = sess.set_application_rate(Some(app_rate));
                            }
                            ep.audio_session = Some(session_audio);
                        }
                        Err(e) => listener.on_error(format!("Ringback audio start failed: {e}")),
                    }
                }
                ep.ringback_sample_offset = 0;
                ep.ringback_next_play = Some(now);
            }
            listener.on_call_changed(ep.call_state.clone());
        }
        Event::Signalling(UaEvent::CallConfirmed { call, .. }) if Some(call) == ep.active_call => {
            #[cfg(not(target_os = "android"))]
            {
                if ep.call_state.phase == CallPhase::Ringing {
                    bridge.clear();
                }
                ep.ringback_sample_offset = 0;
                ep.ringback_next_play = None;
            }
            ep.call_state.phase = CallPhase::Active;
            ep.call_state.detail = "Connected".to_owned();
            if ep.audio_session.is_none() {
                match audio::start_streams(
                    Arc::clone(bridge),
                    ep.input_device.as_deref(),
                    ep.output_device.as_deref(),
                ) {
                    Ok(session_audio) => {
                        let app_rate = session_audio.sample_rate;
                        if let Some(mut sess) = ep.engine.session(call) {
                            let _ = sess.set_application_rate(Some(app_rate));
                        }
                        ep.audio_session = Some(session_audio);
                    }
                    Err(e) => listener.on_error(format!("Audio start failed: {e}")),
                }
            }
            listener.on_call_changed(ep.call_state.clone());
        }
        Event::Signalling(UaEvent::SessionChanged { call, hold, .. }) if Some(call) == ep.active_call => {
            let held = hold.is_held();
            ep.call_state.is_held = held;
            ep.call_state.phase = if held { CallPhase::Hold } else { CallPhase::Active };
            ep.call_state.detail = hold.to_string();
            listener.on_call_changed(ep.call_state.clone());
        }
        Event::Media {
            call,
            event: MediaEvent::Started { codec, .. },
        } if Some(call) == ep.active_call => {
            ep.call_state.codec_name = codec.encoding_name().to_owned();
            if let Some(mut sess) = ep.engine.session(call) {
                let rate = sess.sample_rate();
                ep.call_state.sample_rate = rate;
                if let Some(audio) = &ep.audio_session {
                    let _ = sess.set_application_rate(Some(audio.sample_rate));
                }
            }
            listener.on_call_changed(ep.call_state.clone());
        }
        Event::Signalling(UaEvent::CallEnded { call, reason, status, .. }) if Some(call) == ep.active_call => {
            let detail = match status {
                Some(code) => format!("{reason} ({code})"),
                None => reason.to_string(),
            };
            finish_active_call(ep, detail, bridge, muted, listener);
        }
        _ => {}
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Mutex;

    struct DummyListener {
        statuses: Mutex<Vec<String>>,
        phases: Mutex<Vec<CallPhase>>,
    }

    impl DummyListener {
        fn new() -> Self {
            Self {
                statuses: Mutex::new(Vec::new()),
                phases: Mutex::new(Vec::new()),
            }
        }
    }

    impl SipEventListener for DummyListener {
        fn on_registration_changed(&self, state: SipRegistrationState) {
            self.statuses.lock().unwrap().push(state.status);
        }
        fn on_call_changed(&self, state: SipCallState) {
            self.phases.lock().unwrap().push(state.phase);
        }
        fn on_quality_stats(&self, _stats: CallQualityStats) {}
        fn on_recording_changed(&self, _recording: bool, _path: String) {}
        fn on_error(&self, message: String) {
            self.statuses.lock().unwrap().push(message);
        }
    }

    fn sample_config(port: u16) -> SipAccountConfig {
        SipAccountConfig {
            username: "alice".to_owned(),
            password: "secret".to_owned(),
            server: "127.0.0.1".to_owned(),
            port,
            transport: SipTransport::Udp,
            display_name: "Alice".to_owned(),
            codec_preference: crate::storage::CodecPreference::Auto,
            stun_server: "".to_owned(),
            echo_cancellation: true,
        }
    }

    #[test]
    fn engine_handle_starts_and_rejects_empty_config() {
        let listener = Arc::new(DummyListener::new());
        let handle = EngineHandle::start(listener.clone()).unwrap();
        handle.send(EngineCmd::ConfigureAndRegister(SipAccountConfig {
            username: "".to_owned(),
            password: "".to_owned(),
            server: "".to_owned(),
            port: 5060,
            transport: SipTransport::Udp,
            display_name: "".to_owned(),
            codec_preference: crate::storage::CodecPreference::Auto,
            stun_server: "".to_owned(),
            echo_cancellation: true,
        }));
        std::thread::sleep(Duration::from_millis(50));
        let msgs = listener.statuses.lock().unwrap();
        assert!(msgs.iter().any(|m| m.contains("required")));
    }

    #[test]
    fn unregister_tears_down_endpoint_so_network_change_stays_offline() {
        let listener = Arc::new(DummyListener::new());
        let handle = EngineHandle::start(listener.clone()).unwrap();
        handle.send(EngineCmd::ConfigureAndRegister(sample_config(59_991)));
        std::thread::sleep(Duration::from_millis(50));
        handle.send(EngineCmd::Unregister);
        std::thread::sleep(Duration::from_millis(50));
        let count_after_unregister = listener.statuses.lock().unwrap().len();
        handle.send(EngineCmd::NetworkChanged);
        std::thread::sleep(Duration::from_millis(50));

        let statuses = listener.statuses.lock().unwrap();
        assert_eq!(statuses.last().map(String::as_str), Some("Offline"));
        assert_eq!(statuses.len(), count_after_unregister);
    }

    #[test]
    fn place_call_with_config_dials_and_hangup_plus_unregister_returns_offline() {
        let listener = Arc::new(DummyListener::new());
        let handle = EngineHandle::start(listener.clone()).unwrap();
        handle.send(EngineCmd::PlaceCallWithConfig {
            config: sample_config(59_992),
            target: "100".to_owned(),
        });
        std::thread::sleep(Duration::from_millis(50));
        handle.send(EngineCmd::HangupCall);
        handle.send(EngineCmd::Unregister);
        std::thread::sleep(Duration::from_millis(50));

        let statuses = listener.statuses.lock().unwrap();
        assert!(statuses.iter().any(|s| s == "Connecting..."));
        assert_eq!(statuses.last().map(String::as_str), Some("Offline"));

        let phases = listener.phases.lock().unwrap();
        assert_eq!(phases.as_slice(), &[CallPhase::Dialing, CallPhase::Idle]);
    }

    #[test]
    fn ssrc_filter_ignores_interleaved_foreign_ssrc_and_switches_after_five_consecutive() {
        let mut filter = RtpSsrcFilter::new();
        assert!(filter.accept(0x1111_1111));
        for _ in 0..50 {
            assert!(filter.accept(0x1111_1111));
            assert!(!filter.accept(0x2222_2222));
        }
        assert_eq!(filter.active_ssrc, Some(0x1111_1111));
        assert_eq!(filter.ignored_foreign, 50);

        // One more packet from the active SSRC resets any pending foreign streak.
        assert!(filter.accept(0x1111_1111));
        for _ in 0..4 {
            assert!(!filter.accept(0x2222_2222));
        }
        assert_eq!(filter.active_ssrc, Some(0x1111_1111));
        assert!(filter.accept(0x2222_2222));
        assert_eq!(filter.active_ssrc, Some(0x2222_2222));
    }

    #[test]
    fn signal_level_grades_connecting_stall_and_quality_tiers() {
        let now = Instant::now();
        assert_eq!(compute_signal_level(0, 0, 0.0, None, now), 0);
        assert_eq!(compute_signal_level(100, 0, 5.0, Some(now), now), 4);
        assert_eq!(compute_signal_level(100, 2, 25.0, Some(now), now), 3);
        assert_eq!(compute_signal_level(100, 5, 50.0, Some(now), now), 2);
        assert_eq!(compute_signal_level(100, 15, 80.0, Some(now), now), 1);
        assert_eq!(
            compute_signal_level(100, 0, 5.0, Some(now - Duration::from_secs(2)), now),
            1
        );
    }
}
