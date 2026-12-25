import { ExternalLink, Play } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { buttonClass, Card } from './ui'
import { dailyContent, resolveSession, safeUrl, weekContent } from '../lib/routine'
import type { ContentItem, Habit } from '../lib/types'

// What a habit page shows besides its history: a guided session to start, this week's
// things to read or think about, and today's item from a repeating list.

function Item({ item, color }: { item: ContentItem; color: string }) {
  const [shown, setShown] = useState(false)
  const url = safeUrl(item.url)
  return (
    <div className="rounded-[18px] p-3.5" style={{ background: `color-mix(in srgb, ${color} 14%, var(--card))` }} dir="auto">
      {item.title && <p className="text-[17px] font-extrabold leading-snug">{item.title}</p>}
      {item.source && <p className="text-[14px] font-bold text-muted">{item.source}</p>}
      {item.lines?.map((l, i) => <p key={i} className="mt-1 text-[16px] font-semibold leading-snug">{l}</p>)}
      {url && (
        <a href={url} target="_blank" rel="noreferrer noopener" className="mt-2 inline-flex min-h-11 items-center gap-1.5 text-[15px] font-extrabold text-sage-deep">
          <ExternalLink size={16} aria-hidden />{new URL(url).hostname.replace(/^www\./, '')}
        </a>
      )}
      {item.answer && item.answer.length > 0 && (
        shown ? (
          <div className="mt-2 border-t border-line pt-2">{item.answer.map((l, i) => <p key={i} className="text-[16px] font-semibold leading-snug">{l}</p>)}</div>
        ) : (
          <button onClick={() => setShown(true)} className="mt-2 min-h-11 text-[15px] font-extrabold text-sage-deep">Show the answer</button>
        )
      )}
    </div>
  )
}

export function HabitContent({ habit, today }: { habit: Habit; today: string }) {
  const week = weekContent(habit, today)
  const daily = dailyContent(habit, today)
  const session = habit.routine ? resolveSession(habit.routine, undefined, today) : null
  if (!week && !daily && !session) return null
  return (
    <>
      {habit.routine && session && (
        <Link to={`/habits/${habit.id}/session`} className={`${buttonClass('primary')} mb-4 w-full`} style={{ background: habit.color }}>
          <Play size={20} strokeWidth={2.6} aria-hidden />{habit.routine.lang === 'he' ? 'התחלת אימון' : 'Start the guided session'}
        </Link>
      )}
      {daily && (
        <Card className="mb-4 space-y-2.5">
          <h2 className="text-[18px] font-black">Today</h2>
          <Item item={daily} color={habit.color} />
        </Card>
      )}
      {week && (
        <Card className="mb-4 space-y-2.5">
          <h2 className="text-[18px] font-black">This week</h2>
          {week.items.map((it, i) => <Item key={i} item={it} color={habit.color} />)}
        </Card>
      )}
    </>
  )
}
