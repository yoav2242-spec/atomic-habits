// Short beeps for a timer. A phone only allows sound after a tap, so the sound is made ready
// by the "Start" button of the session, and every beep after that just plays.

let ctx: AudioContext | null = null

export function prepareBeeps() {
  try {
    const AC = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
    if (!AC) return
    ctx ??= new AC()
    if (ctx.state === 'suspended') void ctx.resume()
  } catch {
    // No sound available: the timer still works.
  }
}

/** One soft tone. */
function tone(freq: number, ms: number, when = 0, volume = 0.22) {
  if (!ctx) return
  try {
    const t = ctx.currentTime + when
    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.type = 'sine'
    osc.frequency.value = freq
    gain.gain.setValueAtTime(0.0001, t)
    gain.gain.exponentialRampToValueAtTime(volume, t + 0.02)
    gain.gain.exponentialRampToValueAtTime(0.0001, t + ms / 1000)
    osc.connect(gain).connect(ctx.destination)
    osc.start(t)
    osc.stop(t + ms / 1000 + 0.05)
  } catch {
    // Ignore: sound is a nicety.
  }
}

/** The last seconds of a countdown. */
export const tick = () => tone(880, 110)
/** A step is over. */
export const chime = () => {
  tone(660, 160)
  tone(990, 320, 0.18)
}
/** The whole session is done. */
export const fanfare = () => {
  tone(523, 160)
  tone(659, 160, 0.17)
  tone(784, 360, 0.34)
}
