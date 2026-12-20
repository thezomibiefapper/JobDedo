/* Tiny synthesized UI sounds - no audio files, no network, no cost.
   Sounds are on by default (muteable) and only ever play after an explicit user gesture. */

const KEY = "jobalert_sound_v1";

let ctx: AudioContext | null = null;

export function isSoundOn(): boolean {
  try {
    return localStorage.getItem(KEY) !== "off";
  } catch {
    return true;
  }
}

export function setSoundOn(value: boolean) {
  try {
    localStorage.setItem(KEY, value ? "on" : "off");
  } catch {
    /* ignore */
  }
}

function audio(): AudioContext | null {
  if (typeof window === "undefined") return null;
  const Ctor = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!Ctor) return null;
  if (!ctx) ctx = new Ctor();
  if (ctx.state === "suspended") ctx.resume().catch(() => undefined);
  return ctx;
}

type Tone = {
  freq: number;
  delay: number;
  duration: number;
  gain: number;
  type?: OscillatorType;
  slide?: number;
};

function playTones(tones: Tone[]) {
  if (!isSoundOn()) return;
  const c = audio();
  if (!c) return;
  const now = c.currentTime;
  tones.forEach((t) => {
    const osc = c.createOscillator();
    const gain = c.createGain();
    osc.type = t.type || "sine";
    osc.frequency.setValueAtTime(t.freq, now + t.delay);
    if (t.slide) {
      osc.frequency.exponentialRampToValueAtTime(
        Math.max(40, t.slide),
        now + t.delay + t.duration,
      );
    }
    gain.gain.setValueAtTime(0.0001, now + t.delay);
    gain.gain.exponentialRampToValueAtTime(t.gain, now + t.delay + 0.012);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + t.delay + t.duration);
    osc.connect(gain).connect(c.destination);
    osc.start(now + t.delay);
    osc.stop(now + t.delay + t.duration + 0.02);
  });
}

/** Soft pencil/OMR tap. */
export function playTick() {
  playTones([{ freq: 520, delay: 0, duration: 0.045, gain: 0.035, type: "triangle", slide: 380 }]);
}

/** A two-note "stamp" for a saved item or reminder. */
export function playStamp() {
  playTones([
    { freq: 392, delay: 0, duration: 0.08, gain: 0.04, type: "triangle" },
    { freq: 587, delay: 0.075, duration: 0.14, gain: 0.038, type: "sine" },
  ]);
}

/** A quiet achievement chime for completing the slip / plan. */
export function playChime() {
  playTones([
    { freq: 523.25, delay: 0, duration: 0.12, gain: 0.035, type: "sine" },
    { freq: 659.25, delay: 0.1, duration: 0.14, gain: 0.035, type: "sine" },
    { freq: 783.99, delay: 0.21, duration: 0.24, gain: 0.03, type: "sine" },
  ]);
}

export function playClick() {
  playTones([{ freq: 240, delay: 0, duration: 0.035, gain: 0.025, type: "square", slide: 190 }]);
}

/** Crisp paper-flip sound for tab navigation and modal transitions. */
export function playPaperFlip() {
  playTones([
    { freq: 340, delay: 0, duration: 0.032, gain: 0.024, type: "triangle", slide: 490 },
  ]);
}
