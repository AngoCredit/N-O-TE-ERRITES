import {emptyCatalog,validCatalog,MAX_BYTES} from './campaign-core.mjs';
function redisConfig(env=process.env){
 const kv=env.KV_REST_API_URL!==undefined||env.KV_REST_API_TOKEN!==undefined;
 const url=kv?env.KV_REST_API_URL:env.UPSTASH_REDIS_REST_URL;
 const token=kv?env.KV_REST_API_TOKEN:env.UPSTASH_REDIS_REST_TOKEN;
 return {url,token};
}
const KEY='nte:{campaigns-v1}:catalog';
export const CAS=`
local raw=redis.call('GET',KEYS[1])
local revision=0
if raw then
 local current=cjson.decode(raw)
 revision=current.revision
end
if revision~=tonumber(ARGV[1]) then return 0 end
redis.call('SET',KEYS[1],ARGV[2])
return 1
`;
export function createCampaignStore({url,token,fetchImpl=fetch}={}){
 if(url===undefined&&token===undefined)({url,token}=redisConfig());
 let u;try{u=new URL(url)}catch{throw Error('STORE_UNAVAILABLE')}
 if(u.protocol!=='https:'||!u.hostname.endsWith('.upstash.io')||u.username||u.password||u.port||u.pathname!=='/'||u.search||u.hash||typeof token!=='string'||token.length<16||token.length>4096||/\s/.test(token))throw Error('STORE_UNAVAILABLE');
 async function call(command){
  const res=await fetchImpl(u.href,{method:'POST',redirect:'error',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(command),signal:AbortSignal.timeout(6000)});
  if(!res?.ok)throw Error('STORE_UNAVAILABLE');
  const payload=await res.json();if(payload?.error||!Object.hasOwn(payload??{},'result'))throw Error('STORE_UNAVAILABLE');
  return payload.result;
 }
 return {
  async read(){const raw=await call(['GET',KEY]);if(raw===null)return emptyCatalog();if(typeof raw!=='string'||Buffer.byteLength(raw)>MAX_BYTES)throw Error('STORE_INVALID');const c=JSON.parse(raw);if(!validCatalog(c))throw Error('STORE_INVALID');return c;},
  async write(revision,next){if(next.revision!==revision+1||!validCatalog(next))throw Error('STORE_INVALID');return (await call(['EVAL',CAS,1,KEY,revision,JSON.stringify(next)]))===1;}
 };
}
