export type Schedule =
  | { kind: 'daily' }
  | { kind: 'weekdays'; days: number[] } // 0 = Sunday … 6 = Saturday
  | { kind: 'weekly'; times: number } // any days, N times per Mon–Sun week

interface Synced {
  id: string
  updated_at: string
  deleted: boolean
}

export type VibrationStyle = 'gentle' | 'double' | 'heartbeat' | 'long' | 'silent'

export interface Identity extends Synced {
  name: string // "a reader", "an athlete"
}

export interface Habit extends Synced {
  type: 'build' | 'break'
  name: string
  emoji: string
  color: string
  identity_id: string | null
  schedule: Schedule
  /** Daily goal: times per day, or an amount in `unit` (e.g. 2400 ml). */
  target_count: number
  /** '' = count times; otherwise the amount's unit, like "ml", "minutes" or "pages". */
  unit: string
  /** How much one tap of + adds (e.g. 800 for an 800 ml bottle). */
  step: number
  /** What one step is called: "bottle", "glass"… ('' = just the amount). */
  step_label: string
  // 1st law: make it obvious
  cue_time: string | null // "HH:MM"
  location: string
  stack_after_habit_id: string | null
  stack_after_text: string
  cue_trigger: string // break habits: what sets it off
  hide_plan: string // break habits: how to make the cue invisible
  // 2nd law: make it attractive (or unattractive)
  why: string
  temptation_bundle: string
  // 3rd law: make it easy (or difficult)
  two_min_version: string
  friction_plan: string
  // 4th law: make it satisfying (or unsatisfying)
  contract: string
  // Reminders: a notification at cue_time, with this habit's own vibration.
  remind: boolean
  /** Shown in the Google "Habits" calendar (when connected). */
  calendar: boolean
  vibrate: VibrationStyle
  // Goldilocks rule: step the habit up (or down) as it gets easy
  level: number
  level_history: LevelChange[]
  levelup_snooze: string | null // don't suggest a level-up before this date
  archived: boolean
  sort_order: number
  created_at: string
  /** A guided session (steps with a timer) for this habit, such as a workout. */
  routine?: Routine
  /** Things that change by week (articles, a puzzle, questions), shown on the habit's page. */
  weeks?: WeekContent[]
  /** Things that change by day and then repeat (a brain exercise), shown on the habit's page. */
  daily?: ContentItem[]
  /** The day the daily list starts from. */
  daily_from?: string
  /** More to read at any time, shown under "More to read". */
  library?: ContentItem[]
  /** Language of the labels on this habit's page (the text itself is whatever was written). */
  lang?: 'en' | 'he'
}

/** One thing to read, think about or open: a link, a short text, or a question with a hidden answer. */
export interface ContentItem {
  title?: string
  /** Lines of text (a question, a puzzle…). */
  lines?: string[]
  url?: string
  source?: string
  /** Hidden until you tap "Show the answer". */
  answer?: string[]
}

export interface WeekContent {
  /** The Sunday the week starts on. */
  starts: string
  items: ContentItem[]
}

/** One exercise in a guided session. Videos and pictures are kept on the phone as data: links. */
export interface RoutineExercise {
  name: string
  /** Shown as text: "8–12 per leg". */
  dose?: string
  /** A timed hold: the timer counts down with beeps. */
  seconds?: number
  cue?: string
  mistake?: string
  feel?: string
  easier?: string
  harder?: string
  video?: string
  still?: string
  highlight?: string
}

export interface RoutineStep {
  /** An exercise from the library; a list takes turns, one per day, counting from `from`. */
  k: string | string[]
  from?: string
  tag?: string
  dose?: string
  seconds?: number
}

export interface RoutineVariant {
  id: string
  title: string
  /** The plan can grow: the stage with the latest start date that has passed is the one used. */
  stages: { start: string; minutes: number; steps: RoutineStep[] }[]
}

export interface Routine {
  lang?: 'en' | 'he'
  library: Record<string, RoutineExercise>
  variants: RoutineVariant[]
}

export interface LevelChange {
  date: string
  level: number
  name: string
  target_count: number
}

export interface Checkin extends Synced {
  habit_id: string
  date: string // local "YYYY-MM-DD"
  count: number
  /** The daily goal on that day, so making a habit harder later doesn't undo past days. */
  target?: number
  kind: 'full' | 'two_min' | 'slip'
  note: string
}

/** Something earned outside of check-ins: a quest, a surprise box, a weekly review… */
export interface Reward extends Synced {
  date: string
  kind: 'quest' | 'box' | 'review'
  points: number
  /** What was won: "sticker:🦊", "theme:sky", "fact:…", or the quest id. */
  item: string
}

export interface ScorecardItem extends Synced {
  routine: string
  rating: '+' | '-' | '='
  sort_order: number
  habit_id: string | null // set once the routine is tracked as a habit
}
