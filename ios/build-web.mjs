/* Baut aus index.html die Fassung für iPhone und iPad. index.html bleibt die einzige Quelle; hier stehen nur die
   Unterschiede: Texte ohne Android und Claude (Apple lehnt Hinweise auf andere Systeme ab, Richtlinie 2.3.10), neutrale
   Beispielnamen, keine Kamera-Gesichtserkennung, vorgeplante Meldungen (web/ios.js) sowie Schriften und
   Supabase-Programm aus der App statt aus dem Internet.
   Findet das Skript einen Text nicht mehr, bricht es ab: Dann wurde er in index.html geändert und muss hier angepasst werden.
   Aufruf: node ios/build-web.mjs [Zielordner]   (Standard: ios/www; braucht die Pakete aus ios/package.json) */
import {readFileSync,writeFileSync,mkdirSync,copyFileSync,rmSync} from 'node:fs';
import {dirname,join} from 'node:path';
import {fileURLToPath} from 'node:url';

const here=dirname(fileURLToPath(import.meta.url)),out=process.argv[2]||join(here,'www'),mod=join(here,'node_modules');
let html=readFileSync(join(here,'../index.html'),'utf8');
const rep=(a,b,all)=>{const n=html.split(a).length-1;if(!n||(n>1&&!all))throw new Error(`Text ${n?n+'-mal':'nicht'} gefunden: ${a}`);html=html.split(a).join(b)};
/* Option verstecken: bleibt bekannt, erscheint aber nicht in den Einstellungen */
const hide=k=>{const re=new RegExp(`(\\['${k}','[^']*',)'\\w+'`);if(!re.test(html))throw new Error('Option fehlt: '+k);html=html.replace(re,"$1'hidden'")};

/* --- Technik --- */
rep("const NATIVE=window.AndroidPMF||null;","const NATIVE=window.AndroidPMF||null,IPAD=!!NATIVE?.isPad?.();");
rep("const FACE_OK=!isArtifact&&!!navigator.mediaDevices?.getUserMedia;","const FACE_OK=false;");
rep('https://cdn.jsdelivr.net/npm/@supabase/supabase-js@2.45.4/dist/umd/supabase.js','supabase.js',true);
html=html.replace(/<link rel="preconnect"[^>]*>\n/,'').replace(/<link href="https:\/\/fonts\.googleapis[^>]*>/,'<link href="fonts/fonts.css" rel="stylesheet">').replace(/<link rel="manifest"[^>]*>\n/,'').replace(/<meta name="claude:search"[^>]*>\n/,'');
if(/fonts\.googleapis|claude:search|rel="manifest"/.test(html))throw new Error('Kopf von index.html hat einen unerwarteten Aufbau');
rep("/* ====== Start ====== */",readFileSync(join(here,'web/ios.js'),'utf8')+"/* ====== Start ====== */");
rep("if(NATIVE){try{NATIVE.keepScreenOn(true)}catch{}setTimeout(","if(NATIVE){setTimeout(");
/* --- Einstellungen --- */
['vEngine','vVoice','vMode','mPrefs'].forEach(hide);
rep("['orient','Ausrichtung des Bildschirms','sel','auto'","['iosAwake','Bildschirm immer anlassen','bool',IPAD,null,'dev','Praktisch an der Wand oder in der Küche. Am iPhone besser aus, das schont den Akku'],\n  ['orient','Ausrichtung des Bildschirms','sel','auto'");
rep("['dayDim','Tagsüber automatisch abdunkeln','bool',true","['dayDim','Tagsüber automatisch abdunkeln','bool',IPAD");
rep("['nightLight','Bildschirmhelligkeit in der Nacht','sel',1","['nightLight','Bildschirmhelligkeit in der Nacht','sel',IPAD?1:0");
rep("'bool',false,null,'dev','Nur eigenständige Version; echte Push-Nachrichten bei geschlossener App folgen mit der Server-Funktion'","'bool',true,null,'dev','Wecker, Timer, Termine und Gebetszeiten melden sich auch, wenn PlanMyFamily zu ist. Steht der Stummschalter auf lautlos, bleibt die Meldung stumm'");
rep("'fam','In der Claude-Version per Websuche (zählt zu deinem Claude-Kontingent)'","'fam'");
rep("Dimmt die Beleuchtung des Tablets, solange nachts abgedunkelt ist. Gilt nicht bei „Beleuchtung abschalten“","Dimmt die Beleuchtung, solange nachts abgedunkelt ist");
rep("Stimmen mit „Natural“, „Online“ oder „Premium“ klingen am besten","Schönere Stimmen lädst du in den Einstellungen deines Geräts: Bedienungshilfen → Gesprochene Inhalte → Stimmen");
/* --- Texte --- */
rep("Foto-Scan gibt es in der Claude-Version. Hier kannst du den Plan von Hand eintragen.","Hier trägst du den Plan ein.");
rep("In den Android-Einstellungen → Apps → PlanMyFamily → Berechtigungen erlauben","Öffne die Einstellungen deines Geräts → Apps → PlanMyFamily → Kalender und erlaube den vollen Zugriff");
rep("'Bitte Mikrofon erlauben und noch einmal tippen'","'Bitte in den Einstellungen deines Geräts → Apps → PlanMyFamily Mikrofon und Spracherkennung erlauben'");
rep("Die Spracherkennung des Tablets darf das Mikrofon nicht benutzen.","Die Spracherkennung darf das Mikrofon nicht benutzen.");
rep("Die Sprache fehlt in der Spracherkennung des Tablets. Bitte die Google-App aktualisieren.","Die Spracherkennung versteht diese Sprache auf deinem Gerät nicht.");
rep("Auf diesem Tablet fehlt die Spracherkennung. Bitte die Google-App im Play Store installieren oder aktivieren.","Die Spracherkennung ist gerade nicht verfügbar. Bitte Internet prüfen und Siri & Diktat in den Einstellungen einschalten.");
rep("Die Spracherkennung des Tablets antwortet nicht.","Die Spracherkennung antwortet nicht.");
rep("Keine Spracherkennung gefunden – bitte die Google-App installieren oder aktivieren","Spracherkennung gerade nicht verfügbar");
rep("`„${i.service}“ darf das Mikrofon benutzen`:`„${i.service}“ darf das Mikrofon nicht benutzen – unten öffnen, dann Berechtigungen → Mikrofon einschalten`","'Spracherkennung ist erlaubt':'Spracherkennung ist nicht erlaubt – unten öffnen und einschalten'");
rep("Einstellungen von „${esc(i.service)}“ öffnen","Einstellungen öffnen");
rep("In der Android-App werden die Kalender der Google-Konten dieses Tablets direkt verwendet – keine Client-ID, keine Anmeldung. Neue Termine landen über das Tablet in Google.","PlanMyFamily zeigt die Kalender dieses Geräts, z. B. iCloud, Google oder Outlook. Weitere Konten fügst du in den Einstellungen deines Geräts unter Kalender hinzu.");
rep("Keine Kalender gefunden – ist auf dem Tablet ein Google-Konto angemeldet?","Keine Kalender gefunden.");
rep("Google-Kalender auswählen","Kalender auswählen");
rep('<div class="sec">Google Kalender</div>','<div class="sec">Kalender dieses Geräts</div>');
rep("'Google-Termine'","'Termine aus dem Gerätekalender'");
rep("Im Google-Kalender gespeichert","Im Kalender gespeichert");
rep("' · Google'","' · Kalender'");rep("'<small>Google</small>'","'<small>Kalender</small>'");
rep("Aus Google Kalender. Bearbeiten in Google$","Aus dem Kalender dieses Geräts. Bearbeiten in der Kalender-App$");
rep("In Google löschen</button>","Im Kalender löschen</button>");
rep("(Google-Termine bitte in Google löschen)","(Termine aus dem Gerätekalender bitte dort löschen)");
rep("'den Google Kalender'+(k?","'den Gerätekalender'+(k?");
rep(" Ruht, solange die Gesichtserkennung selbst beim Antippen erkennt","");
rep(" (wie bei AdhanClock)","");
/* Findmykids liest fremde Meldungen mit: auf iOS nicht möglich */
const cut=(from,to,keep='')=>{const a=html.indexOf(from),b=html.indexOf(to,a);if(a<0||b<0)throw new Error('Abschnitt nicht gefunden: '+from);html=html.slice(0,a)+keep+html.slice(b)};
cut('  ${NATIVE&&!(NATIVE.hasListenerFeature?.())?`<div class="note"><b>Findmykids direkt','  ${NATIVE&&NATIVE.hasListenerFeature?.()');
cut('  <details class="cfgd" data-sec="locF"','  <details class="cfgd" data-sec="locH"');
cut('   <div class="r2"><label class="l">Findmykids-Meldungen: Sensor','   <div class="tb"><button type="button" class="btn p" id="haSave">','<input id="haN" type="hidden" value=""><input id="haP" type="hidden" value="">\n');
rep("In der configuration.yaml muss deine Adresse erlaubt sein (siehe EINRICHTUNG.md, Abschnitt 8).","In der configuration.yaml muss unter „http: cors_allowed_origins:“ der Eintrag „pmf://app“ stehen.");
/* Beispiele, die ohne Internet-Assistent verstanden werden */
html=html.replace(/<div class="ex">Beispiele: .*?<\/div>/,'<div class="ex">Beispiele: „Timer 10 Minuten Nudeln“ · „Wecker um 6:30 an Schultagen“ · „Notiz von Anna: Bin um 18 Uhr zurück“ · „Termin morgen um 15 Uhr Zahnarzt für Ben“ · „Neue Aufgabe für Max: Zimmer aufräumen“ · „Dunkelmodus an“ · „Schrift größer“ · „Zeig den Kalender“ · „Ruhemodus“</div>');
rep(" oder „Plan uns Essen für nächste Woche“","");
/* iPhone: eine Person unter der anderen, iPad: so viele Spalten, wie lesbar nebeneinander passen; Kopfzeile ohne Überlappung */
rep("</style>\n</head>",`@media(max-width:600px){.cols.fit{grid-template-columns:minmax(0,1fr)!important}header{gap:6px}header h1{font-size:17px;flex:1;margin-right:-6px;hyphens:manual}.scroll table{table-layout:fixed}.scroll table th:first-child{width:46px}#sync{flex:none}#sync>span,#hAmb{display:none}header .btn{flex:none;white-space:nowrap;padding-left:10px!important;padding-right:10px!important}}@media(min-width:601px){.cols.fit{grid-template-columns:repeat(auto-fit,minmax(230px,1fr))!important}}.row .tx,.it .tx{overflow-wrap:break-word;hyphens:auto}\n</style>\n</head>`);
rep("border-spacing:6px;min-width:520px","border-spacing:6px");
/* iPadOS lässt Apps die Ausrichtung nicht mehr festhalten (TN3192) */
rep("Wie das Tablet an der Wand hängt – Ansichten passen sich an","Das iPad dreht das Bild mit dem Gerät. Fest bleibt es mit der Ausrichtungssperre im Kontrollzentrum.");
/* Datenschutz und Quellen: Apple verlangt die Erklärung auch in der App */
rep("case'data':return`","case'data':return`<div class=\"tb\"><a class=\"btn\" href=\"https://oeka22.github.io/planmyfamily/datenschutz.html\" target=\"_blank\" rel=\"noopener\">Datenschutzerklärung</a><a class=\"btn\" href=\"https://open-meteo.com/\" target=\"_blank\" rel=\"noopener\">Wetterdaten: Open-Meteo.com (CC BY 4.0)</a></div>");
/* Neutrale Namen statt der eigenen Familie */
for(const [a,b] of [['Özkan','Tom'],['Busra','Anna'],['Liya','Lea'],['Elyas','Ben'],['Emir','Max'],['Semá','Emma'],['Kalkan','Sommer'],['MCG','die Schule']])html=html.split(a).join(b);

/* --- Ausgabe --- */
rmSync(out,{recursive:true,force:true});mkdirSync(join(out,'fonts'),{recursive:true});
const FONTS=[['Nunito Sans','200 1000','@fontsource-variable/nunito-sans','nunito-sans-{s}-opsz-normal',['latin-ext','latin'],'opsz.css'],
  ...[500,600,700].map(w=>['Fredoka',w,'@fontsource/fredoka',`fredoka-{s}-${w}-normal`,['latin-ext','latin'],w+'.css']),
  ...[600,700].map(w=>['Caveat',w,'@fontsource/caveat',`caveat-{s}-${w}-normal`,['latin-ext','latin'],w+'.css']),
  ['Noto Naskh Arabic',500,'@fontsource/noto-naskh-arabic','noto-naskh-arabic-{s}-500-normal',['arabic'],'500.css']];
let css='';
for(const [fam,w,pkg,pat,sets,file] of FONTS){const src=readFileSync(join(mod,pkg,file),'utf8');
  for(const s of sets){const f=pat.replace('{s}',s)+'.woff2',block=src.split('@font-face').find(b=>b.includes(f)),range=/unicode-range:\s*([^;]+)/.exec(block||'')?.[1];if(!range)throw new Error('Schrift fehlt: '+f);
    copyFileSync(join(mod,pkg,'files',f),join(out,'fonts',f));css+=`@font-face{font-family:'${fam}';font-weight:${w};font-display:block;src:url(${f}) format('woff2');unicode-range:${range}}\n`}}
writeFileSync(join(out,'fonts/fonts.css'),css);
copyFileSync(join(mod,'@supabase/supabase-js/dist/umd/supabase.js'),join(out,'supabase.js'));
writeFileSync(join(out,'index.html'),html);
copyFileSync(join(here,'web/bridge.js'),join(out,'bridge.js'));

/* Weckton für Meldungen: 28 Sekunden Glocken, die lauter werden (iOS erlaubt höchstens 30 Sekunden) */
{const R=22050,N=R*28,b=Buffer.alloc(44+N*2);b.write('RIFF',0);b.writeUInt32LE(36+N*2,4);b.write('WAVEfmt ',8);b.writeUInt32LE(16,16);b.writeUInt16LE(1,20);b.writeUInt16LE(1,22);b.writeUInt32LE(R,24);b.writeUInt32LE(R*2,28);b.writeUInt16LE(2,32);b.writeUInt16LE(16,34);b.write('data',36);b.writeUInt32LE(N*2,40);
  const notes=[523.25,659.25,783.99,1046.5];for(let i=0;i<N;i++){const t=i/R,bar=t%2,vol=Math.min(1,.35+t/12);let v=0;notes.forEach((f,k)=>{const x=bar-k*.25;if(x>=0)v+=(Math.sin(2*Math.PI*f*x)+.25*Math.sin(2*Math.PI*f*2.76*x))*Math.exp(-3.2*x)*Math.min(1,x*200)});b.writeInt16LE(Math.round(Math.max(-1,Math.min(1,v*.4*vol))*32000),44+i*2)}
  writeFileSync(join(here,'App/wecker.wav'),b)}
console.log(`iOS-Fassung: ${out} (${Math.round(html.length/1024)} KB)`);
