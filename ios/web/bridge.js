/* Brücke zwischen Web-App und iOS-App. Läuft vor der Seite und stellt dieselbe Schnittstelle bereit wie Bridge.java
   in der Android-App (window.AndroidPMF). Was iOS nicht erlaubt (andere Apps starten, Display ausschalten, sich selbst
   aktualisieren, fremde Meldungen lesen), fehlt hier absichtlich: index.html blendet die Funktion dann aus.
   call = mit Antwort (über prompt(), das Bridge.swift sofort beantwortet und nie anzeigt), send = ohne Antwort. */
(() => {
  if (window.AndroidPMF) return;
  const call = (name, ...args) => JSON.parse(window.prompt('pmf', JSON.stringify([name, ...args])) ?? 'null');
  const send = (name, ...args) => window.webkit.messageHandlers.pmf.postMessage([name, ...args]);
  const api = { platform: 'ios', lux: () => -1, luxOff() {}, drainNotifications: () => '[]', hasListenerFeature: () => false };
  for (const n of ['version', 'sdk', 'isPad', 'sysBrightness', 'dataLoad', 'dataSave', 'micInfo', 'voices', 'hasCalendar', 'calendars', 'events', 'insertEvent', 'deleteEvent'])
    api[n] = (...a) => call(n, ...a);
  for (const n of ['keepScreenOn', 'immersive', 'setOrientation', 'setBrightness', 'showNotification', 'schedule', 'startListening', 'stopListening', 'micTest', 'openSpeechSettings', 'speak', 'stopSpeaking', 'requestCalendar', 'httpGet'])
    api[n] = (...a) => send(n, ...a);
  window.AndroidPMF = api;
  /* Wecker und Timer sollen auch klingeln, wenn der Stummschalter an ist */
  try { navigator.audioSession.type = 'playback'; } catch {}
})();
