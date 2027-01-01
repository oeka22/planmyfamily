/* Neuestes passendes Gerät und System für den Simulator: xcrun simctl list -j | node geraet.mjs "iPhone \d+ Pro Max"  → Gerätetyp, System */
import {readFileSync} from 'node:fs';
const l=JSON.parse(readFileSync(0,'utf8')),re=new RegExp('^'+process.argv[2]),cmp=(a,b)=>a.localeCompare(b,'en',{numeric:true});
const rt=l.runtimes.filter(r=>r.isAvailable&&r.identifier.includes('.iOS-')).sort((a,b)=>cmp(a.version,b.version)).pop();
const dt=(rt.supportedDeviceTypes||l.devicetypes).filter(d=>re.test(d.name)).sort((a,b)=>cmp(a.name,b.name)).pop();
if(!dt){console.error('Kein Gerät '+re+' in: '+(rt.supportedDeviceTypes||l.devicetypes).map(d=>d.name).join(', '));process.exit(1)}
console.log(dt.identifier,rt.identifier);
