//! Audio device enumeration and PCM bridge across Desktop (ALSA/PulseAudio/WASAPI via `cpal`)
//! and Android (20 ms PCM queues consumed by Android `AudioRecord`/`AudioTrack` + AAudio).

use std::collections::VecDeque;
use std::sync::{Arc, Mutex};

#[derive(Debug, Clone, uniffi::Record)]
pub struct AudioDeviceInfo {
    pub id: String,
    pub name: String,
    pub is_input: bool,
    pub is_output: bool,
    pub is_default: bool,
    pub backend: String,
}

/// Lock-light PCM sample queue for moving audio frames between OS audio callbacks and `sipral`.
pub struct PcmBridge {
    capture: Mutex<VecDeque<i16>>,
    playback: Mutex<VecDeque<i16>>,
    max_samples: usize,
}

impl PcmBridge {
    pub fn new() -> Self {
        Self {
            capture: Mutex::new(VecDeque::with_capacity(16_384)),
            playback: Mutex::new(VecDeque::with_capacity(16_384)),
            // Cap at ~200 ms at 48 kHz so stale audio never accumulates.
            max_samples: 9_600,
        }
    }

    pub fn clear(&self) {
        self.capture.lock().unwrap_or_else(|e| e.into_inner()).clear();
        self.playback.lock().unwrap_or_else(|e| e.into_inner()).clear();
    }

    pub fn push_capture(&self, samples: &[i16]) {
        let mut q = self.capture.lock().unwrap_or_else(|e| e.into_inner());
        for &s in samples {
            if q.len() >= self.max_samples {
                q.pop_front();
            }
            q.push_back(s);
        }
    }

    pub fn pop_capture_exact(&self, out: &mut [i16]) -> bool {
        let mut q = self.capture.lock().unwrap_or_else(|e| e.into_inner());
        if q.len() < out.len() {
            return false;
        }
        for slot in out.iter_mut() {
            *slot = q.pop_front().unwrap_or(0);
        }
        true
    }

    pub fn push_playback(&self, samples: &[i16]) {
        let mut q = self.playback.lock().unwrap_or_else(|e| e.into_inner());
        for &s in samples {
            if q.len() >= self.max_samples {
                q.pop_front();
            }
            q.push_back(s);
        }
    }

    pub fn pop_playback_or_zero(&self, out: &mut [i16]) {
        let mut q = self.playback.lock().unwrap_or_else(|e| e.into_inner());
        for slot in out.iter_mut() {
            *slot = q.pop_front().unwrap_or(0);
        }
    }
}

impl Default for PcmBridge {
    fn default() -> Self {
        Self::new()
    }
}

/// Generates a dual-tone telephony ringback ("boop-boop") PCM16 frame:
/// 400 Hz + 450 Hz with a 0.4 s ON, 0.2 s OFF, 0.4 s ON, 2.0 s OFF cadence and 10 ms fade edges.
#[cfg(any(not(target_os = "android"), test))]
pub fn fill_ringback_frame(out: &mut [i16], sample_offset: u64, sample_rate: u32) {
    use std::f64::consts::PI;

    const FREQ_LOW_HZ: f64 = 400.0;
    const FREQ_HIGH_HZ: f64 = 450.0;
    const TONE_AMPLITUDE: f64 = 6_500.0;

    const CYCLE_MS: u64 = 3_000;
    const FIRST_BURST_END_MS: u64 = 400;
    const SECOND_BURST_START_MS: u64 = 600;
    const SECOND_BURST_END_MS: u64 = 1_000;
    const FADE_MS: u64 = 10;

    if out.is_empty() || sample_rate == 0 {
        return;
    }

    let rate = u64::from(sample_rate);
    let cycle_samples = (CYCLE_MS * rate) / 1_000;
    let first_end = (FIRST_BURST_END_MS * rate) / 1_000;
    let second_start = (SECOND_BURST_START_MS * rate) / 1_000;
    let second_end = (SECOND_BURST_END_MS * rate) / 1_000;
    let fade_samples = ((FADE_MS * rate) / 1_000).max(1);

    let burst_envelope = |pos_in_burst: u64, burst_len: u64| -> f64 {
        let fade_in = if pos_in_burst < fade_samples {
            pos_in_burst as f64 / fade_samples as f64
        } else {
            1.0
        };
        let remaining = burst_len.saturating_sub(1).saturating_sub(pos_in_burst);
        let fade_out = if remaining < fade_samples {
            remaining as f64 / fade_samples as f64
        } else {
            1.0
        };
        fade_in.min(fade_out).clamp(0.0, 1.0)
    };

    for (i, slot) in out.iter_mut().enumerate() {
        let global_sample = sample_offset.saturating_add(i as u64);
        let pos_in_cycle = global_sample % cycle_samples;
        let envelope = if pos_in_cycle < first_end {
            burst_envelope(pos_in_cycle, first_end)
        } else if pos_in_cycle >= second_start && pos_in_cycle < second_end {
            burst_envelope(pos_in_cycle - second_start, second_end - second_start)
        } else {
            0.0
        };
        if envelope <= 0.0 {
            *slot = 0;
        } else {
            let t = global_sample as f64 / f64::from(sample_rate);
            let sample = ((2.0 * PI * FREQ_LOW_HZ * t).sin()
                + (2.0 * PI * FREQ_HIGH_HZ * t).sin())
                * TONE_AMPLITUDE
                * envelope;
            *slot = sample.round().clamp(-32_768.0, 32_767.0) as i16;
        }
    }
}

#[cfg(not(target_os = "android"))]
mod desktop {
    use super::*;
    use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
    use cpal::{SampleFormat, Stream, StreamConfig};

    pub struct DesktopAudioSession {
        _input_stream: Option<Stream>,
        _output_stream: Option<Stream>,
        pub sample_rate: u32,
    }

    pub fn list_devices() -> Vec<AudioDeviceInfo> {
        let host = cpal::default_host();
        let backend = format!("{:?}", host.id());
        let default_in = host.default_input_device().and_then(|d| d.id().ok());
        let default_out = host.default_output_device().and_then(|d| d.id().ok());

        let mut out = Vec::new();
        if let Ok(devices) = host.devices() {
            for dev in devices {
                let Ok(id) = dev.id() else {
                    continue;
                };
                let name = dev
                    .description()
                    .map(|desc| desc.name().to_owned())
                    .unwrap_or_else(|_| "Audio Device".to_owned());
                let is_input = dev.supports_input();
                let is_output = dev.supports_output();
                if !is_input && !is_output {
                    continue;
                }
                let is_default = default_in.as_ref() == Some(&id) || default_out.as_ref() == Some(&id);
                out.push(AudioDeviceInfo {
                    id: id.to_string(),
                    name,
                    is_input,
                    is_output,
                    is_default,
                    backend: backend.clone(),
                });
            }
        }
        out
    }

    pub fn start_streams(
        bridge: Arc<PcmBridge>,
        input_id: Option<&str>,
        output_id: Option<&str>,
    ) -> Result<DesktopAudioSession, String> {
        let host = cpal::default_host();

        let in_dev = input_id
            .filter(|id| !id.is_empty() && *id != "auto")
            .and_then(|wanted| {
                host.input_devices()
                    .ok()?
                    .find(|d| d.id().ok().map(|i| i.to_string()) == Some(wanted.to_owned()))
            })
            .or_else(|| host.default_input_device());

        let out_dev = output_id
            .filter(|id| !id.is_empty() && *id != "auto")
            .and_then(|wanted| {
                host.output_devices()
                    .ok()?
                    .find(|d| d.id().ok().map(|i| i.to_string()) == Some(wanted.to_owned()))
            })
            .or_else(|| host.default_output_device());

        let out_supported = out_dev
            .as_ref()
            .and_then(|d| d.default_output_config().ok());
        let in_supported = in_dev
            .as_ref()
            .and_then(|d| d.default_input_config().ok());

        let sample_rate = out_supported
            .as_ref()
            .map(|c| c.sample_rate())
            .or_else(|| in_supported.as_ref().map(|c| c.sample_rate()))
            .unwrap_or(48_000);

        let output_stream = match (out_dev, out_supported) {
            (Some(dev), Some(sup)) => {
                let channels = usize::from(sup.channels());
                let cfg: StreamConfig = sup.config();
                let b = Arc::clone(&bridge);
                let stream = match sup.sample_format() {
                    SampleFormat::I16 => dev.build_output_stream(
                        cfg,
                        move |data: &mut [i16], _| {
                            let frames = data.len() / channels.max(1);
                            let mut mono = vec![0_i16; frames];
                            b.pop_playback_or_zero(&mut mono);
                            for (i, frame) in data.chunks_mut(channels.max(1)).enumerate() {
                                let s = mono.get(i).copied().unwrap_or(0);
                                for ch in frame.iter_mut() {
                                    *ch = s;
                                }
                            }
                        },
                        |err| log::warn!("cpal output stream error: {err}"),
                        None,
                    ),
                    SampleFormat::F32 => dev.build_output_stream(
                        cfg,
                        move |data: &mut [f32], _| {
                            let frames = data.len() / channels.max(1);
                            let mut mono = vec![0_i16; frames];
                            b.pop_playback_or_zero(&mut mono);
                            for (i, frame) in data.chunks_mut(channels.max(1)).enumerate() {
                                let s = f32::from(mono.get(i).copied().unwrap_or(0)) / 32768.0;
                                for ch in frame.iter_mut() {
                                    *ch = s;
                                }
                            }
                        },
                        |err| log::warn!("cpal output stream error: {err}"),
                        None,
                    ),
                    _ => return Err("Unsupported output sample format".to_owned()),
                }
                .map_err(|e| format!("build output stream: {e}"))?;
                stream.play().map_err(|e| format!("play output stream: {e}"))?;
                Some(stream)
            }
            _ => None,
        };

        let input_stream = match (in_dev, in_supported) {
            (Some(dev), Some(sup)) => {
                let channels = usize::from(sup.channels());
                let mut cfg: StreamConfig = sup.config();
                // Align capture rate with output rate when supported, else cpal default.
                if cfg.sample_rate != sample_rate
                    && let Ok(ranges) = dev.supported_input_configs()
                    && ranges
                        .into_iter()
                        .any(|r| r.min_sample_rate() <= sample_rate && sample_rate <= r.max_sample_rate())
                {
                    cfg.sample_rate = sample_rate;
                }
                let b = Arc::clone(&bridge);
                let stream = match sup.sample_format() {
                    SampleFormat::I16 => dev.build_input_stream(
                        cfg,
                        move |data: &[i16], _| {
                            let mut mono = Vec::with_capacity(data.len() / channels.max(1));
                            for frame in data.chunks(channels.max(1)) {
                                mono.push(frame[0]);
                            }
                            b.push_capture(&mono);
                        },
                        |err| log::warn!("cpal input stream error: {err}"),
                        None,
                    ),
                    SampleFormat::F32 => dev.build_input_stream(
                        cfg,
                        move |data: &[f32], _| {
                            let mut mono = Vec::with_capacity(data.len() / channels.max(1));
                            for frame in data.chunks(channels.max(1)) {
                                let clamped = (frame[0] * 32767.0).clamp(-32768.0, 32767.0) as i16;
                                mono.push(clamped);
                            }
                            b.push_capture(&mono);
                        },
                        |err| log::warn!("cpal input stream error: {err}"),
                        None,
                    ),
                    _ => return Err("Unsupported input sample format".to_owned()),
                }
                .map_err(|e| format!("build input stream: {e}"))?;
                stream.play().map_err(|e| format!("play input stream: {e}"))?;
                Some(stream)
            }
            _ => None,
        };

        Ok(DesktopAudioSession {
            _input_stream: input_stream,
            _output_stream: output_stream,
            sample_rate,
        })
    }
}

#[cfg(target_os = "android")]
mod android {
    use super::*;

    pub struct DesktopAudioSession {
        pub sample_rate: u32,
    }

    pub fn list_devices() -> Vec<AudioDeviceInfo> {
        vec![
            AudioDeviceInfo {
                id: "auto".to_owned(),
                name: "Automatic".to_owned(),
                is_input: true,
                is_output: true,
                is_default: true,
                backend: "AAudio/AudioManager".to_owned(),
            },
            AudioDeviceInfo {
                id: "earpiece".to_owned(),
                name: "Earpiece".to_owned(),
                is_input: false,
                is_output: true,
                is_default: false,
                backend: "AAudio/AudioManager".to_owned(),
            },
            AudioDeviceInfo {
                id: "speaker".to_owned(),
                name: "Speaker".to_owned(),
                is_input: false,
                is_output: true,
                is_default: false,
                backend: "AAudio/AudioManager".to_owned(),
            },
            AudioDeviceInfo {
                id: "bluetooth".to_owned(),
                name: "Bluetooth Headset".to_owned(),
                is_input: true,
                is_output: true,
                is_default: false,
                backend: "AAudio/AudioManager".to_owned(),
            },
        ]
    }

    pub fn start_streams(
        _bridge: Arc<PcmBridge>,
        _input_id: Option<&str>,
        _output_id: Option<&str>,
    ) -> Result<DesktopAudioSession, String> {
        Ok(DesktopAudioSession { sample_rate: 8_000 })
    }
}

#[cfg(not(target_os = "android"))]
pub use desktop::{DesktopAudioSession, list_devices, start_streams};

#[cfg(target_os = "android")]
pub use android::{DesktopAudioSession, list_devices, start_streams};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pcm_bridge_roundtrips_and_pads_underrun() {
        let bridge = PcmBridge::new();
        bridge.push_capture(&[100, -200, 300, -400]);
        let mut out = [0_i16; 4];
        assert!(bridge.pop_capture_exact(&mut out));
        assert_eq!(out, [100, -200, 300, -400]);
        assert!(!bridge.pop_capture_exact(&mut out));

        bridge.push_playback(&[42, 43]);
        let mut play = [9_i16; 4];
        bridge.pop_playback_or_zero(&mut play);
        assert_eq!(play, [42, 43, 0, 0]);
    }

    #[test]
    fn ringback_produces_boop_boop_cadence_and_repeats() {
        for &rate in &[8_000_u32, 48_000_u32] {
            let frame_len = (rate as usize) * 20 / 1_000;
            let mut frame = vec![0_i16; frame_len];
            let at_ms = |ms: u64| (ms * u64::from(rate)) / 1_000;

            fill_ringback_frame(&mut frame, at_ms(100), rate);
            assert!(frame.iter().any(|&s| s.abs() > 1_000), "first burst should be audible at {rate}Hz");

            fill_ringback_frame(&mut frame, at_ms(460), rate);
            assert!(frame.iter().all(|&s| s == 0), "gap between bursts should be silent at {rate}Hz");

            fill_ringback_frame(&mut frame, at_ms(700), rate);
            assert!(frame.iter().any(|&s| s.abs() > 1_000), "second burst should be audible at {rate}Hz");

            fill_ringback_frame(&mut frame, at_ms(1_500), rate);
            assert!(frame.iter().all(|&s| s == 0), "pause between cycles should be silent at {rate}Hz");

            fill_ringback_frame(&mut frame, at_ms(3_100), rate);
            assert!(frame.iter().any(|&s| s.abs() > 1_000), "cycle should repeat at {rate}Hz");
        }
    }
}
