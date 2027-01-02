// Zertifikat und Profil bei Apple anlegen (App Store Connect API): node apple.mjs <Ordner>. Nur für hochladen.sh.
// Warum nicht Apples „Cloud Signing“: Steht im Namen des Kontos ein Umlaut, wird die Unterschrift ungültig und Apple lehnt
// die App mit „Invalid Signature“ ab (https://developer.apple.com/forums/thread/848968). Ein normales Zertifikat geht.
// Der private Schlüssel entsteht bei jedem Lauf neu. Deshalb werden hier das Profil „PlanMyFamily GitHub“ und das Zertifikat des
// letzten Laufs ersetzt. Andere Zertifikate und Profile bleiben unberührt. Bereits hochgeladene Versionen laufen weiter.
import {createPrivateKey,sign} from 'node:crypto';
import {readFileSync,writeFileSync} from 'node:fs';
import {join} from 'node:path';
const dir=process.argv[2],NAME='PlanMyFamily GitHub',APP='de.planmyfamily.app',E=process.env;
const b=x=>Buffer.from(x).toString('base64url');
function token(){const t=Math.floor(Date.now()/1000),h=b(JSON.stringify({alg:'ES256',kid:E.ASC_KEY_ID.trim(),typ:'JWT'}))+'.'+b(JSON.stringify({iss:E.ASC_ISSUER_ID.trim(),iat:t,exp:t+600,aud:'appstoreconnect-v1'}));
  return h+'.'+sign('sha256',Buffer.from(h),{key:createPrivateKey(E.ASC_KEY),dsaEncoding:'ieee-p1363'}).toString('base64url')}
async function api(method,path,data){const r=await fetch('https://api.appstoreconnect.apple.com/v1/'+path,{method,headers:{authorization:'Bearer '+token(),'content-type':'application/json'},body:data&&JSON.stringify({data})});
  if(r.status===204)return null;const j=await r.json().catch(()=>({}));
  if(!r.ok)throw new Error(`Apple antwortet auf ${method} ${path.split('?')[0]} mit ${r.status}: ${(j.errors||[]).map(e=>e.title+' '+e.detail).join(' | ')}`);return j.data}
try{
  const app=(await api('GET',`bundleIds?limit=200&filter[identifier]=${APP}`)).find(x=>x.attributes.identifier===APP);
  if(!app)throw new Error(`Die App-Kennung ${APP} fehlt bei Apple (Certificates, Identifiers & Profiles → Identifiers)`);
  for(const p of await api('GET',`profiles?limit=200&filter[name]=${encodeURIComponent(NAME)}`)){if(p.attributes.name!==NAME)continue;
    const old=await api('GET',`profiles/${p.id}/certificates`);await api('DELETE','profiles/'+p.id);for(const c of old)await api('DELETE','certificates/'+c.id)}
  const cert=await api('POST','certificates',{type:'certificates',attributes:{certificateType:'DISTRIBUTION',csrContent:readFileSync(join(dir,'csr.pem'),'utf8')}});
  writeFileSync(join(dir,'cert.cer'),Buffer.from(cert.attributes.certificateContent,'base64'));
  let prof;try{prof=await api('POST','profiles',{type:'profiles',attributes:{name:NAME,profileType:'IOS_APP_STORE'},relationships:{bundleId:{data:{type:'bundleIds',id:app.id}},certificates:{data:[{type:'certificates',id:cert.id}]}}})}
  catch(e){await api('DELETE','certificates/'+cert.id);throw e}
  writeFileSync(join(dir,'app.mobileprovision'),Buffer.from(prof.attributes.profileContent,'base64'));writeFileSync(join(dir,'uuid'),prof.attributes.uuid);
}catch(e){console.log('::error::'+e.message);process.exit(1)}
