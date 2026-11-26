const $ = id => document.getElementById(id);
const audio = $('audio');
let book = null, tIdx = 0, objUrl = null, lastSave = 0, sleep = null; // sleep: {endAt}|{endCh:true}
const SPEEDS = [0.75, 1, 1.25, 1.5, 1.75, 2];

/* ---------- helpers ---------- */
const fmt = s => { s = Math.max(0, Math.floor(s || 0)); const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60;
  return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(x).padStart(2, '0'); };
const toast = m => { const e = $('toast'); e.textContent = m; e.hidden = false; clearTimeout(toast.t); toast.t = setTimeout(() => e.hidden = true, 2200); };
const uid = () => (crypto.randomUUID ? crypto.randomUUID() : Date.now() + '-' + Math.random().toString(16).slice(2));
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const natural = (a, b) => a.localeCompare(b, undefined, { numeric: true, sensitivity: 'base' });
function showView(v) {
  document.querySelectorAll('.view').forEach(e => e.classList.toggle('active', e.id === 'view-' + v));
  document.querySelectorAll('.tabs button').forEach(b => b.classList.toggle('on', b.dataset.view === v));
  if (v === 'library') renderLibrary();
}
function sheet(html) { $('sheetBox').innerHTML = html; $('sheet').hidden = false; }
const closeSheet = () => $('sheet').hidden = true;
$('sheet').addEventListener('click', e => { if (e.target.id === 'sheet') closeSheet(); });
const coverStyle = b => b.cover ? `style="background-image:url('${esc(b.cover)}')"` : '';
const bookProgress = b => { const tot = b.tracks.reduce((s, x) => s + (x.dur || 0), 0); if (!tot) return 0;
  let done = 0; for (let i = 0; i < b.pos.t; i++) done += b.tracks[i].dur || 0; return Math.min(1, (done + b.pos.s) / tot); };

/* ---------- library ---------- */
async function renderLibrary() {
  const books = (await DB.all()).sort((a, b) => (b.lastPlayed || 0) - (a.lastPlayed || 0));
  $('emptyLib').hidden = books.length > 0;
  $('library').innerHTML = books.map(b => `
    <div class="book" data-id="${b.id}">
      <div class="cover" ${coverStyle(b)}>${b.cover ? '' : '🎧'}</div>
      <span class="badge">${t(b.kind === 'remote' ? 'remote' : 'local')}</span>
      <div class="bar"><i style="width:${Math.round(bookProgress(b) * 100)}%"></i></div>
      <div class="meta"><div class="tt">${esc(b.title)}</div><div class="muted small">${esc(b.author || t('unknownAuthor'))}</div></div>
    </div>`).join('');
  $('library').querySelectorAll('.book').forEach(el => {
    el.onclick = () => openBook(el.dataset.id, true);
    let timer; const del = async () => { if (confirm(t('delConfirm'))) { if (book && book.id === el.dataset.id) { audio.pause(); book = null; renderPlayer(); } await DB.del(el.dataset.id); renderLibrary(); } };
    el.oncontextmenu = e => { e.preventDefault(); del(); };
    el.ontouchstart = () => timer = setTimeout(del, 700); el.ontouchend = el.ontouchmove = () => clearTimeout(timer);
  });
}
$('addBtn').onclick = () => $('fileInput').click();
$('fileInput').onchange = async e => {
  const files = [...e.target.files].sort((a, b) => natural(a.name, b.name)); e.target.value = '';
  if (!files.length) return;
  const base = files[0].name.replace(/\.[^.]+$/, '');
  const title = files.length === 1 ? base : (prompt(t('bookmark') === 'סימנייה' ? 'שם הספר?' : 'Book title?', base.replace(/[\s_-]*\d+$/, '')) || base);
  const b = { id: uid(), kind: 'local', title, author: '', cover: '', added: Date.now(), lastPlayed: Date.now(),
    tracks: files.map(f => ({ name: f.name.replace(/\.[^.]+$/, ''), blob: f, dur: 0 })), pos: { t: 0, s: 0 }, bookmarks: [], speed: 1 };
  await DB.put(b); await renderLibrary(); toast(t('added'));
  fillDurations(b.id);
};
// read durations in the background so the progress bar works
async function fillDurations(id) {
  const b = await DB.get(id); if (!b) return;
  for (const tr of b.tracks) {
    if (tr.dur) continue;
    tr.dur = await new Promise(res => { const a = new Audio(); const u = tr.blob ? URL.createObjectURL(tr.blob) : tr.url;
      a.preload = 'metadata'; a.onloadedmetadata = () => { res(isFinite(a.duration) ? a.duration : 0); if (tr.blob) URL.revokeObjectURL(u); }; a.onerror = () => res(0); a.src = u; });
  }
  const cur = await DB.get(id); if (cur) { cur.tracks.forEach((x, i) => x.dur = x.dur || b.tracks[i].dur); await DB.put(cur); if (book && book.id === id) book.tracks.forEach((x, i) => x.dur = x.dur || b.tracks[i].dur); }
  renderLibrary();
}

/* ---------- player ---------- */
async function openBook(id, go) {
  if (book) await save(true);
  book = await DB.get(id); if (!book) return;
  tIdx = Math.min(book.pos.t, book.tracks.length - 1);
  loadTrack(tIdx, book.pos.s, false);
  audio.playbackRate = book.speed || 1; $('speedBtn').textContent = (book.speed || 1) + '×';
  book.lastPlayed = Date.now(); DB.put(book);
  renderPlayer(); if (go) showView('player');
  if (book.tracks.some(x => !x.dur)) fillDurations(book.id);
}
function loadTrack(i, start, autoplay) {
  tIdx = i; const tr = book.tracks[i];
  if (objUrl) { URL.revokeObjectURL(objUrl); objUrl = null; }
  let src = tr.url; if (tr.blob) src = objUrl = URL.createObjectURL(tr.blob);
  audio.src = src; audio.playbackRate = book.speed || 1;
  audio.onloadedmetadata = () => { audio.onloadedmetadata = null; if (start) audio.currentTime = start; if (!tr.dur && isFinite(audio.duration)) tr.dur = audio.duration; updateUI(); };
  if (autoplay) audio.play().catch(() => {});
  setMediaSession(); renderChapters(); if (start || autoplay || i) save(true);
}
function renderPlayer() {
  $('noBook').hidden = !!book; $('playerBody').hidden = !book; if (!book) return;
  $('pTitle').textContent = book.title; $('pAuthor').textContent = book.author || '';
  const c = $('pCover'); c.style.backgroundImage = book.cover ? `url('${book.cover}')` : ''; c.textContent = book.cover ? '' : '🎧';
  renderChapters(); renderBookmarks(); updateUI();
}
function renderChapters() {
  if (!book) return;
  $('pChapter').textContent = book.tracks[tIdx].name;
  $('chList').innerHTML = book.tracks.map((x, i) => `<div class="item ${i === tIdx ? 'cur' : ''}" data-i="${i}"><div class="grow"><div class="tt">${esc(x.name)}</div></div><span class="muted small" dir="ltr">${x.dur ? fmt(x.dur) : ''}</span></div>`).join('');
  $('chList').querySelectorAll('.item').forEach(el => el.onclick = () => { loadTrack(+el.dataset.i, 0, true); });
}
function renderBookmarks() {
  if (!book) return;
  $('bmList').innerHTML = book.bookmarks.length ? book.bookmarks.map((m, i) => `<div class="item"><div class="grow" data-go="${i}"><div class="tt">${esc(book.tracks[m.t]?.name || '')} · <span dir="ltr">${fmt(m.s)}</span></div><div class="muted small">${esc(m.note || '')}</div></div><button data-rm="${i}">✕</button></div>`).join('') : `<p class="muted small">${t('noBm')}</p>`;
  $('bmList').querySelectorAll('[data-go]').forEach(el => el.onclick = () => { const m = book.bookmarks[+el.dataset.go]; if (m.t === tIdx) { audio.currentTime = m.s; audio.play().catch(() => {}); } else loadTrack(m.t, m.s, true); });
  $('bmList').querySelectorAll('[data-rm]').forEach(el => el.onclick = async () => { book.bookmarks.splice(+el.dataset.rm, 1); await DB.put(book); renderBookmarks(); });
}
function updateUI() {
  $('play').textContent = audio.paused ? '▶' : '⏸';
  if (!book) return;
  const d = audio.duration || book.tracks[tIdx].dur || 0, c = audio.currentTime || 0;
  if (!seeking) $('seek').value = d ? Math.round(c / d * 1000) : 0;
  $('tCur').textContent = fmt(c); $('tLeft').textContent = '-' + fmt(d - c);
}
let seeking = false;
$('seek').oninput = () => { seeking = true; const d = audio.duration || 0; $('tCur').textContent = fmt($('seek').value / 1000 * d); };
$('seek').onchange = () => { const d = audio.duration || 0; if (d) audio.currentTime = $('seek').value / 1000 * d; seeking = false; };
$('play').onclick = () => { if (!book) return; audio.paused ? audio.play().catch(() => toast(t('playErr'))) : audio.pause(); };
$('back').onclick = () => skip(-15); $('fwd').onclick = () => skip(30);
function skip(d) { if (!book) return; const dur = audio.duration || Infinity; audio.currentTime = Math.min(Math.max(0, audio.currentTime + d), dur - 0.1); }
$('prevCh').onclick = () => { if (!book) return; if (audio.currentTime > 5 || tIdx === 0) audio.currentTime = 0; else loadTrack(tIdx - 1, 0, !audio.paused); };
$('nextCh').onclick = () => { if (book && tIdx < book.tracks.length - 1) loadTrack(tIdx + 1, 0, !audio.paused); };
audio.onplay = audio.onpause = () => { updateUI(); setPlaybackState(); if (audio.paused) save(true); };
audio.ontimeupdate = () => {
  updateUI();
  if (Date.now() - lastSave > 5000) save();
  if (sleep) {
    if (sleep.endAt) { const left = sleep.endAt - Date.now(); if (left <= 0) stopSleep(true); else { audio.volume = left < 8000 ? Math.max(0.05, left / 8000) : 1; $('sleepInfo').textContent = t('sleepIn') + ' ' + fmt(left / 1000); } }
  }
};
audio.onended = () => {
  if (sleep && sleep.endCh) { stopSleep(true); if (tIdx < book.tracks.length - 1) loadTrack(tIdx + 1, 0, false); return; }
  if (tIdx < book.tracks.length - 1) loadTrack(tIdx + 1, 0, true); else { toast(t('finished')); save(true); }
};
audio.onerror = () => { if (book) toast(t('playErr')); };
async function save(force) {
  if (!book) return; lastSave = Date.now();
  book.pos = { t: tIdx, s: audio.currentTime || 0 }; book.lastPlayed = Date.now();
  try { await DB.put(book); } catch {}
}
addEventListener('pagehide', () => save(true));
document.addEventListener('visibilitychange', () => { if (document.hidden) save(true); });

/* speed / sleep / bookmarks */
$("speedBtn").onclick = () => sheet(`<h3>${t("speed")}</h3>` + SPEEDS.map(s => `<button data-s="${s}">${s}×</button>`).join(""));
// (sheet returns undefined; handlers wired by delegation below)
$('sheetBox').addEventListener('click', async e => {
  const b = e.target.closest('button'); if (!b) return;
  if (b.dataset.s) { book.speed = +b.dataset.s; audio.playbackRate = book.speed; $('speedBtn').textContent = book.speed + '×'; await DB.put(book); closeSheet(); }
  else if (b.dataset.sl) { setSleep(b.dataset.sl); closeSheet(); }
  else if (b.id === 'bmSave') { book.bookmarks.push({ t: tIdx, s: audio.currentTime, note: $('bmNote').value.trim(), at: Date.now() }); book.bookmarks.sort((x, y) => x.t - y.t || x.s - y.s); await DB.put(book); renderBookmarks(); closeSheet(); toast(t('bmAdded')); }
  else if (b.id === 'sheetCancel') closeSheet();
});
$('sleepBtn').onclick = () => { if (!book) return; sheet(`<h3>${t('sleep')}</h3><button data-sl="off">${t('off')}</button>` + [5, 10, 15, 30, 45, 60].map(m => `<button data-sl="${m}">${m} ${t('min')}</button>`).join('') + `<button data-sl="end">${t('endCh')}</button>`); };
function setSleep(v) {
  audio.volume = 1;
  if (v === 'off') { sleep = null; $('sleepInfo').textContent = ''; return; }
  if (v === 'end') { sleep = { endCh: true }; $('sleepInfo').textContent = t('sleepEnd'); return; }
  sleep = { endAt: Date.now() + (+v) * 60000 };
}
function stopSleep(pause) { sleep = null; if (pause) audio.pause(); audio.volume = 1; $('sleepInfo').textContent = ''; }
$('bmBtn').onclick = () => { if (!book) return; sheet(`<h3>${t('bookmark')} · <span dir="ltr">${fmt(audio.currentTime)}</span></h3><input id="bmNote" placeholder="${t('bmNote')}"><button id="bmSave" class="primary">${t('add')}</button><button id="sheetCancel">${t('cancel')}</button>`); };

/* Media Session: lock-screen / headset controls */
function setMediaSession() {
  if (!('mediaSession' in navigator) || !book) return;
  navigator.mediaSession.metadata = new MediaMetadata({ title: book.tracks[tIdx].name, artist: book.author || '', album: book.title, artwork: book.cover ? [{ src: book.cover }] : [] });
  const h = (a, f) => { try { navigator.mediaSession.setActionHandler(a, f); } catch {} };
  h('play', () => audio.play()); h('pause', () => audio.pause());
  h('seekbackward', () => skip(-15)); h('seekforward', () => skip(30));
  h('previoustrack', () => $('prevCh').click()); h('nexttrack', () => $('nextCh').click());
}
function setPlaybackState() { if ('mediaSession' in navigator) navigator.mediaSession.playbackState = audio.paused ? 'paused' : 'playing'; }

/* ---------- discover (Internet Archive / LibriVox) ---------- */
$('searchForm').onsubmit = async e => {
  e.preventDefault(); const q = $('q').value.trim(); if (!q) return;
  const box = $('results'); box.innerHTML = `<p class="muted">${t('searching')}</p>`;
  try {
    const qq = `collection:librivoxaudio AND (title:(${q}) OR creator:(${q}))`;
    const r = await fetch('https://archive.org/advancedsearch.php?q=' + encodeURIComponent(qq) + '&fl[]=identifier&fl[]=title&fl[]=creator&sort[]=downloads+desc&rows=25&output=json');
    const j = await r.json(); const docs = j.response.docs;
    if (!docs.length) { box.innerHTML = `<p class="muted">${t('noResults')}</p>`; return; }
    const have = new Set((await DB.all()).map(b => b.ia).filter(Boolean));
    box.innerHTML = docs.map(d => `<div class="item"><div class="thumb" style="background-image:url('https://archive.org/services/img/${esc(d.identifier)}')"></div><div class="grow"><div class="tt">${esc(d.title)}</div><div class="muted small">${esc([].concat(d.creator || '').join(', '))}</div></div><button data-ia="${esc(d.identifier)}" data-t="${esc(d.title)}" data-a="${esc([].concat(d.creator || '')[0] || '')}" ${have.has(d.identifier) ? 'disabled' : ''}>${have.has(d.identifier) ? t('inLib') : '＋'}</button></div>`).join('');
    box.querySelectorAll('button[data-ia]').forEach(b => b.onclick = () => addRemote(b));
  } catch { box.innerHTML = `<p class="muted">${t('netErr')}</p>`; }
};
async function addRemote(btn) {
  const id = btn.dataset.ia; btn.disabled = true; btn.textContent = t('adding');
  try {
    const m = await (await fetch('https://archive.org/metadata/' + encodeURIComponent(id))).json();
    const mp3 = (m.files || []).filter(f => /mp3/i.test(f.format || '') || /\.mp3$/i.test(f.name));
    const pref = ['128Kbps MP3', 'VBR MP3', '64Kbps MP3'];
    let pick = []; for (const p of pref) { pick = mp3.filter(f => f.format === p); if (pick.length) break; }
    if (!pick.length) pick = mp3;
    pick = pick.filter(f => !/_64kb|_sample/i.test(f.name) || pick.length === 1).sort((a, b) => natural(a.name, b.name));
    if (!pick.length) throw new Error('no audio');
    const b = { id: uid(), kind: 'remote', ia: id, title: btn.dataset.t, author: btn.dataset.a, cover: 'https://archive.org/services/img/' + id, added: Date.now(), lastPlayed: Date.now(),
      tracks: pick.map((f, i) => ({ name: (f.title || f.name.replace(/\.mp3$/i, '')) || (t('chapter') + ' ' + (i + 1)), url: `https://archive.org/download/${encodeURIComponent(id)}/${f.name.split('/').map(encodeURIComponent).join('/')}`,
        dur: parseDur(f.length) })), pos: { t: 0, s: 0 }, bookmarks: [], speed: 1 };
    await DB.put(b); btn.textContent = t('inLib'); toast(t('added'));
  } catch { btn.disabled = false; btn.textContent = '＋'; toast(t('netErr')); }
}
function parseDur(l) { if (!l) return 0; if (String(l).includes(':')) return String(l).split(':').reduce((a, x) => a * 60 + (+x), 0); return +l || 0; }

/* ---------- boot ---------- */
document.querySelectorAll('.tabs button').forEach(b => b.onclick = () => showView(b.dataset.view));
$('langBtn').onclick = () => { lang = lang === 'he' ? 'en' : 'he'; try { localStorage.setItem('lang', lang); } catch {} applyLang(); renderLibrary(); renderPlayer(); };
applyLang(); renderLibrary();
if ('serviceWorker' in navigator && location.protocol !== 'file:') navigator.serviceWorker.register('sw.js').catch(() => {});
