// Läuft in der echten iOS-App (Testversion) und prüft die Brücke. Jeder Wert false = Fehler.
const A = window.AndroidPMF, wait = ms => new Promise(f => setTimeout(f, ms)), bald = (p, ms) => Promise.race([p, wait(ms)]);
// Jeder Schritt landet sofort in data.json: Hängt die Prüfung, zeigt simulator.sh, wie weit sie kam (Testdaten kommen bei jedem Start neu).
const r = new Proxy({}, { set(o, k, v) { o[k] = v; if (k !== 'datei' && 'datei' in o) A.dataSave(JSON.stringify(o)); return true; } });
r.bruecke = A?.platform === 'ios' && typeof A.isPad() === 'boolean';
r.sicher = isSecureContext;
r.speicher = localStorage.getItem('fh.data')?.includes('Sommer') === true;
r.datei = JSON.parse(A.dataLoad()).members.an.name === 'Anna';
await bald(document.fonts.ready, 5000);
await bald(Promise.all(['600 20px Fredoka', '700 20px Caveat', '400 16px "Nunito Sans"'].map(f => document.fonts.load(f))), 5000);
r.schriften = [...document.fonts].filter(f => f.status === 'loaded').length >= 3;
r.farben = CSS.supports('color', 'light-dark(red,blue)');
r.keinAndroid = !/Android|Claude/.test(document.body.innerText);
const t0 = Date.now(); let st = JSON.parse(A.voices('de-DE'));
r.stimmenSofort = Date.now() - t0 < 1000;
for (let i = 0; i < 20 && !st.length; i++) { await wait(1000); st = JSON.parse(A.voices('de-DE')); }
r.stimmen = st.length || 'keine (frischer Simulator lädt sie erst)';
r.mikrofoninfo = typeof JSON.parse(A.micInfo()).app === 'boolean';
r.helligkeit = A.sysBrightness() >= 0;
r.kalender = A.hasCalendar();
const cal = JSON.parse(A.calendars()).find(c => c.accessRole === 'owner');
r.kalenderliste = !!cal;
if (cal) {
  const d = new Date(), p = n => String(n).padStart(2, '0'), day = `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`, utc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const all = A.insertEvent(JSON.stringify({ cal: cal.id, title: 'Ganztag', date: day, start: '', end: '', rrule: '' }));
  const one = A.insertEvent(JSON.stringify({ cal: cal.id, title: 'Serie', date: day, start: '10:00', end: '11:30', rrule: 'FREQ=WEEKLY' }));
  const list = () => JSON.parse(A.events(utc - 2 * 864e5, utc + 20 * 864e5, cal.id)), l = list();
  const g = l.find(e => e.title === 'Ganztag'), s = l.filter(e => e.title === 'Serie');
  r.ganztag = g?.allDay === true && g.begin === utc && g.end === utc + 864e5;
  r.serie = s.length === 3 && new Date(s[0].begin).getHours() === 10 && s[0].end - s[0].begin === 54e5;
  r.loeschen = A.deleteEvent(all) && A.deleteEvent(one) && !list().some(e => /Ganztag|Serie/.test(e.title));
}
const http = await new Promise(ok => { const old = window.__pmfHttp; window.__pmfHttp = (id, code, body) => { if (id !== 'x') return old?.(id, code, body); window.__pmfHttp = old; ok([code, body]); }; A.httpGet('x', 'https://example.com/'); setTimeout(() => ok([1, '']), 3000); });
r.nurErlaubteSeiten = http[0] === 0;
const wx = await new Promise(ok => { const old = window.__pmfHttp; window.__pmfHttp = (id, code, body) => { if (id !== 'y') return old?.(id, code, body); window.__pmfHttp = old; ok(code); }; A.httpGet('y', 'https://geocoding-api.open-meteo.com/v1/search?count=1&name=Hamburg'); setTimeout(() => ok(-1), 12000); });
r.wetterdienst = wx === 200;
const AC = new AudioContext(); await wait(300);
r.tonOhneTippen = AC.state === 'running';
return { ...r };
