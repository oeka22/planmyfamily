/* Neuestes passendes Gerät und System für den Simulator: xcrun simctl list -j | node geraet.mjs "iPhone \d+ Pro Max"  → Gerätetyp, System.
   Nicht jedes System unterstützt jedes Gerät, darum zählt nur ein System, das ein passendes Gerät kennt. */
import {readFileSync} from 'node:fs';
const l=JSON.parse(readFileSync(0,'utf8')),re=new RegExp('^'+process.argv[2]),cmp=(a,b)=>a.localeCompare(b,'en',{numeric:true});
const fit=l.runtimes.filter(r=>r.isAvailable&&r.identifier.includes('.iOS-')).map(r=>({r,d:(r.supportedDeviceTypes||[]).filter(d=>re.test(d.name)).sort((a,b)=>cmp(a.name,b.name)).pop()})).filter(x=>x.d).sort((a,b)=>cmp(a.r.version,b.r.version)).pop();
if(!fit){console.error('Kein Gerät '+re+' in: '+l.runtimes.map(r=>r.name+' ['+(r.supportedDeviceTypes||[]).map(d=>d.name).join(', ')+']').join('; '));process.exit(1)}
console.log(fit.d.identifier,fit.r.identifier);
