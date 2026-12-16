import { liveQuery } from 'dexie'
import { db } from './db'
import { todayKey, weekday } from './dates'
import { AtomicNative, isNativeApp } from './native'
import { isAmount, stepOf } from './amounts'
import { getCheckin, increment, toggleDone } from './repo'
import { habitStats, isDone, isScheduled } from './streaks'
import type { Checkin, Habit } from './types'
import { inSandbox } from './workspace'

// The home-screen widget (Android app only). The widget lives outside the website, so the two pass notes:
//  - the website leaves today's list for the widget (a "snapshot"),
//  - a tap on the widget is saved as a note ("tap") which the website applies the next time it is open.

export interface WidgetItem {
  id: string
  name: string
  color: string
  done: boolean
  /** Amount so far (ml, pages…) or times so far. */
  count: number
  target: number
  /** What one tap adds. */
  step: number
  unit: string
  /** 'Weekly' habits show "2/3" for the week and a streak. */
  weekly: boolean
  weekDone: number
  weekTimes: number
  streak: number
  /** Weekdays it is on (0 = Sunday); empty = every day. Lets the widget start a new day by itself. */
  days: number[]
}

export interface WidgetSnapshot {
  date: string
  items: WidgetItem[]
}

export function buildItems(habits: Habit[], checkins: Checkin[], today: string): WidgetItem[] {
  const byHabit = new Map<string, Checkin[]>()
  for (const c of checkins) {
    if (c.deleted) continue
    const list = byHabit.get(c.habit_id)
    if (list) list.push(c)
    else byHabit.set(c.habit_id, [c])
  }
  return habits
    .filter((h) => !h.deleted && !h.archived && h.type === 'build' && isScheduled(h, today))
    .sort((a, b) => a.sort_order - b.sort_order)
    .map((h) => {
      const list = byHabit.get(h.id) ?? []
      const c = list.find((x) => x.date === today)
      const stats = habitStats(h, list, today)
      const weekly = h.schedule.kind === 'weekly'
      const times = h.schedule.kind === 'weekly' ? Math.max(1, h.schedule.times) : 0
      // Like the Today page: a weekly habit that already reached its goal this week counts as done.
      const done = isDone(h, c) || (weekly && stats.weekDone >= times)
      return {
        id: h.id,
        name: h.name,
        color: h.color,
        done,
        count: c && c.kind !== 'slip' ? c.count : 0,
        target: Math.max(1, h.target_count),
        step: isAmount(h) ? stepOf(h) : 1,
        unit: h.unit,
        weekly,
        weekDone: stats.weekDone,
        weekTimes: times,
        streak: stats.current,
        days: h.schedule.kind === 'weekdays' ? h.schedule.days : [],
      }
    })
}

async function applyTaps(): Promise<boolean> {
  const { taps } = await AtomicNative.takeWidgetTaps()
  let changed = false
  for (const t of taps) {
    const h = await db.habits.get(t.id)
    if (!h || h.deleted || h.type !== 'build') continue
    const existing = await getCheckin(h, t.date)
    if (isDone(h, existing)) continue // never undo from the widget
    if (isAmount(h) || h.target_count > 1) await increment(h, t.date, isAmount(h) ? stepOf(h) : 1)
    else await toggleDone(h, t.date, 'full')
    changed = true
  }
  return changed
}

let running: Promise<void> = Promise.resolve()

/** Take the widget's taps into the app, then leave the widget today's fresh list. */
export function syncWidget(): Promise<void> {
  if (!isNativeApp() || inSandbox) return Promise.resolve()
  running = running
    .then(async () => {
      await applyTaps()
      const today = todayKey()
      const [habits, checkins] = await Promise.all([db.habits.toArray(), db.checkins.toArray()])
      const snapshot: WidgetSnapshot = { date: today, items: buildItems(habits, checkins, today) }
      await AtomicNative.setWidgetData({ json: JSON.stringify({ ...snapshot, weekday: weekday(today) }) })
    })
    .catch(() => {})
  return running
}

/** Keeps the widget in step: when the app opens, comes back to the front, and whenever data changes. */
export function startWidgetSync() {
  if (!isNativeApp() || inSandbox) return () => {}
  let timer: ReturnType<typeof setTimeout> | undefined
  const soon = () => {
    clearTimeout(timer)
    timer = setTimeout(syncWidget, 400)
  }
  // Re-runs whenever a habit or check-in changes; only reacts when what the widget shows is different.
  const sub = liveQuery(async () => {
    const today = todayKey()
    const [habits, checkins] = await Promise.all([db.habits.toArray(), db.checkins.toArray()])
    return today + JSON.stringify(buildItems(habits, checkins, today))
  }).subscribe({ next: soon, error: () => {} })
  const onVisible = () => document.visibilityState === 'visible' && syncWidget()
  document.addEventListener('visibilitychange', onVisible)
  syncWidget()
  return () => {
    clearTimeout(timer)
    sub.unsubscribe()
    document.removeEventListener('visibilitychange', onVisible)
  }
}
