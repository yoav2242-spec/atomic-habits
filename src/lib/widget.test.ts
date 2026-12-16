import 'fake-indexeddb/auto'
import { beforeEach, describe, expect, it } from 'vitest'
import { db } from './db'
import { getCheckin } from './repo'
import { applyChanges, buildItems } from './widget'
import type { Checkin, Habit } from './types'

const habit = (o: Partial<Habit>): Habit =>
  ({
    id: 'h', name: 'H', type: 'build', color: '#7fb69b', schedule: { kind: 'daily' }, target_count: 1, unit: '', step: 1,
    archived: false, deleted: false, sort_order: 0, created_at: '2026-12-01T08:00:00', level: 1, level_history: [],
    ...o,
  }) as Habit
const checkin = (h: string, date: string, count: number): Checkin =>
  ({ id: `${h}_${date}`, habit_id: h, date, count, kind: 'full', note: '', updated_at: '', deleted: false }) as Checkin

describe('widget list', () => {
  const today = '2026-12-16' // a Wednesday
  it('leaves out break habits, archived ones and days off', () => {
    const items = buildItems(
      [
        habit({ id: 'a', sort_order: 1 }),
        habit({ id: 'b', type: 'break' }),
        habit({ id: 'c', archived: true }),
        habit({ id: 'd', schedule: { kind: 'weekdays', days: [1] } }),
      ],
      [],
      today,
    )
    expect(items.map((i) => i.id)).toEqual(['a'])
  })
  it('knows amounts, steps and what is done', () => {
    const water = habit({ id: 'w', unit: 'ml', step: 800, target_count: 2400 })
    const [item] = buildItems([water], [checkin('w', today, 1600)], today)
    expect(item).toMatchObject({ done: false, count: 1600, step: 800, target: 2400, unit: 'ml' })
    const [full] = buildItems([water], [checkin('w', today, 2400)], today)
    expect(full.done).toBe(true)
  })
  it('weekly habits show the week count', () => {
    const run = habit({ id: 'r', schedule: { kind: 'weekly', times: 3 } })
    const [item] = buildItems([run], [checkin('r', '2026-12-14', 1), checkin('r', '2026-12-15', 1)], today)
    expect(item).toMatchObject({ weekly: true, weekDone: 2, weekTimes: 3, done: false })
  })
})

describe('changes from the widget', () => {
  const date = '2026-12-16'
  const water = habit({ id: 'w', unit: 'ml', step: 800, target_count: 2400 })
  const read = habit({ id: 'r' })
  beforeEach(async () => {
    await Promise.all([db.habits.clear(), db.checkins.clear()])
    await db.habits.bulkPut([water, read])
  })

  it('saves a tick', async () => {
    await applyChanges([{ id: 'r', date, base: 0, count: 1 }])
    expect(await getCheckin(read, date)).toMatchObject({ kind: 'full', count: 1 })
  })
  it('takes back a tick made in the app', async () => {
    await db.checkins.put(checkin('r', date, 1))
    await applyChanges([{ id: 'r', date, base: 1, count: 0 }])
    expect(await getCheckin(read, date)).toBeUndefined()
  })
  it('keeps the note when a tick is taken back', async () => {
    await db.checkins.put({ ...checkin('r', date, 1), note: 'ספר טוב' })
    await applyChanges([{ id: 'r', date, base: 1, count: 0 }])
    const c = await getCheckin(read, date)
    expect(c).toMatchObject({ count: 0, note: 'ספר טוב' })
    expect(buildItems([read], [c!], date)[0].done).toBe(false)
  })
  it('takes back a two-minute day', async () => {
    await db.checkins.put({ ...checkin('r', date, 0), kind: 'two_min' })
    await applyChanges([{ id: 'r', date, base: 0, count: 0 }])
    expect(await getCheckin(read, date)).toBeUndefined()
  })
  it('water goes back one bottle, not to zero', async () => {
    await db.checkins.put(checkin('w', date, 2400))
    await applyChanges([{ id: 'w', date, base: 2400, count: 1600 }])
    expect(await getCheckin(water, date)).toMatchObject({ count: 1600 })
  })
  it('keeps water logged in the app after the widget last looked', async () => {
    await db.checkins.put(checkin('w', date, 1600))
    await applyChanges([{ id: 'w', date, base: 800, count: 1600 }])
    expect(await getCheckin(water, date)).toMatchObject({ count: 2400 })
  })
  it('ignores habits that are gone', async () => {
    await applyChanges([{ id: 'nope', date, base: 0, count: 1 }])
    expect(await db.checkins.count()).toBe(0)
  })
})
