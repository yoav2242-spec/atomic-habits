import { liveQuery } from 'dexie'
import { todayKey, weekStart } from './dates'
import { db } from './db'
import { AtomicNative, isNativeApp } from './native'
import { computeProgress } from './progress'
import { setDay } from './repo'
import { isDone } from './streaks'
import type { Checkin } from './types'
import { clockNow, inSandbox } from './workspace'

// The home screen widget (Android app only). The widget can't read this page's database, so:
// - every change here sends the widget a fresh list of today's build habits (updateWidget), and
// - ticks made on the widget wait in the app until this page picks them up (takeWidgetTaps) and
//   saves them like a normal tap. Each tap is the day's new total, so applying one twice is harmless.

export interface WidgetTap {
  key: string // `${habit_id}_${date}`
  habit_id: string
  date: string
  count: number // the day's new total (0 = not done)
}

async function applyTaps(): Promise<WidgetTap[]> {
  const { taps } = await AtomicNative.takeWidgetTaps()
  const applied: WidgetTap[] = []
  for (const t of taps ?? []) {
    const h = await db.habits.get(t.habit_id)
    if (h && !h.deleted) await setDay(h, t.date, t.count > 0 ? 'done' : 'none', t.count)
    applied.push(t)
  }
  return applied
}

async function snapshot() {
  const today = todayKey()
  const habits = (await db.habits.toArray()).filter((h) => !h.deleted && !h.archived && h.type === 'build')
  habits.sort((a, b) => a.sort_order - b.sort_order)
  const byHabit = new Map<string, Checkin[]>()
  for (const c of await db.checkins.toArray()) {
    if (c.deleted) continue
    const list = byHabit.get(c.habit_id)
    if (list) list.push(c)
    else byHabit.set(c.habit_id, [c])
  }
  const progress = computeProgress(habits, byHabit, [], today)
  return {
    today,
    week_start: weekStart(today),
    habits: progress.habits.map(({ habit: h, checkins, stats }) => {
      const c = checkins.find((x) => x.date === today)
      return {
        id: h.id,
        name: h.name,
        emoji: h.emoji,
        color: h.color,
        kind: h.schedule.kind,
        days: h.schedule.kind === 'weekdays' ? h.schedule.days : [],
        times: h.schedule.kind === 'weekly' ? h.schedule.times : 0,
        target: Math.max(1, h.target_count),
        step: Math.max(1, h.step || 1),
        unit: h.unit,
        count: c && c.kind === 'full' ? c.count : 0,
        done: isDone(h, c),
        week_done: stats.weekDone,
        streak: stats.current,
        streak_unit: stats.unit,
      }
    }),
  }
}

let started = false

/** Keeps the widget in step with the app. Does nothing outside the Android app or in the test workspace. */
export function startWidgetSync() {
  if (started || !isNativeApp() || inSandbox) return
  started = true
  let busy = Promise.resolve()
  let timer: ReturnType<typeof setTimeout> | undefined

  // Run one step at a time so taps and pushes never interleave.
  const queue = (job: () => Promise<void>) => {
    busy = busy.then(job).catch((e) => console.warn('widget sync', e))
    return busy
  }

  const push = (ack: WidgetTap[] = []) =>
    queue(async () => {
      await AtomicNative.updateWidget({ data: JSON.stringify(await snapshot()), ack: JSON.stringify(ack) })
    })

  const pull = () =>
    queue(async () => {
      const applied = await applyTaps()
      if (applied.length) await push(applied)
    })

  // Any change to habits or check-ins: send a fresh list (gathered over a moment of quick taps).
  liveQuery(async () => [await db.habits.count(), await db.checkins.toArray()]).subscribe({
    next: () => {
      clearTimeout(timer)
      timer = setTimeout(() => push(), 400)
    },
  })

  // Ticks from the widget: when the app opens, comes back to the front, or is told by the widget.
  pull()
  document.addEventListener('visibilitychange', () => document.visibilityState === 'visible' && pull())
  AtomicNative.addListener('widgetTap', () => pull()).catch(() => {})
  // A new day: send the list again just after midnight (clockNow honours the test workspace).
  setInterval(() => {
    const d = clockNow()
    if (d.getHours() === 0 && d.getMinutes() < 2) push()
  }, 60_000)
}
