/* ====== iOS-App: Meldungen vorplanen ======
   iOS hält die App im Hintergrund an, dort klingelt also nichts von selbst. Darum bekommt das System beim Verlassen (und
   einmal pro Minute) eine Liste der nächsten Wecker, Timer, Aufgaben-Erinnerungen, Termine und Gebetszeiten und meldet sie pünktlich. */
const L10=(k,v)=>L(k,v); // in iosPlan() heißt die Liste L
function iosPlan(){const now=Date.now(),L=[],t0=new Date(),add=(at,kind,id,title,sub)=>{if(at>now+1500)L.push({at,kind,id,title:String(title),sub:String(sub||''),alarm:kind==='a'||kind==='t'||kind==='d'})};
  if(!O('nSystem'))return L;
  if(O('ring')){Object.values(S.timers).forEach(t=>{if(t.end)add(t.end,'t',t.id,t.label||'Timer abgelaufen',t.who?'für '+(mem(t.who)?.name||''):'Die Zeit ist um.')})}
  for(let i=0;i<8;i++){const d=addD(new Date(t0.getFullYear(),t0.getMonth(),t0.getDate()),i),at=(t,min=0)=>{const [h,m]=String(t).split(':').map(Number),x=new Date(d);x.setHours(h,(m||0)-min,0,0);return x.getTime()};
    if(O('ring'))Object.values(S.alarms).forEach(a=>{if(!a.on||!a.time||(a.days?.length?!a.days.includes(d.getDay()):i>1||L.some(x=>x.kind==='a'&&x.id===a.id)))return;add(at(a.time),'a',a.id,a.label||'Wecker',(a.who?(mem(a.who)?.name||'')+' · ':'')+a.time)});
    /* Nur 3 Tage im Voraus, damit tägliche Aufgaben die übrigen Meldungen nicht verdrängen */
    if(i<3&&O('tRem'))Object.values(S.tasks).forEach(t=>{const l=dueOf(t)?remOf(t):[],who=l.length?dueWho(t,d):[];if(who.length)l.forEach(r=>add(dueAt(t,d)-r*60000,'d',t.id,`${r===60?L10('due.h'):L10('due.m',{n:r})}: ${t.title}`,L10('due.by',{t:dueOf(t)})+' · '+byOrder(who).map(m=>mem(m).name).join(', ')))});
    const r=+O('aRemind');eventsOn(d).forEach(e=>{if(!e.start)return;const who=e.who?.length?' · '+e.who.map(w=>mem(w)?.name).join(', '):'';if(r)add(at(e.start,r),'e',e.id,`In ${r} Minuten: ${e.title}`,e.start+who);add(at(e.start),'e',e.id,`Jetzt: ${e.title}`,e.start+who)});
    if(O('prOn')){const pt=prayerTimes(d),place=O('prMosque')||O('prCity');PKEYS.forEach(k=>{const a=prAl(k),jum=k==='dhuhr'&&d.getDay()===5,tm=jum&&O('prJumua')||pt[k],nm=pName(jum?'jumua':k);
      if(a.on&&O('prAlarmDev'))add(at(tm,+a.before||0),'p',k,(+a.before?`In ${a.before} Min.: `:'')+`${nm} · ${tm}`,place);
      if(k!=='sunrise'&&O('prNotify')&&!(a.on&&O('prAlarmDev')&&!+a.before))add(at(tm),'p',k,`${nm} · ${tm}`,place)})}}
  return L.sort((a,b)=>a.at-b.at).slice(0,60)}
let iosLast='';
function iosSend(){try{iosMissed();const L=iosPlan(),j=JSON.stringify(L);if(j===iosLast)return;iosLast=j;LS.set('iosPlan',L.filter(x=>x.kind==='a').map(({at,id})=>({at,id})));NATIVE.schedule(j)}catch(e){console.error(e)}}
/* Einmaliger Wecker, der klingelte, während die App zu war: ausschalten, sonst klingelt er morgen noch einmal */
function iosMissed(){const P=LS.get('iosPlan',[])||[],old=P.filter(x=>x.at<Date.now()-60000);if(!old.length)return;LS.set('iosPlan',P.filter(x=>!old.includes(x)));old.forEach(({at,id})=>{const a=S.alarms[id];if(a?.on&&!a.days?.length&&a.time===hm(new Date(at)))Store.set('alarms',id,{...a,on:false})})}
let iosAwakeOn=null;
function iosTick(){const on=!!O('iosAwake');if(on!==iosAwakeOn){iosAwakeOn=on;NATIVE.keepScreenOn(on)}if(new Date().getSeconds()===50)iosSend()}
{const stop=window.__pmfStop,resume=window.__pmfResume;
  window.__pmfStop=()=>{stop?.();iosSend()};
  window.__pmfResume=()=>{resume();iosMissed()}}
document.addEventListener('visibilitychange',()=>{if(document.hidden)iosSend()});
setInterval(iosTick,1000);

