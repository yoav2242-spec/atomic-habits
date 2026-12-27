import { ExternalLink, Play } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { buttonClass, Card } from './ui'
import { AtomicNative, isNativeApp } from '../lib/native'
import { formatDay } from '../lib/dates'
import { dailyContent, resolveSession, safeUrl, weekContent } from '../lib/routine'
import type { ContentItem, Habit } from '../lib/types'

// What a habit page shows besides its history: a guided session to start, today's item from a
// repeating list, this week's things to read or think about, and a shelf of more to read.

const WORDS = {
  en: { start: 'Start the guided session', today: 'Today', week: 'This week', more: 'More to read', answer: 'Show the answer', save: 'Save articles for offline', saved: 'saved on this phone', next: 'Next weeks' },
  he: { start: 'התחלת אימון', today: 'להיום', week: 'השבוע', more: 'עוד לקריאה', answer: 'הצג תשובה', save: 'שמירת כתבות לקריאה בלי אינטרנט', saved: 'שמורות בטלפון', next: 'השבועות הבאים' },
}

function Item({ item, color, answer }: { item: ContentItem; color: string; answer: string }) {
  const [shown, setShown] = useState(false)
  const url = safeUrl(item.url)
  return (
    <div className="rounded-[18px] p-3.5" style={{ background: `color-mix(in srgb, ${color} 14%, var(--card))` }} dir="auto">
      {item.title && <p className="text-[17px] font-extrabold leading-snug">{item.title}</p>}
      {item.source && <p className="text-[14px] font-bold text-muted">{item.source}</p>}
      {item.lines?.map((l, i) => <p key={i} dir="auto" className="mt-1.5 text-[16px] font-semibold leading-snug">{l}</p>)}
      {url && (
        <a href={url} target="_blank" rel="noreferrer noopener"
          onClick={(e) => {
            // In the Android app the article opens in Atomic's own reader (saved on the phone, works offline).
            if (!isNativeApp() || /polarsteps\.com/i.test(url)) return
            e.preventDefault()
            AtomicNative.openArticle({ url, name: item.title || url }).catch(() => window.open(url, '_blank'))
          }}
          className="mt-2 inline-flex min-h-11 items-center gap-1.5 text-[15px] font-extrabold text-sage-deep" dir="ltr">
          <ExternalLink size={16} aria-hidden />{new URL(url).hostname.replace(/^www\./, '')}
        </a>
      )}
      {item.answer && item.answer.length > 0 && (
        shown ? (
          <div className="mt-2 border-t border-line pt-2">{item.answer.map((l, i) => <p key={i} dir="auto" className="text-[16px] font-semibold leading-snug">{l}</p>)}</div>
        ) : (
          <button onClick={() => setShown(true)} className="mt-1 block min-h-11 text-[15px] font-extrabold text-sage-deep">{answer}</button>
        )
      )}
    </div>
  )
}

/** Every article link this habit holds (all weeks and the shelf), once each. */
function articleLinks(h: Habit): ContentItem[] {
  const seen = new Set<string>()
  const out: ContentItem[] = []
  for (const it of [...(h.weeks ?? []).flatMap((w) => w.items), ...(h.library ?? [])]) {
    const u = safeUrl(it.url)
    if (u && !/polarsteps\.com/i.test(u) && !seen.has(u)) { seen.add(u); out.push({ ...it, url: u }) }
  }
  return out
}

function SaveOffline({ habit, label, savedWord, color }: { habit: Habit; label: string; savedWord: string; color: string }) {
  const links = articleLinks(habit)
  const urls = links.map((l) => l.url as string)
  const [saved, setSaved] = useState<number | null>(null)
  useEffect(() => {
    if (!isNativeApp() || urls.length === 0) return
    const ask = () => AtomicNative.articleStatus({ urls }).then((r) => setSaved(r.saved.length)).catch(() => setSaved(null))
    ask()
    document.addEventListener('visibilitychange', ask) // the reader closes: count again
    return () => document.removeEventListener('visibilitychange', ask)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [urls.join('|')])
  if (!isNativeApp() || urls.length === 0) return null
  return (
    <button
      onClick={() => AtomicNative.saveArticles({ urls, names: links.map((l) => l.title || (l.url as string)) }).catch(() => {})}
      className={`${buttonClass('secondary')} mb-4 w-full`}
      style={{ borderColor: color }}
    >
      {label}{saved !== null && ` · ${saved}/${urls.length} ${savedWord}`}
    </button>
  )
}

export function HabitContent({ habit, today }: { habit: Habit; today: string }) {
  const w = WORDS[habit.lang ?? habit.routine?.lang ?? 'en']
  const week = weekContent(habit, today)
  const daily = dailyContent(habit, today)
  const session = habit.routine ? resolveSession(habit.routine, undefined, today) : null
  const library = habit.library ?? []
  // Later weeks' articles, so they can be opened and checked before travelling.
  const later = (habit.weeks ?? [])
    .filter((x) => x.starts > today)
    .sort((a, b) => a.starts.localeCompare(b.starts))
    .map((x) => ({ starts: x.starts, items: x.items.filter((it) => safeUrl(it.url)) }))
    .filter((x) => x.items.length > 0)
  if (!week && !daily && !session && library.length === 0 && later.length === 0) return null
  return (
    <>
      {habit.routine && session && (
        <Link to={`/habits/${habit.id}/session`} className={`${buttonClass('primary')} mb-4 w-full`} style={{ background: habit.color }}>
          <Play size={20} strokeWidth={2.6} aria-hidden />{w.start}
        </Link>
      )}
      {daily && (
        <Card className="mb-4 space-y-2.5">
          <h2 className="text-[18px] font-black">{w.today}</h2>
          <Item item={daily} color={habit.color} answer={w.answer} />
        </Card>
      )}
      {week && (
        <Card className="mb-4 space-y-2.5">
          <h2 className="text-[18px] font-black">{w.week}</h2>
          {week.items.map((it, i) => <Item key={i} item={it} color={habit.color} answer={w.answer} />)}
        </Card>
      )}
      {later.length > 0 && (
        <Card className="mb-4">
          <details dir="auto">
            <summary className="flex min-h-11 cursor-pointer items-center text-[18px] font-black">{w.next}</summary>
            {later.map((x) => (
              <div key={x.starts} className="mt-3 space-y-2.5">
                <h3 className="text-[15px] font-extrabold text-muted">{formatDay(x.starts, { day: 'numeric', month: 'numeric' })}</h3>
                {x.items.map((it, i) => <Item key={i} item={it} color={habit.color} answer={w.answer} />)}
              </div>
            ))}
          </details>
        </Card>
      )}
      <SaveOffline habit={habit} label={w.save} savedWord={w.saved} color={habit.color} />
      {library.length > 0 && (
        <Card className="mb-4 space-y-2.5">
          <h2 className="text-[18px] font-black">{w.more}</h2>
          {library.map((it, i) => <Item key={i} item={it} color={habit.color} answer={w.answer} />)}
        </Card>
      )}
    </>
  )
}
