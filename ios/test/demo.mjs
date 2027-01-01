/* Erfundene Familie „Sommer“ für Tests und für die Bilder im App Store. Nie echte Familiendaten verwenden.
   Aufruf: node ios/test/demo.mjs [landscape|portrait|auto]  → JSON für PMF_SEED */
import {fileURLToPath} from 'node:url';
const pad=n=>String(n).padStart(2,'0'),day=n=>{const d=new Date();d.setDate(d.getDate()+n);return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate())};
const D=day(0),by=(l,f)=>Object.fromEntries(l.map((x,i)=>[f+i,x])),T=(title,icon,who,routine,done=[],o={})=>({title,icon,who,routine,repeat:'daily',points:1,start:'2026-01-01',done:Object.fromEntries(done.map(w=>[D+'|'+w,1])),...o});
const M=(name,birth,role,color,order)=>({name,birth,role,color,order,today:true});
export const demo=(orient='auto',dev={})=>({'fh.dev':{idle:0,vSpeak:false,dayDim:false,orient,...dev},'fh.data':{rev:1,
  members:{an:M('Anna','1986-04-12','eltern','#e64980',0),to:M('Tom','1984-09-03','eltern','#3b82f6',1),le:M('Lea','2012-06-21','kind','#9c36b5',2),be:M('Ben','2015-02-08','kind','#f08c00',3),ma:M('Max','2018-10-30','kind','#12b886',4)},
  tasks:by([T('Zähne putzen','🦷',['le','be','ma'],'morning',['le','be']),T('Bett machen','🛏️',['le','be','ma'],'morning',['be']),T('Hausaufgaben','📚',['le','be','ma'],'day',['le'],{points:2}),T('Spülmaschine ausräumen','🍽️',['le','be'],'day',[],{rotate:true,points:2}),T('Blumen gießen','🪴',['an'],'day'),T('Wocheneinkauf','🛒',['to'],'day',['to']),T('Ranzen packen','🎒',['be','ma'],'evening'),T('Lesen','📖',['an','le','ma'],'evening')],'t'),
  events:by([['Fußballtraining',0,'17:00','18:30',['be']],['Zahnarzt',1,'15:00','15:45',['ma']],['Klavierstunde',1,'16:30','17:15',['le']],['Elternabend',2,'19:30','21:00',['an','to']],['Oma kommt zu Besuch',3,'11:00','14:00',[]],['Kino',4,'18:00','20:30',[]]].map(([title,d,start,end,who])=>({title,date:day(d),start,end,who})),'e'),
  alarms:{a1:{time:'06:30',label:'Aufstehen',days:[1,2,3,4,5],on:true}},timers:{},
  shop:by([['Milch','2'],['Äpfel',''],['Brot',''],['Nudeln','3']].map(([title,qty])=>({title,qty,done:false,cat:{Milch:'milch',Äpfel:'obst',Brot:'brot',Nudeln:'vorrat'}[title]})),'s'),
  meals:Object.fromEntries([['Nudelauflauf',0],['Gemüsesuppe',1],['Pizza selbst gemacht',2],['Ofenkartoffeln',3]].map(([title,d])=>[day(d)+'_abend',{date:day(d),slot:'abend',title,ingredients:[]}])),
  notes:by([{text:'Bin um 18 Uhr zurück',by:'an',color:'gelb',pinned:true},{text:'Viel Glück bei Mathe, Lea!',by:'to',color:'rosa',pinned:true},{text:'Turnbeutel nicht vergessen',by:'an',color:'blau',pinned:true}].map((x,i)=>({...x,at:Date.now()-i*6e5})),'n'),
  config:{main:{family:'Sommer',ui:{prOn:false}}}}});
if(process.argv[1]===fileURLToPath(import.meta.url))console.log(JSON.stringify(demo(process.argv[2])));
