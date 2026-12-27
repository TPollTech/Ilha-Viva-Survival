/* Náufraga — service worker (PWA v1.8)
   Estratégia: precache do "shell" (página, manifest e ícones) com cache
   versionado; navegação e shell em cache-first com atualização em segundo
   plano (stale-while-revalidate), pra abrir rápido e offline depois da
   primeira visita, mas pegar versão nova sozinho. O multiplayer (PeerJS)
   NÃO passa por aqui: só GET da própria origem é interceptado. */
"use strict";
const CACHE = "naufraga-v1.9.2";
const SHELL = [
  "./",
  "./index.html",
  "./manifest.webmanifest",
  "./icons/icon-192.png",
  "./icons/icon-512.png",
  "./icons/maskable-512.png",
  "./icons/apple-touch-icon.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE)
      /* um por um: se um arquivo faltar, o resto ainda entra no cache */
      .then((cache) => Promise.all(SHELL.map((u) => cache.add(u).catch(() => null))))
      /* não chama skipWaiting sozinho: a página avisa "Nova versão" e
         só troca quando o jogador tocar em atualizar (ou na próxima visita) */
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(
        keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("message", (event) => {
  if (event.data && event.data.type === "SKIP_WAITING") self.skipWaiting();
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return; /* CDN do PeerJS etc.: rede direta */

  event.respondWith(
    caches.match(req, { ignoreSearch: req.mode === "navigate" }).then((cached) => {
      const network = fetch(req).then((res) => {
        if (res && res.ok) {
          const copy = res.clone();
          caches.open(CACHE).then((cache) => cache.put(req, copy));
        }
        return res;
      }).catch(() => cached);
      /* cache-first (abre na hora/offline) + revalida em segundo plano */
      return cached || network;
    })
  );
});
