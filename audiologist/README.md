# Audiologist

Audiobook player PWA (Hebrew RTL + English). No build step, no dependencies.

Run: `cd audiologist && python3 -m http.server 8080` → open http://localhost:8080 (service worker/PWA install need http(s) or localhost).

Features: local audio files (each file = a chapter, stored in IndexedDB), free LibriVox books via Internet Archive,
speed, ±15/30s skip, chapters, bookmarks with notes, sleep timer (minutes / end of chapter, with fade-out),
resume position, lock-screen controls (Media Session).

Known limits: M4B embedded chapters are not parsed (an M4B plays as one chapter); no sync between devices;
remote books need a connection (no offline download yet); Discover search depends on archive.org being reachable and CORS-enabled.

## Install on an Android phone (personal use)
The app is static files with relative paths, so it works from any HTTPS folder.
Host it in its **own** GitHub repo, not inside `atomic-habits`: that app's service worker covers its whole
GitHub Pages folder and can hijack a sub-folder.

1. Create a new repo (e.g. `audiologist`), copy the *contents* of this folder to its root, push to `main`.
2. Repo → Settings → Pages → Deploy from branch → `main` / root.
3. On the phone open `https://<user>.github.io/audiologist/` in Chrome → menu → *Install app* / *Add to Home screen*.

Your books stay in the phone's browser storage (IndexedDB). Clearing site data deletes them.
