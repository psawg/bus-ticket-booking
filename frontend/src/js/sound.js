let sharedAudioCtx = null;

function getAudioContext() {
    if (typeof window === 'undefined') return null;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return null;
    if (!sharedAudioCtx) {
        sharedAudioCtx = new AudioCtx();
    }
    if (sharedAudioCtx.state === 'suspended') {
        sharedAudioCtx.resume().catch(() => {});
    }
    return sharedAudioCtx;
}

function playTone(frequency, durationSec, startOffsetSec = 0, type = 'sine', volume = 0.14) {
    try {
        const ctx = getAudioContext();
        if (!ctx) return;
        const now = ctx.currentTime + startOffsetSec;
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = type;
        osc.frequency.setValueAtTime(frequency, now);
        gain.gain.setValueAtTime(volume, now);
        gain.gain.exponentialRampToValueAtTime(0.001, now + durationSec);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(now);
        osc.stop(now + durationSec);
    } catch {
        // Trình duyệt không hỗ trợ hoặc chưa tương tác âm thanh — bỏ qua an toàn
    }
}

export function playSuccessBeep() {
    playTone(880, 0.11, 0, 'sine', 0.14);
    playTone(1318.5, 0.16, 0.11, 'sine', 0.14);
}

export function playErrorBeep() {
    playTone(260, 0.18, 0, 'sawtooth', 0.12);
    playTone(210, 0.22, 0.19, 'sawtooth', 0.12);
}
