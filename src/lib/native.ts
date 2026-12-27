import { Capacitor, registerPlugin } from '@capacitor/core'
import { Directory, Filesystem } from '@capacitor/filesystem'
import { Share } from '@capacitor/share'

// The Android app is this same website inside a thin shell. These helpers talk to the shell for the few
// things a website can't do. In a browser (Chrome, a computer) they simply report "not the app".

/** True inside the Atomic Android app. */
export const isNativeApp = () => Capacitor.isNativePlatform()

/** One habit on one day, after taps on the widget: its count went from `base` to `count` (ticks and unticks together). */
export interface WidgetChange {
  id: string
  date: string
  base: number
  count: number
}

interface AtomicNativePlugin {
  /** Opens the Clock app with an alarm filled in. days: 1 = Sunday ... 7 = Saturday; empty rings once. */
  setAlarm(o: { hour: number; minutes: number; message: string; days: number[] }): Promise<void>
  /** Opens the Calendar app's new-event screen, filled in. */
  addCalendarEvent(o: { title: string; startMillis: number; durationMinutes: number; rrule: string }): Promise<void>
  /** Gives the home-screen widget today's list (JSON text). */
  setWidgetData(o: { json: string }): Promise<void>
  /** Takes (and clears) where habits tapped on the widget ended up. Missing before app version 1.3. */
  takeWidgetChanges(): Promise<{ changes: WidgetChange[] }>
  /** Takes (and clears) ticks left by app version 1.2. */
  takeWidgetTaps(): Promise<{ taps: { id: string; date: string }[] }>
  /** Writes a copy of a backup into the phone's Downloads folder. Missing before app version 1.5. */
  saveToDownloads(o: { name: string; text: string }): Promise<{ name: string }>
  /** Opens the offline reader. The first time it saves a copy from the article's site; after that it needs no internet. Missing before app version 1.4. */
  openArticle(o: { url: string; name: string }): Promise<void>
  /** Saves every article that is not on the phone yet, one after another, showing the progress. */
  saveArticles(o: { urls: string[]; names: string[] }): Promise<void>
  /** Which of these links have a checked copy on the phone. */
  articleStatus(o: { urls: string[] }): Promise<{ saved: string[] }>
}

export const AtomicNative = registerPlugin<AtomicNativePlugin>('AtomicNative')

async function toBase64(blob: Blob): Promise<string> {
  const bytes = new Uint8Array(await blob.arrayBuffer())
  let binary = ''
  for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000))
  return btoa(binary)
}

/** Opens the phone's share sheet with a file (backup, picture). 'cancelled' when you close the sheet. */
export async function shareFileNative(file: File, opts: { title?: string; text?: string } = {}): Promise<'shared' | 'cancelled'> {
  const written = await Filesystem.writeFile({ path: file.name, data: await toBase64(file), directory: Directory.Cache })
  try {
    await Share.share({ title: opts.title, text: opts.text, files: [written.uri], dialogTitle: opts.title })
    return 'shared'
  } catch (e) {
    if (String((e as Error)?.message ?? e).toLowerCase().includes('cancel')) return 'cancelled'
    throw e
  }
}
