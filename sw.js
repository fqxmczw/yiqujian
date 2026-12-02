const CACHE_PREFIX = 'express-pickup-';
const CACHE_NAME = `${CACHE_PREFIX}v33`;
const APP_FILES = ['./', './index.html', './styles.css', './barcode.js', './parser.js', './app.js', './manifest.webmanifest', './assets/pickup-lockers.png', './assets/app-icon.svg', './assets/app-icon.png', './assets/app-icon-512.png'];

self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE_NAME).then(cache => cache.addAll(APP_FILES)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', event => {
  event.waitUntil(
    caches.keys()
      .then(keys => Promise.all(keys.filter(key => key.startsWith(CACHE_PREFIX) && key !== CACHE_NAME).map(key => caches.delete(key))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', event => {
  if (event.request.method !== 'GET' || !event.request.url.startsWith(self.location.origin)) return;
  event.respondWith(
    caches.open(CACHE_NAME).then(cache =>
      cache.match(event.request).then(cached => cached || fetch(event.request).then(response => {
        if (response.ok) cache.put(event.request, response.clone());
        return response;
      }).catch(() => event.request.mode === 'navigate' ? cache.match('./index.html') : Response.error()))
    )
  );
});
