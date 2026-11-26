const STR = {
  he: {
    appName: 'Audiologist', addFiles: 'הוסף קבצי שמע', emptyLib: 'הספרייה ריקה. הוסף קבצי שמע מהמכשיר, או חפש ספר חינמי בלשונית "גילוי".',
    search: 'חפש', searchPh: 'שם ספר או סופר (באנגלית)', tabLibrary: 'ספרייה', tabDiscover: 'גילוי', tabPlayer: 'מנגן',
    discoverNote: 'ספרי שמע חינמיים בנחלת הכלל מ-LibriVox דרך Internet Archive. רובם באנגלית.',
    noBook: 'לא נבחר ספר. בחר ספר מהספרייה.', sleep: 'שינה', bookmark: 'סימנייה', bookmarks: 'סימניות', chapters: 'פרקים',
    noBm: 'אין סימניות עדיין.', add: 'הוסף', remove: 'מחק', cancel: 'ביטול', off: 'כבוי', endCh: 'סוף הפרק',
    min: 'דק׳', sleepIn: 'עצירה בעוד', sleepEnd: 'עצירה בסוף הפרק', speed: 'מהירות', bmAdded: 'סימנייה נשמרה', bmNote: 'הערה (לא חובה)',
    searching: 'מחפש…', noResults: 'לא נמצאו תוצאות.', netErr: 'שגיאת רשת. בדוק חיבור.', adding: 'מוסיף…', added: 'נוסף לספרייה',
    inLib: 'בספרייה', delConfirm: 'למחוק את הספר מהספרייה?', unknownAuthor: 'מחבר לא ידוע', chapter: 'פרק',
    playErr: 'לא ניתן לנגן את הקובץ הזה.', finished: 'סיימת', remote: 'אונליין', local: 'מקומי'
  },
  en: {
    appName: 'Audiologist', addFiles: 'Add audio files', emptyLib: 'Your library is empty. Add audio files from your device, or find a free book in the Discover tab.',
    search: 'Search', searchPh: 'Book title or author', tabLibrary: 'Library', tabDiscover: 'Discover', tabPlayer: 'Player',
    discoverNote: 'Free public-domain audiobooks from LibriVox via Internet Archive. Mostly English.',
    noBook: 'No book selected. Pick one from your library.', sleep: 'Sleep', bookmark: 'Bookmark', bookmarks: 'Bookmarks', chapters: 'Chapters',
    noBm: 'No bookmarks yet.', add: 'Add', remove: 'Delete', cancel: 'Cancel', off: 'Off', endCh: 'End of chapter',
    min: 'min', sleepIn: 'Stopping in', sleepEnd: 'Stopping at end of chapter', speed: 'Speed', bmAdded: 'Bookmark saved', bmNote: 'Note (optional)',
    searching: 'Searching…', noResults: 'No results.', netErr: 'Network error. Check your connection.', adding: 'Adding…', added: 'Added to library',
    inLib: 'In library', delConfirm: 'Delete this book from the library?', unknownAuthor: 'Unknown author', chapter: 'Chapter',
    playErr: 'This file could not be played.', finished: 'Finished', remote: 'Online', local: 'Local'
  }
};
let lang = (() => { try { return localStorage.getItem('lang'); } catch { return null; } })() || ((navigator.language || '').startsWith('he') ? 'he' : 'en');
const t = k => (STR[lang] && STR[lang][k]) || k;
function applyLang() {
  document.documentElement.lang = lang;
  document.documentElement.dir = lang === 'he' ? 'rtl' : 'ltr';
  document.querySelectorAll('[data-i18n]').forEach(e => e.textContent = t(e.dataset.i18n));
  document.querySelectorAll('[data-i18n-ph]').forEach(e => e.placeholder = t(e.dataset.i18nPh));
  const b = document.getElementById('langBtn'); if (b) b.textContent = lang === 'he' ? 'EN' : 'עב';
}
