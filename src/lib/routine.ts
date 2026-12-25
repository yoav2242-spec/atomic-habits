import { diffDays, weekday, addDays, type DateKey } from './dates'
import type { ContentItem, Habit, Routine, RoutineExercise, RoutineVariant, WeekContent } from './types'

// Guided sessions and changing content. Both are plain data stored on a habit, so the app itself
// contains no particular workout or reading list: whatever is on the phone is what shows.

/** One step of a session, ready to play. */
export interface PlayStep {
  key: string
  tag: string
  ex: RoutineExercise
  /** Text dose, when it is counted in repetitions. */
  dose?: string
  /** Seconds, when it is a timed hold or rest. */
  seconds?: number
}

export interface ResolvedSession {
  variant: RoutineVariant
  minutes: number
  stageIndex: number
  steps: PlayStep[]
}

/** The stage with the latest start date that has already passed (the first one before any has). */
export function stageFor(variant: RoutineVariant, today: DateKey): number {
  let index = 0
  variant.stages.forEach((s, i) => {
    if (s.start <= today) index = i
  })
  return index
}

/** One exercise out of a list per day, counting from `from`, wrapping around. */
export function rotate<T>(list: T[], from: DateKey, today: DateKey): T {
  const n = list.length
  return list[(((diffDays(from, today) % n) + n) % n)]
}

export function resolveSession(routine: Routine, variantId: string | undefined, today: DateKey): ResolvedSession | null {
  const variant = routine.variants.find((v) => v.id === variantId) ?? routine.variants[0]
  if (!variant || variant.stages.length === 0) return null
  const stageIndex = stageFor(variant, today)
  const stage = variant.stages[stageIndex]
  const steps: PlayStep[] = []
  for (const s of stage.steps) {
    const key = Array.isArray(s.k) ? rotate(s.k, s.from ?? today, today) : s.k
    const ex = routine.library[key]
    if (!ex) continue
    steps.push({ key, tag: s.tag ?? '', ex, dose: s.dose ?? ex.dose, seconds: s.seconds ?? ex.seconds })
  }
  return { variant, minutes: stage.minutes, stageIndex, steps }
}

/** The Sunday that starts the week containing `k`. */
export const sundayOf = (k: DateKey) => addDays(k, -weekday(k))

/** This week's content: the entry with the latest start that is not after today. */
export function weekContent(h: Pick<Habit, 'weeks'>, today: DateKey): WeekContent | null {
  const list = (h.weeks ?? []).filter((w) => w.starts <= today).sort((a, b) => a.starts.localeCompare(b.starts))
  const w = list[list.length - 1]
  // Content stays for the week it starts, plus one more week if the next one is not written yet.
  return w && diffDays(w.starts, today) < 14 ? w : null
}

/** Today's item from a repeating list. */
export function dailyContent(h: Pick<Habit, 'daily' | 'daily_from'>, today: DateKey): ContentItem | null {
  const list = h.daily ?? []
  if (list.length === 0) return null
  return rotate(list, h.daily_from ?? today, today)
}

/** Only web links open from the app. */
export const safeUrl = (u?: string) => (u && /^https?:\/\//i.test(u) ? u : undefined)
