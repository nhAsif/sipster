//! SIPster Rust SIP/RTP media engine bridged to Kotlin Multiplatform via Mozilla UniFFI.

pub mod audio;
pub mod engine;
pub mod storage;
pub mod stun;

use std::sync::Arc;

pub use audio::AudioDeviceInfo;
pub use engine::{
    CallPhase, CallQualityStats, EngineCmd, EngineHandle, SipCallState, SipEventListener,
    SipRegistrationState,
};
pub use storage::{CodecPreference, SipAccountConfig, SipTransport};

uniffi::setup_scaffolding!();

#[derive(Debug, uniffi::Error)]
pub enum SipError {
    InitFailed { reason: String },
}

impl core::fmt::Display for SipError {
    fn fmt(&self, f: &mut core::fmt::Formatter<'_>) -> core::fmt::Result {
        match self {
            Self::InitFailed { reason } => f.write_str(reason),
        }
    }
}

impl std::error::Error for SipError {}

#[derive(uniffi::Object)]
pub struct SipCore {
    handle: EngineHandle,
}

#[uniffi::export]
impl SipCore {
    #[uniffi::constructor]
    pub fn new(listener: Arc<dyn SipEventListener>) -> Result<Arc<Self>, SipError> {
        #[cfg(target_os = "android")]
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(if cfg!(debug_assertions) {
                    log::LevelFilter::Debug
                } else {
                    log::LevelFilter::Info
                })
                .with_tag("SipsterCore"),
        );

        let handle = EngineHandle::start(listener).map_err(|reason| SipError::InitFailed { reason })?;
        Ok(Arc::new(Self { handle }))
    }

    pub fn configure_and_register(&self, config: SipAccountConfig) {
        self.handle.send(EngineCmd::ConfigureAndRegister(config));
    }

    pub fn unregister(&self) {
        self.handle.send(EngineCmd::Unregister);
    }

    pub fn place_call(&self, target: String) {
        self.handle.send(EngineCmd::PlaceCall(target));
    }

    pub fn place_call_with_config(&self, config: SipAccountConfig, target: String) {
        self.handle
            .send(EngineCmd::PlaceCallWithConfig { config, target });
    }

    pub fn answer_call(&self) {
        self.handle.send(EngineCmd::AnswerCall);
    }

    pub fn hangup_call(&self) {
        self.handle.send(EngineCmd::HangupCall);
    }

    pub fn set_hold(&self, held: bool) {
        self.handle.send(EngineCmd::SetHold(held));
    }

    pub fn transfer_call(&self, target: String) {
        self.handle.send(EngineCmd::Transfer(target));
    }

    pub fn send_dtmf(&self, digits: String) {
        self.handle.send(EngineCmd::SendDtmf(digits));
    }

    pub fn set_muted(&self, muted: bool) {
        self.handle.set_muted(muted);
    }

    pub fn start_recording(&self, path: String) {
        self.handle.send(EngineCmd::StartRecording(path));
    }

    pub fn stop_recording(&self) {
        self.handle.send(EngineCmd::StopRecording);
    }

    pub fn set_audio_devices(&self, input_id: Option<String>, output_id: Option<String>) {
        self.handle
            .send(EngineCmd::SetAudioDevices { input_id, output_id });
    }

    pub fn on_network_changed(&self) {
        self.handle.send(EngineCmd::NetworkChanged);
    }

    pub fn list_audio_devices(&self) -> Vec<AudioDeviceInfo> {
        audio::list_devices()
    }

    pub fn push_capture_pcm(&self, samples: Vec<i16>) {
        self.handle.push_capture_pcm(&samples);
    }

    pub fn pop_playback_pcm(&self, frame_samples: u32) -> Vec<i16> {
        self.handle.pop_playback_pcm(frame_samples as usize)
    }
}
