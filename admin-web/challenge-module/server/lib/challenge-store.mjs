import {createHash} from 'node:crypto';
import {PROTOCOL,validCode} from './challenge-engine.mjs';
// Purpose-specific key space; room and demo inventory expire together. No persistent or purchased balance.
const prefix='nte:{challenge-pilot-v151}:';
export const ROOM_TTL_SECONDS=1800;
export const ROOM_CAS=`
local raw=redis.call('GET',KEYS[1])
local expected=tonumber(ARGV[1])
if not expected then return 0 end
if not raw then
 if expected~=0 then return 0 end
else
 local valid, current=pcall(cjson.decode,raw)
 if not valid or current.revision~=expected or current.protocol~=151 then return 0 end
end
redis.call('SET',KEYS[1],ARGV[2],'EX',ARGV[3])
return 1
`;
export const QUOTA=`
for i=1,#KEYS do
 local n=tonumber(redis.call('GET',KEYS[i]) or '0')
 if not n or n<0 or n>=tonumber(ARGV[i]) then return 0 end
end
for i=1,#KEYS do
 local n=redis.call('INCR',KEYS[i])
 if n==1 then redis.call('EXPIRE',KEYS[i],ARGV[#KEYS+i]) end
end
return 1
`;
const hash=s=>createHash('sha256').update(s).digest('hex');
export function roomCodeFor(uid,id){return hash('nte-challenge-v151:'+uid+':'+id).slice(0,12).toUpperCase()}
export function createChallengeStore({url=process.env.KV_REST_API_URL,token=process.env.KV_REST_API_TOKEN,fetchImpl=fetch}={}){
 let u;try{u=new URL(url)}catch{throw Error('STORE_UNAVAILABLE')}
 if(u.protocol!=='https:'||!u.hostname.endsWith('.upstash.io')||u.username||u.password||u.port||u.pathname!=='/'||u.search||u.hash||typeof token!=='string'||token.length<16||token.length>4096||/\s/.test(token))throw Error('STORE_UNAVAILABLE');
 async function cmd(command){
  const res=await fetchImpl(u.href,{method:'POST',redirect:'error',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(command),signal:AbortSignal.timeout(6500)});
  if(!res?.ok)throw Error('STORE_UNAVAILABLE');const data=await res.json();if(data?.error||!Object.hasOwn(data??{},'result'))throw Error('STORE_UNAVAILABLE');return data.result;
 }
 function key(code){if(!validCode(code))throw Error('BAD_CODE');return prefix+'room:'+code}
 return {
  async read(code){
   const raw=await cmd(['GET',key(code)]);if(raw===null)return null;
   if(typeof raw!=='string'||Buffer.byteLength(raw)>160000)throw Error('STORE_INVALID');
   const s=JSON.parse(raw);if(s.protocol!==PROTOCOL||s.code!==code||!Number.isSafeInteger(s.revision)||!Array.isArray(s.players)||!Array.isArray(s.ops))throw Error('STORE_INVALID');return s;
  },
  async write(code,revision,s){
   const raw=JSON.stringify(s);if(s.protocol!==PROTOCOL||s.code!==code||s.revision!==revision+1||Buffer.byteLength(raw)>160000)throw Error('STORE_INVALID');
   const result=await cmd(['EVAL',ROOM_CAS,1,key(code),revision,raw,ROOM_TTL_SECONDS]);if(![0,1].includes(result))throw Error('STORE_INVALID');return result===1;
  },
  async quota(uid,create=false){
   const h=hash(uid),keys=[prefix+'q:'+h,prefix+'q:global'],limits=[90,900],ttl=[60,60];
   if(create){keys.push(prefix+'create:'+h,prefix+'create:global');limits.push(8,100);ttl.push(3600,3600)}
   return (await cmd(['EVAL',QUOTA,keys.length,...keys,...limits,...ttl]))===1;
  }
 };
}
