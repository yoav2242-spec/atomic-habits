import { describe, expect, it } from 'vitest'
import { dailyContent, resolveSession, rotate, safeUrl, stageFor, sundayOf, weekContent } from './routine'
import type { Routine } from './types'

const routine: Routine = {
  library: {
    a: { name: 'A', dose: '×10' },
    b: { name: 'B', seconds: 30 },
    c: { name: 'C' },
    rest: { name: 'Rest', seconds: 60 },
  },
  variants: [
    {
      id: 'main',
      title: 'Main',
      stages: [
        { start: '2026-12-27', minutes: 20, steps: [{ k: 'a', tag: 'set 1' }, { k: 'rest' }, { k: 'a', tag: 'set 2' }] },
        { start: '2027-01-10', minutes: 30, steps: [{ k: 'a' }, { k: 'b' }, { k: 'missing' }] },
      ],
    },
    { id: 'short', title: 'Short', stages: [{ start: '2026-01-01', minutes: 5, steps: [{ k: ['a', 'b', 'c'], from: '2026-12-30' }] }] },
  ],
}

describe('stages', () => {
  const v = routine.variants[0]
  it('uses the first stage before the plan starts and the latest one that has begun', () => {
    expect(stageFor(v, '2026-12-01')).toBe(0)
    expect(stageFor(v, '2026-12-27')).toBe(0)
    expect(stageFor(v, '2027-01-09')).toBe(0)
    expect(stageFor(v, '2027-01-10')).toBe(1)
    expect(stageFor(v, '2027-03-01')).toBe(1)
  })
})

describe('resolving a session', () => {
  it('builds the steps of the current stage, with doses and seconds from the library', () => {
    const s = resolveSession(routine, 'main', '2026-12-28')!
    expect(s.minutes).toBe(20)
    expect(s.steps.map((x) => [x.key, x.tag, x.dose, x.seconds])).toEqual([
      ['a', 'set 1', '×10', undefined],
      ['rest', '', undefined, 60],
      ['a', 'set 2', '×10', undefined],
    ])
  })
  it('skips steps whose exercise is missing, and asks for the first variant by default', () => {
    const s = resolveSession(routine, undefined, '2027-01-12')!
    expect(s.variant.id).toBe('main')
    expect(s.steps.map((x) => x.key)).toEqual(['a', 'b'])
  })
  it('takes turns through a list, one exercise per day', () => {
    const day = (d: string) => resolveSession(routine, 'short', d)!.steps[0].key
    expect(day('2026-12-30')).toBe('a')
    expect(day('2026-12-31')).toBe('b')
    expect(day('2027-01-01')).toBe('c')
    expect(day('2027-01-02')).toBe('a')
    expect(day('2026-12-29')).toBe('c') // before the start still wraps sensibly
  })
  it('gives nothing for a routine with no variants', () => {
    expect(resolveSession({ library: {}, variants: [] }, undefined, '2026-12-28')).toBeNull()
  })
  it('rotate wraps in both directions', () => {
    expect(rotate(['x', 'y'], '2026-12-30', '2026-12-30')).toBe('x')
    expect(rotate(['x', 'y'], '2026-12-30', '2026-12-31')).toBe('y')
    expect(rotate(['x', 'y'], '2026-12-30', '2026-12-29')).toBe('y')
  })
})

describe('changing content', () => {
  const weeks = [
    { starts: '2027-01-03', items: [{ title: 'two' }] },
    { starts: '2026-12-27', items: [{ title: 'one' }] },
  ]
  it('shows the week that has started, even for a list in any order', () => {
    expect(weekContent({ weeks }, '2026-12-27')?.items[0].title).toBe('one')
    expect(weekContent({ weeks }, '2027-01-02')?.items[0].title).toBe('one')
    expect(weekContent({ weeks }, '2027-01-03')?.items[0].title).toBe('two')
  })
  it('shows nothing before the first week, or long after the last', () => {
    expect(weekContent({ weeks }, '2026-12-20')).toBeNull()
    expect(weekContent({ weeks }, '2027-02-20')).toBeNull()
    expect(weekContent({}, '2027-01-02')).toBeNull()
  })
  it('keeps the last week up for one more week when the next is not written yet', () => {
    expect(weekContent({ weeks }, '2027-01-12')?.items[0].title).toBe('two')
    expect(weekContent({ weeks }, '2027-01-17')).toBeNull()
  })
  it('finds the Sunday a week starts on', () => {
    expect(sundayOf('2026-12-30')).toBe('2026-12-27')
    expect(sundayOf('2026-12-27')).toBe('2026-12-27')
  })
  it('gives one daily item per day and repeats the list', () => {
    const h = { daily: [{ title: '1' }, { title: '2' }, { title: '3' }], daily_from: '2026-12-27' }
    expect(dailyContent(h, '2026-12-27')?.title).toBe('1')
    expect(dailyContent(h, '2026-12-29')?.title).toBe('3')
    expect(dailyContent(h, '2026-12-30')?.title).toBe('1')
    expect(dailyContent({}, '2026-12-30')).toBeNull()
  })
  it('only allows web links', () => {
    expect(safeUrl('https://example.com/a')).toBe('https://example.com/a')
    expect(safeUrl('javascript:alert(1)')).toBeUndefined()
    expect(safeUrl(undefined)).toBeUndefined()
  })
})
