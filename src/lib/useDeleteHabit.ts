import { useToast } from '../components/ui'
import { buzz } from './prefs'
import { deleteHabit, restoreHabit } from './repo'
import type { Habit } from './types'

/** Delete in one tap, no question asked: a message with Undo brings the habit and its history back. */
export function useDeleteHabit() {
  const toast = useToast()
  return async (h: Habit) => {
    await deleteHabit(h)
    buzz(12)
    toast('Habit deleted', { label: 'Undo', onClick: () => { restoreHabit(h) }, ms: 8000 })
  }
}
