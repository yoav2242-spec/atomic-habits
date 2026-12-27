import { Check, ChevronLeft, ChevronRight, Pause, Play, SkipForward } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { BackButton, Button, Card, softSpring } from '../components/ui'
import { chime, fanfare, prepareBeeps, tick } from '../lib/beep'
import { useProgress } from '../lib/progress'
import { buzz } from '../lib/prefs'
import { toggleDone } from '../lib/repo'
import { resolveSession } from '../lib/routine'
import { isDone } from '../lib/streaks'

// The guided session: one step at a time, with a demo, how to do it, and a timer that beeps.

const WORDS = {
  en: {
    start: 'Start', pick: 'Choose a session', minutes: 'min', done: 'Done', skip: 'Skip', back: 'Previous', pause: 'Pause', resume: 'Resume',
    how: 'How', mistake: 'Avoid', feel: 'You feel it in', easier: 'Easier', harder: 'Harder', finished: 'Session complete', ticked: 'Marked as done today',
    finish: 'Finish', step: 'Step', empty: 'This session has no steps.', demo: 'Show where it works', plain: 'Show the demo', seconds: 'sec',
  },
  he: {
    start: 'התחלה', pick: 'בחרו אימון', minutes: 'דק׳', done: 'סיימתי', skip: 'דלג', back: 'הקודם', pause: 'השהיה', resume: 'המשך',
    how: 'איך', mistake: 'לא לעשות', feel: 'איפה מרגישים', easier: 'קל יותר', harder: 'קשה יותר', finished: 'האימון הסתיים', ticked: 'סומן להיום',
    finish: 'סיום', step: 'שלב', empty: 'אין שלבים באימון הזה.', demo: 'הצג את האזור שעובד', plain: 'הצג את ההדגמה', seconds: 'שנ׳',
  },
}

function SessionBody() {
  const { id } = useParams()
  const navigate = useNavigate()
  const progress = useProgress()
  const p = progress?.byId.get(id!)
  const habit = p?.habit
  const routine = habit?.routine
  const lang = habit?.lang ?? routine?.lang ?? 'en'
  const w = WORDS[lang]
  const rtl = lang === 'he'
  const back = rtl ? 'חזרה' : 'Back'
  const today = progress?.today ?? ''

  const [variantId, setVariantId] = useState<string | null>(null)
  const [started, setStarted] = useState(false)
  const session = useMemo(() => (routine && variantId ? resolveSession(routine, variantId, today) : null), [routine, variantId, today])
  const steps = session?.steps ?? []

  const [i, setI] = useState(0)
  const [finished, setFinished] = useState(false)
  const [paused, setPaused] = useState(false)
  const [left, setLeft] = useState(0) // seconds left on a timed step
  const [highlight, setHighlight] = useState(false)
  const deadline = useRef(0)
  const lastBeep = useRef(-1)
  const lock = useRef<{ release(): Promise<void> } | null>(null)

  // With a single session there is nothing to choose.
  useEffect(() => {
    if (routine && routine.variants.length === 1 && !variantId) setVariantId(routine.variants[0].id)
  }, [routine, variantId])

  // Keep the screen on while exercising.
  useEffect(() => {
    if (!started) return
    const nav = navigator as Navigator & { wakeLock?: { request(t: 'screen'): Promise<{ release(): Promise<void> }> } }
    nav.wakeLock?.request('screen').then((l) => { lock.current = l }).catch(() => {})
    return () => { lock.current?.release().catch(() => {}) }
  }, [started])

  const step = steps[i]
  const next = (by = 1) => {
    const n = i + by
    if (n < 0) return
    if (n >= steps.length) {
      setFinished(true)
      fanfare()
      buzz([60, 60, 120])
      return
    }
    setI(n)
  }

  // Each new step: reset the picture, and start the countdown for timed steps.
  useEffect(() => {
    setHighlight(false)
    if (!started || finished || !step) return
    lastBeep.current = -1
    if (step.seconds) {
      deadline.current = Date.now() + step.seconds * 1000
      setLeft(step.seconds)
      setPaused(false)
    }
  }, [i, started, finished, step?.key, session]) // eslint-disable-line react-hooks/exhaustive-deps

  // The countdown runs against a clock time, so it stays right even if the phone throttles the page.
  useEffect(() => {
    if (!started || finished || !step?.seconds || paused) return
    const t = setInterval(() => {
      const remain = Math.max(0, Math.ceil((deadline.current - Date.now()) / 1000))
      setLeft(remain)
      if (remain <= 3 && remain > 0 && remain !== lastBeep.current) {
        lastBeep.current = remain
        tick()
        buzz(15)
      }
      if (remain === 0) {
        clearInterval(t)
        chime()
        buzz([40, 50, 40])
        setTimeout(() => next(1), 450)
      }
    }, 200)
    return () => clearInterval(t)
  }, [started, finished, step, paused, i]) // eslint-disable-line react-hooks/exhaustive-deps

  const pause = () => {
    deadline.current = Date.now() + left * 1000
    setPaused(true)
  }
  const resume = () => {
    deadline.current = Date.now() + left * 1000
    setPaused(false)
  }

  // At the end, tick the habit off for today (once).
  useEffect(() => {
    if (!finished || !habit) return
    ;(async () => {
      const done = progress?.byId.get(habit.id)?.checkins.find((c) => c.date === today)
      if (!isDone(habit, done)) await toggleDone(habit, today, 'full')
    })()
  }, [finished]) // eslint-disable-line react-hooks/exhaustive-deps

  if (!progress || !p || !habit) return null
  if (!routine) return <div><BackButton /><p className="mt-6 font-bold text-muted">No guided session here yet.</p></div>

  const dir = rtl ? 'rtl' : 'auto'

  // 1. Choose a session (when there are several) and start. The tap also lets the phone play sounds.
  if (!started) {
    const chosen = routine.variants.find((v) => v.id === variantId)
    return (
      <div dir={dir}>
        <BackButton rtl={rtl} label={back} />
        <h1 className="mb-1 mt-3 text-[26px] font-black leading-tight" dir="auto">{habit.name}</h1>
        {routine.variants.length > 1 && <p className="mb-4 text-[16px] font-bold text-muted">{w.pick}</p>}
        <div className="mb-5 space-y-2.5">
          {routine.variants.map((v) => {
            const s = resolveSession(routine, v.id, today)
            const on = v.id === variantId
            return (
              <button key={v.id} onClick={() => setVariantId(v.id)} aria-pressed={on} dir="auto"
                className={`flex min-h-16 w-full items-center justify-between rounded-[22px] px-5 text-start ${on ? 'puffy' : 'clay-sm'}`}
                style={on ? { background: `color-mix(in srgb, ${habit.color} 60%, var(--card))` } : undefined}>
                <span className="text-[18px] font-extrabold">{v.title}</span>
                <span className="text-[15px] font-bold text-muted tabular-nums">{s ? `${s.minutes} ${w.minutes}` : ''}</span>
              </button>
            )
          })}
        </div>
        <Button className="w-full" disabled={!chosen || !session?.steps.length}
          onClick={() => { prepareBeeps(); setStarted(true) }}>
          <Play size={20} strokeWidth={2.6} aria-hidden />{w.start}
        </Button>
        {chosen && session && session.steps.length === 0 && <p className="mt-3 text-center font-bold text-muted">{w.empty}</p>}
      </div>
    )
  }

  // 3. Done.
  if (finished) {
    return (
      <div className="flex min-h-[70dvh] flex-col items-center justify-center text-center">
        <motion.span initial={{ scale: 0.5, opacity: 0 }} animate={{ scale: 1, opacity: 1 }} transition={softSpring}
          className="puffy mb-6 flex h-24 w-24 items-center justify-center rounded-full" style={{ background: habit.color }}>
          <Check size={46} strokeWidth={3.2} className="text-on-pastel" aria-hidden />
        </motion.span>
        <h1 className="text-[28px] font-black" dir="auto">{w.finished}</h1>
        <p className="mt-2 text-[17px] font-bold text-muted" dir="auto">{w.ticked}</p>
        <Button className="mt-8 w-full max-w-xs" onClick={() => navigate(-1)}>{w.finish}</Button>
      </div>
    )
  }

  // 2. The steps.
  const ex = step.ex
  const timed = !!step.seconds
  const shownLeft = Math.max(0, left)
  const pctLeft = timed ? Math.max(0, Math.min(1, shownLeft / (step.seconds ?? 1))) : 0
  const R = 52
  const C = 2 * Math.PI * R
  const hasHighlight = !!ex.highlight
  const details: [string, string | undefined][] = [
    [w.how, ex.cue],
    [w.feel, ex.feel],
    [w.mistake, ex.mistake],
    [w.easier, ex.easier],
    [w.harder, ex.harder],
  ]

  return (
    <div dir={dir}>
      <div className="mb-3 flex items-center justify-between">
        <BackButton rtl={rtl} label={back} onClick={() => navigate(-1)} />
        <span className="text-[15px] font-bold tabular-nums text-muted"><bdi>{i + 1} / {steps.length}</bdi> · <bdi>{session!.minutes} {w.minutes}</bdi></span>
      </div>

      <div className="clay-in mb-5 h-2.5 overflow-hidden rounded-full p-[2px]" dir={rtl ? 'rtl' : 'ltr'}>
        <motion.div className="h-full rounded-full" initial={false} animate={{ width: `${((i + (timed ? 1 - pctLeft : 0)) / steps.length) * 100}%` }} transition={softSpring} style={{ background: habit.color }} />
      </div>

      <AnimatePresence mode="wait">
        <motion.div key={i} initial={{ opacity: 0, x: rtl ? -24 : 24 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: rtl ? 24 : -24 }} transition={{ duration: 0.18 }}>
          {step.tag && <p className="mb-1 text-[15px] font-extrabold text-muted">{step.tag}</p>}
          <h1 className="mb-3 text-[26px] font-black leading-tight" dir="auto">{ex.name}</h1>

          {(ex.video || ex.still) && (
            <Card className="mb-4 overflow-hidden !p-2" style={{ background: `color-mix(in srgb, ${habit.color} 22%, var(--card))` }}>
              {hasHighlight && highlight ? (
                <img src={ex.highlight} alt={w.demo} className="mx-auto max-h-[30dvh] w-full rounded-[18px] object-contain" />
              ) : ex.video ? (
                <video key={step.key} src={ex.video} muted loop playsInline autoPlay aria-label={ex.name} className="mx-auto max-h-[30dvh] w-full rounded-[18px] object-contain" />
              ) : (
                <img src={ex.still} alt={ex.name} className="mx-auto max-h-[30dvh] w-full rounded-[18px] object-contain" />
              )}
              {hasHighlight && (
                <button onClick={() => setHighlight((x) => !x)} className="mt-2 w-full rounded-full py-2 text-[14px] font-extrabold text-muted">
                  {highlight ? w.plain : w.demo}
                </button>
              )}
            </Card>
          )}

          {timed ? (
            <div className="mb-4 flex flex-col items-center" dir="ltr">
              <div className="relative h-44 w-44">
                <svg viewBox="0 0 120 120" className="h-full w-full -rotate-90" aria-hidden>
                  <circle cx="60" cy="60" r={R} fill="none" stroke="var(--line)" strokeWidth="9" />
                  <circle cx="60" cy="60" r={R} fill="none" stroke={habit.color} strokeWidth="9" strokeLinecap="round"
                    strokeDasharray={C} strokeDashoffset={C * (1 - pctLeft)} style={{ transition: 'stroke-dashoffset 0.25s linear' }} />
                </svg>
                <div className="absolute inset-0 flex flex-col items-center justify-center">
                  <span className="text-[44px] font-black tabular-nums leading-none" role="timer" aria-live="off">{shownLeft}</span>
                  <span className="text-[14px] font-bold text-muted">{w.seconds}</span>
                </div>
              </div>
              <button onClick={paused ? resume : pause} className="clay-sm bouncy mt-3 inline-flex min-h-12 items-center gap-2 rounded-full px-5 text-[16px] font-extrabold">
                {paused ? <Play size={18} aria-hidden /> : <Pause size={18} aria-hidden />}{paused ? w.resume : w.pause}
              </button>
            </div>
          ) : (
            step.dose && (
              <p className="mb-4 text-center text-[34px] font-black leading-tight" dir="auto">{step.dose}</p>
            )
          )}

          <div className="mb-5 space-y-2.5">
            {details.filter(([, t]) => t).map(([k, t]) => (
              <p key={k} className="text-[16px] font-semibold leading-snug" dir="auto"><b className="font-black text-muted">{k}: </b>{t}</p>
            ))}
          </div>
        </motion.div>
      </AnimatePresence>

      <div className="sticky bottom-3 flex items-center gap-2" dir={rtl ? 'rtl' : 'ltr'}>
        <button onClick={() => next(-1)} disabled={i === 0} aria-label={w.back} className="clay-sm bouncy flex h-14 w-14 shrink-0 items-center justify-center rounded-full disabled:opacity-30">
          {rtl ? <ChevronRight size={24} aria-hidden /> : <ChevronLeft size={24} aria-hidden />}
        </button>
        {timed ? (
          <Button variant="secondary" className="flex-1" onClick={() => next(1)}><SkipForward size={18} aria-hidden className={rtl ? '-scale-x-100' : undefined} />{w.skip}</Button>
        ) : (
          <Button className="flex-1" onClick={() => { chime(); buzz(20); next(1) }}><Check size={20} strokeWidth={2.8} aria-hidden />{i === steps.length - 1 ? w.finish : w.done}</Button>
        )}
        <button onClick={() => next(1)} aria-label={w.skip} className="clay-sm bouncy flex h-14 w-14 shrink-0 items-center justify-center rounded-full">
          {rtl ? <ChevronLeft size={24} aria-hidden /> : <ChevronRight size={24} aria-hidden />}
        </button>
      </div>
    </div>
  )
}

/** The session covers the whole screen, so the tab bar never sits on top of its buttons. */
export default function Session() {
  return (
    <div className="fixed inset-0 z-[45] overflow-y-auto bg-bg">
      <div className="mx-auto max-w-md px-5 pb-6 pt-[max(1rem,env(safe-area-inset-top))]">
        <SessionBody />
      </div>
    </div>
  )
}
