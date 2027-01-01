/* Test der iOS-Fassung im Browser mit nachgebauten iOS-Antworten: node ios/test/web.cjs  (vorher node ios/build-web.mjs).
   Prüft: kein sichtbarer Text über Android, Claude & Co., Kalender, Spracheingabe, vorgeplante Meldungen, Platz auf iPhone und iPad. */
const {chromium}=require('playwright'),fs=require('fs'),path=require('path'),assert=require('assert'),www=path.join(__dirname,'../www');
const BAD=/Android|Google Play|Play Store|Play Protect|\bAPK\b|Claude|Findmykids|GitHub|EINRICHTUNG|Google-(App|Fenster|Konto)|Gesichtserkennung|AdhanClock|Özkan|Kalkan|Elyas|Semá/;
(async()=>{const {demo}=await import('./demo.mjs'),b=await chromium.launch(process.env.CI?{channel:'chrome'}:{}),shots=process.env.SHOTS;
for(const [name,w,h,pad] of [['iphone',402,778,false],['ipad',1376,1032,true],['ipad-hoch',1032,1376,true]]){
  const c=await b.newContext({viewport:{width:w,height:h},deviceScaleFactor:1,hasTouch:true,timezoneId:'Europe/Berlin'}),p=await c.newPage(),err=[];p.setDefaultTimeout(6000);p.on('pageerror',e=>err.push(e.message));
  await c.route(/^https?:/,r=>{const u=new URL(r.request().url()),f=path.join(www,u.pathname==='/'?'index.html':u.pathname);if(u.host!=='pmf.test'||!fs.existsSync(f))return r.abort();r.fulfill({body:fs.readFileSync(f),contentType:{html:'text/html; charset=utf-8',js:'text/javascript',css:'text/css',woff2:'font/woff2'}[f.split('.').pop()]})});
  const now=new Date();now.setHours(0,0,0,0);const utc=Date.UTC(now.getFullYear(),now.getMonth(),now.getDate());
  await c.addInitScript(({seed,pad,utc})=>{if(!localStorage.getItem('fh.data'))for(const k in seed)localStorage.setItem(k,JSON.stringify(seed[k]));
    const S=window.__sent=[],cal={ok:false},R={isPad:()=>pad,sdk:()=>1026,version:()=>'1.0',sysBrightness:()=>80,dataLoad:()=>localStorage.getItem('file')||'',dataSave:j=>{localStorage.setItem('file',j);return true},voices:()=>JSON.stringify([{name:'Anna',quality:100}]),micInfo:()=>JSON.stringify({app:true,service:'iOS',serviceMic:true}),
      hasCalendar:()=>cal.ok,calendars:()=>JSON.stringify([{id:'AB-1',summary:'Privat',account:'iCloud',backgroundColor:'#1BADF8',accessRole:'owner',primary:true}]),events:()=>JSON.stringify([{id:'x:1',title:'Ausflug',begin:utc,end:utc+864e5,allDay:true,cal:'AB-1',loc:'',desc:''}]),insertEvent:j=>{S.push(['insertEvent',j]);return'neu'},deleteEvent:()=>true};
    window.prompt=(k,j)=>{const [n,...a]=JSON.parse(j);if(k!=='pmf'||!R[n])throw new Error('Brücke kennt nicht: '+n);return JSON.stringify(R[n](...a))};
    window.webkit={messageHandlers:{pmf:{postMessage:m=>{S.push(JSON.parse(JSON.stringify(m)));if(m[0]==='requestCalendar'){cal.ok=true;setTimeout(()=>__pmfPerm('calendar',true),50)}if(m[0]==='speak')setTimeout(()=>__pmfTts('done'),50)}}}}},{seed:demo('auto',{idle:0}),pad,utc});
  await c.addInitScript({path:path.join(www,'bridge.js')});
  await p.route('https://pmf.test/',r=>r.fulfill({contentType:'text/html; charset=utf-8',body:fs.readFileSync(path.join(www,'index.html'),'utf8').replace('faceStart();showAmb(true);','window.__ev=x=>eval(x);faceStart();showAmb(true);')}));
  const ev=x=>p.evaluate(x=>__ev(x),x),wait=(ms=200)=>p.waitForTimeout(ms),sent=n=>p.evaluate(n=>__sent.filter(x=>x[0]===n),n),pic=async n=>shots&&p.screenshot({path:`${shots}/${name}-${n}.png`});
  const clean=async wo=>{const t=await p.evaluate(()=>document.body.innerText+[...document.querySelectorAll('[placeholder],option')].map(x=>x.placeholder||x.textContent).join('\n')),m=BAD.exec(t);assert(!m,`${name}/${wo}: „${m&&t.slice(Math.max(0,m.index-60),m.index+60)}“`);assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),`${name}/${wo}: zu breit`)};
  await p.goto('https://pmf.test/');await wait(700);await clean('ruhebild');await pic('ruhebild');await p.click('#amb');await wait();
  for(const v of ['today','cal','tasks','shop','meals','board','time','info','set']){await p.evaluate(v=>document.querySelector(`[data-v=${v}]`).click(),v);await wait();
    if(v==='set'){await p.evaluate(()=>document.querySelectorAll('details').forEach(d=>d.open=true));await ev("setO('prOn',true),setO('lOn',true),setO('fOn',false)");await wait();await p.evaluate(()=>document.querySelectorAll('details').forEach(d=>d.open=true))}
    if(v==='today')assert(await p.evaluate(()=>{const t=[...document.querySelectorAll('.cols .it .tx')];return t.length>5&&t.every(x=>x.clientWidth>=70)}),name+': Aufgabentext zu schmal');
    await clean(v);await pic(v)}
  const secs=await ev("SEC_GROUPS.flatMap(g=>g[1]).filter(optVisible)");assert(!secs.includes('apps'),'Andere Apps');
  for(const s of secs.filter(s=>s!=='data')){await ev(`openCfg('${s}')`);await wait(80);await clean('anpassen-'+s);await ev('dlg.close()')}
  await ev("openSecs.add('data'),openSecs.add('loc'),openSecs.add('locH'),openSecs.add('notes'),render()");await wait();await clean('alles');
  await ev("editSchool('be')");await wait(80);await clean('schule');await ev('dlg.close()');await ev('openAgent(false)');await wait(80);await clean('assistent');await pic('assistent');await ev("$('#agClose').click()");
  // Gerätekalender: ganztägiger Termin steht am richtigen Tag
  await ev('NATIVE.requestCalendar()');await wait(300);assert.deepEqual(await ev("S.g.map(e=>[e.title,e.date===ymd(new Date()),e.endDate])"),[['Ausflug',true,null]]);await ev('gEventInfo(S.g[0].id)');await wait(80);await clean('termin');await ev('dlg.close()');
  // Vorgeplante Meldungen: Timer, Wecker, Termine, Gebete; sortiert, höchstens 60
  await ev("Store.set('timers','x1',{label:'Nudeln',end:Date.now()+600000,dur:600,created:Date.now()})");await ev("Store.set('tasks','du',{title:'Müll',who:[mems()[0].id],repeat:'daily',due:'12:00',rem:[60,15],done:{}})");await ev("setCfg({prAlarms:{fajr:{on:true,before:10}}})");await wait();await ev('window.__pmfStop()');
  let plan=JSON.parse((await sent('schedule')).pop()[1]);assert(plan.find(x=>x.title==='Nudeln')?.alarm,'Timer fehlt');assert(plan.length>20&&plan.length<=60);assert(plan.every((x,i)=>!i||x.at>=plan[i-1].at));
  for(const re of [/^Aufstehen/,/^In 15 Minuten: Zahnarzt/,/^Jetzt: Zahnarzt/,/^In 10 Min\.: /,/^Noch 1 Stunde: Müll/,/^Noch 15 Minuten: Müll/])assert(plan.some(x=>re.test(x.title)),String(re));
  assert(!plan.some(x=>/Geburtstag/.test(x.title)));await ev("setO('nSystem',false)");await wait();await ev('window.__pmfStop()');assert.equal((await sent('schedule')).pop()[1],'[]');await ev("setO('nSystem',true)");
  // Einmaliger Wecker klingelte, während die App zu war: danach aus. Ein späterer bleibt an.
  await ev("Store.set('alarms','z',{time:hm(new Date(Date.now()-180000)),on:true,days:[]}),Store.set('alarms','z2',{time:hm(new Date(Date.now()+180000)),on:true,days:[]}),LS.set('iosPlan',[{id:'z',at:Date.now()-180000},{id:'z2',at:Date.now()+180000}])");await wait();await ev('window.__pmfResume()');await wait();assert.deepEqual(await ev('[S.alarms.z.on,S.alarms.z2.on]'),[false,true]);
  // Spracheingabe: Sätze kommen an; ohne Erlaubnis erscheint der Hinweis auf die Einstellungen
  await ev('openAgent(true)');assert.equal((await sent('startListening')).pop()[1],'de-DE');await p.evaluate(()=>{__pmfVoice.listening();__pmfVoice.partial('Timer fünf');__pmfVoice.final('Timer fünf Minuten Tee');__pmfVoice.end('stopped')});await wait(300);assert(await ev("Object.values(S.timers).some(t=>/Tee/.test(t.label))"),'Timer per Sprache');await ev("$('#agClose').click()");
  await ev('openAgent(true)');await p.evaluate(()=>__pmfVoice.end('no_permission'));await wait();await clean('mikro');assert.match(await p.innerText('body'),/Einstellungen deines Geräts/);await ev("$('#agClose').click()");
  // Voreinstellungen: iPad an der Wand bleibt an und dunkelt ab, das iPhone nicht
  assert.deepEqual(await ev("[O('iosAwake'),OMAP.dayDim.def,O('nightLight'),FACE_OK,HAS_UPD,HAS_APPS,HAS_OFF]"),[pad,pad,pad?1:0,false,false,false,false]);assert.equal((await sent('keepScreenOn')).pop()[1],pad);
  // Daten liegen sofort in der Datei
  assert(await p.evaluate(()=>JSON.parse(localStorage.getItem('file')).members.an.name==='Anna'));assert.deepEqual(err,[]);
  await c.close();console.log('✓',name)}
await b.close()})().catch(e=>{console.error(e);process.exit(1)});
