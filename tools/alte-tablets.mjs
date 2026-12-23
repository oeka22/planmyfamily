/* Baut aus index.html die Fassung für alte Tablets (Android 7, Variante „alt“).
   Alte Browser-Bausteine (WebView) kennen neue JavaScript- und CSS-Schreibweisen nicht: Das JavaScript wird mit esbuild
   umgeschrieben, für CSS werden Ersatzwerte ergänzt. index.html selbst bleibt die einzige Quelle.
   Aufruf: node tools/alte-tablets.mjs [Zielordner]   (Standard: android/app/src/alt/assets/www) */
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import {dirname,join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {transformSync} from 'esbuild';

const root=join(dirname(fileURLToPath(import.meta.url)),'..'),out=process.argv[2]||join(root,'android/app/src/alt/assets/www');
const TARGET='chrome58';
const lower=js=>transformSync(js,{loader:'js',target:TARGET,charset:'utf8',legalComments:'inline'}).code.replace(/<\/script/gi,'<\\/script');

/* Ersatzwert für clamp()/min() bei einem 1280×800-Tablet; cqi = Breite eines Ruhebild-Widgets (etwa 560 px) */
const px=v=>{const m=/^(-?[\d.]+)(px|vw|vh|dvh|cqi|%)$/.exec(v.trim());if(!m)return null;return m[2]==='%'?Infinity:+m[1]*({px:1,vw:12.8,vh:8,dvh:8,cqi:5.6})[m[2]]};
const fixed=v=>v.replace(/var\(--cq,34cqi\)/g,'34cqi')
  .replace(/clamp\(([^(),]+),([^(),]+),([^(),]+)\)/g,(a,lo,mid,hi)=>{const [l,m,h]=[lo,mid,hi].map(px);if([l,m,h].includes(null))throw new Error('Kein Ersatzwert für '+a);return Math.round(Math.max(l,Math.min(m,h)))+'px'})
  .replace(/(?<![\w-])min\(([^(),]+),([^(),]+)\)/g,(a,x,y)=>{const [p,q]=[x,y].map(px);if(p===null||q===null)throw new Error('Kein Ersatzwert für '+a);return Math.min(p,q)+'px'})
  .replace(/color-mix\(in srgb,var\(--c\) \d+%,transparent\)/g,'var(--c)').replace(/color-mix\(in srgb,var\(--c\) \d+%,var\(--card\)\)/g,'var(--soft)').replace(/color-mix\(in srgb,#e03131 16%,var\(--card\)\)/g,'rgba(224,49,49,.16)')
  .replace(/([\d.]+)dvh/g,'$1vh');
/* Android 7 kennt nur Emojis bis 2016. Neuere (z. B. Zahn, Wäschekorb, Besen) bringt die App als kleine Schrift mit: tools/emoji-alt.ttf.
   Neues Emoji in index.html: hier ergänzen und die Schrift neu erzeugen (fonttools), z. B.
   pyftsubset NotoColorEmoji.ttf --unicodes=1F963,1F964,… --layout-features= --output-file=tools/emoji-alt.ttf */
const EMOJI=[...'🥣🥤🥦🥩🥫🦷🧊🧴🧸🧹🧺🧽🪴🛝'];
const TOO_NEW=/[\u{1f6d3}-\u{1f6df}\u{1f6f7}-\u{1f6ff}\u{1f7e0}-\u{1f7ff}\u{1f900}-\u{1f90f}\u{1f91f}\u{1f928}-\u{1f92f}\u{1f931}\u{1f932}\u{1f93f}\u{1f94c}-\u{1f94f}\u{1f95f}-\u{1f97f}\u{1f992}-\u{1f9bf}\u{1f9c1}-\u{1faff}]/gu;
const FAM='PMFEmoji',withEmoji=s=>s.replace(/font-family:(?=[A-Z"'])/g,`font-family:${FAM},`).replace(/(font:[\d.]+px\/[\d.]+ )/g,`$1${FAM},`);
const NEW=/clamp\(|(?<![\w-])min\(|color-mix\(|[\d.](cqi|dvh)/;
const need=v=>[[/clamp\(/,'(width:clamp(1px,2px,3px))'],[/(?<![\w-])min\(/,'(width:min(1px,2px))'],[/color-mix\(/,'(color:color-mix(in srgb,red 10%,blue))'],[/cqi/,'(width:1cqi)'],[/dvh/,'(height:1dvh)']].filter(([r])=>r.test(v)).map(([,c])=>`(not ${c})`).join(' or ');

function css(src){
  let s=src.replace(/(?<![\w-])inset:0/g,'top:0;right:0;bottom:0;left:0').replace(/justify-content:safe center/g,'justify-content:center;$&').replace(/overflow-wrap:anywhere/g,'word-break:break-word;$&');
  let extra='';
  const plain=s.replace(/\/\*[\s\S]*?\*\//g,'').replace(/@container[^{]*\{(?:[^{}]*\{[^{}]*\})*\s*\}/g,'');
  for(const [,sel0,body] of plain.matchAll(/([^{}]+)\{([^{}]*)\}/g)){const sel=sel0.trim();if(sel.startsWith('@')||/^(from|to|[\d.%,\s]+)$/.test(sel))continue;
    for(const d of body.split(';')){const i=d.indexOf(':');if(i>0&&NEW.test(d.slice(i+1)))extra+=`@supports ${need(d)}{${sel}{${d.slice(0,i).trim()}:${fixed(d.slice(i+1))}}}\n`}
    /* Abstände in Flex-Reihen (gap) gibt es erst ab Chrome 84 */
    const gap=/(?:^|;)\s*gap:([^;]+)/.exec(body)?.[1];
    if(gap&&/display:(inline-)?flex/.test(body)){const g=fixed(gap).trim().split(' ').pop(),col=/flex-direction:column/.test(body),each=x=>sel.split(',').map(q=>`html.nogap ${q.trim().replace(/^html/,'')}>${x}`).join(',');
      extra+=col?`${each('*+*')}{margin-top:${fixed(gap).trim().split(' ')[0]}}\n`:/flex-wrap:wrap/.test(body)?`${each('*')}{margin-right:${g};margin-bottom:${fixed(gap).trim().split(' ')[0]}}\n`:`${each('*+*')}{margin-left:${g}}\n`}
  }
  /* light-dark() gibt es erst ab Chrome 123, Android 7 endet bei 119: helle und dunkle Farben getrennt ausschreiben */
  const pairs=[...plain.matchAll(/(--[\w-]+):light-dark\(([^(),]+),([^(),]+)\)/g)];if((plain.match(/light-dark\(/g)||[]).length!==pairs.length)throw new Error('light-dark() nur als Farbvariable in :root vorgesehen');
  if(pairs.length){const set=i=>pairs.map(m=>`${m[1]}:${m[i]}`).join(';');extra+=`@supports not (color:light-dark(red,red)){:root{${set(2)}}@media(prefers-color-scheme:dark){:root:not([data-theme=light]){${set(3)}}}:root[data-theme=dark]{${set(3)}}}\n`}
  /* Schmale Personen-Spalten: statt nach Spaltenbreite nach Bildschirmbreite */
  for(const [,w,rules] of s.matchAll(/@container \(max-width:(190|140)px\)\{((?:[^{}]*\{[^{}]*\})*)\s*\}/g))extra+=`@supports not (container-type:inline-size){@media(max-width:${w==='190'?1100:700}px){${rules}}}\n`;
  s=s.replace(/(display:grid[^{}]*?;)gap:([^;}]+)/g,(a,p,g)=>NEW.test(g)?a:`${p}grid-gap:${g};gap:${g}`);
  return s+'\n/* Ersatzwerte für alte Tablets */\n'+extra}
/* style="…" im HTML: Ersatzwert vor den neuen Wert setzen */
const inline=s=>s.replace(/([a-z-]+):([^;:{}"'`]*(?:clamp\(|(?<![\w-])min\(|color-mix\()[^;{}"'`]*)/g,(a,p,v)=>`${p}:${fixed(v)};${a}`);

const PRE=`<script>
/* Fassung für alte Tablets: fehlende Browser-Funktionen nachrüsten (bewusst in altem JavaScript) */
(function(){
var d=document.documentElement,v=+(/Chrom(?:e|ium)\\/(\\d+)/.exec(navigator.userAgent)||[0,0])[1],shown=false;
function old(){if(shown)return;shown=true;var b=document.createElement('div');b.id='altWeb';b.setAttribute('style','position:fixed;left:0;right:0;bottom:0;z-index:999;background:#fff;color:#222;padding:18px 22px;font:18px sans-serif;border-top:6px solid #e03131');
 b.innerHTML='<b>Dieses Tablet braucht ein Update.</b><br>Bitte im Play Store \\u201eAndroid System WebView\\u201c und \\u201eChrome\\u201c aktualisieren und PlanMyFamily neu starten. (Version '+v+')';b.onclick=function(){b.parentNode.removeChild(b)};(document.body||d).appendChild(b)}
if(v&&v<60)addEventListener('DOMContentLoaded',old);
addEventListener('error',function(e){if(!window.__pmfTest&&e.error)old()});
if(!Object.fromEntries)Object.fromEntries=function(l){var o={};Array.from(l).forEach(function(x){o[x[0]]=x[1]});return o};
if(!Array.prototype.flatMap)Object.defineProperty(Array.prototype,'flatMap',{configurable:true,writable:true,value:function(f,t){return Array.prototype.concat.apply([],this.map(f,t))}});
if(!Array.prototype.flat)Object.defineProperty(Array.prototype,'flat',{configurable:true,writable:true,value:function(){return Array.prototype.concat.apply([],this)}});
/* Welcher Knopf ein Formular abschickt: Ohne das würde „Abbrechen“ speichern */
if(!('SubmitEvent' in window)){var last=null;addEventListener('click',function(e){last=e.target.closest?e.target.closest('button,input[type=submit]'):null;setTimeout(function(){last=null},0)},true);
 Object.defineProperty(Event.prototype,'submitter',{configurable:true,get:function(){return this.type==='submit'?last:undefined}})}
var t=document.createElement('div');t.style.cssText='display:flex;flex-direction:column;row-gap:1px;position:absolute;visibility:hidden';t.appendChild(document.createElement('i'));t.appendChild(document.createElement('i'));d.appendChild(t);if(t.scrollHeight!==1)d.className+=' nogap';d.removeChild(t);
})();
</script>
<style>
html.nogap [style*="display:flex"][style*="gap:"]>*+*{margin-left:8px}
html.nogap [style*="flex-direction:column"][style*="gap:"]>*+*{margin-left:0;margin-top:6px}
html.nogap dialog form>*,html.nogap .list>*{flex-shrink:0}
html.nogap #micFab svg,html.nogap #agMic svg,html.nogap .fmic svg{display:block;margin:auto}
@supports not (aspect-ratio:1){#fdlg .fv{width:260px!important;height:260px}}
</style>
`;
let html=readFileSync(join(root,'index.html'),'utf8'),scripts=0,styles=0;
const missing=[...new Set(html.match(TOO_NEW))].filter(e=>!EMOJI.includes(e));if(missing.length)throw new Error('Emoji für Android 7 fehlt in tools/emoji-alt.ttf: '+missing.join(' '));
html=html.replace(/<style>([\s\S]*?)<\/style>|<script>([\s\S]*?)<\/script>/g,(a,c,j)=>{if(c!==undefined){styles++;return`<style>${withEmoji(css(c))}</style>`}scripts++;return`<script>${lower(withEmoji(inline(j)))}</script>`});
if(!scripts||!styles||!html.includes('<style>'))throw new Error('index.html hat einen unerwarteten Aufbau');
const face=`<style>@font-face{font-family:${FAM};src:url(data:font/ttf;base64,${readFileSync(join(root,'tools/emoji-alt.ttf')).toString('base64')});unicode-range:${EMOJI.map(e=>'U+'+e.codePointAt(0).toString(16)).join(',')}}</style>\n`;
html=html.replace('<style>',()=>face+PRE+'<style>');
mkdirSync(join(out,'face'),{recursive:true});writeFileSync(join(out,'index.html'),html);
writeFileSync(join(out,'face/face-api.js'),lower(readFileSync(join(root,'face/face-api.js'),'utf8')));
console.log(`Fassung für alte Tablets: ${out} (${Math.round(html.length/1024)} KB)`);
