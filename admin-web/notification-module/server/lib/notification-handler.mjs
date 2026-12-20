import {randomUUID} from 'node:crypto';
import {PROJECT_ID,validId,verifiedAdmin} from './model.mjs';
const uidOk=validId, idOk=x=>typeof x==='string'&&/^[a-f0-9-]{36}$/.test(x), tokenOk=x=>typeof x==='string'&&/^[A-Za-z0-9_:.\-]{32,4096}$/.test(x);
const res=(status,body)=>({status,body});
const clean=(s,max)=>typeof s==='string'&&s.trim().length>0&&s.length<=max&&!/[\x00-\x1f\x7f]/.test(s);
const exact=(b,keys)=>b&&typeof b==='object'&&!Array.isArray(b)&&Object.keys(b).length===keys.length&&keys.every(k=>Object.hasOwn(b,k));
function verifiedPlayer(t){return t?.aud===PROJECT_ID&&uidOk(t.uid)&&t.email_verified===true&&['google.com','facebook.com','password'].includes(t.firebase?.sign_in_provider);}
export function createNotificationHandler({verifyToken,isGamePlayer,store,send,getAdminUid=()=>process.env.ADMIN_UID,enabled=()=>process.env.NOTIFICATIONS_ENABLED==='true',now=()=>new Date().toISOString()}){
 return async({route,method,authorization,body})=>{
  const match=authorization?.match(/^Bearer ([A-Za-z0-9._-]{20,8192})$/);if(!match)return res(401,{error:'Sessão Firebase necessária.'});
  let t;try{t=await verifyToken(match[1]);}catch{return res(401,{error:'Sessão inválida ou expirada.'});}
  if(!t||t.aud!==PROJECT_ID||!uidOk(t.uid))return res(401,{error:'Sessão inválida.'});
  try{
   if(route==='device'){
    if(method!=='POST')return res(405,{error:'Método não permitido.'});
    if(!verifiedPlayer(t)||!(await isGamePlayer(t.uid)))return res(403,{error:'Conta de jogador não confirmada.'});
    if(!exact(body,['op','token','requestId'])||!['register','remove'].includes(body.op)||!tokenOk(body.token)||!idOk(body.requestId))return res(400,{error:'Dados do dispositivo inválidos.'});
    if(await store.deviceQuota(t.uid,body.requestId)!==1)return res(429,{error:'Limite de sincronização atingido.'});
    if(await store.register(t.uid,body.token,body.op==='remove')!==1)throw Error('STORE');
    return res(200,{ok:true});
   }
   if(route!=='admin')return res(404,{error:'Rota indisponível.'});
   if(!verifiedAdmin(t,getAdminUid()))return res(403,{error:'Conta sem autorização administrativa.'});
   if(method==='GET')return res(200,{enabled:enabled(),history:await store.history()});
   if(method!=='POST')return res(405,{error:'Método não permitido.'});
   // Read-only device check; no FCM request and no token exposed to the browser.
   if(body?.mode==='checkDevice'){
    if(!exact(body,['mode','uid','requestId'])||!uidOk(body.uid)||!idOk(body.requestId))return res(400,{error:'Jogador inválido.'});
    if(!(await isGamePlayer(body.uid)))return res(404,{error:'Jogador não encontrado.'});
    const rate=await store.reserve(t.uid,body.requestId,true);
    if(rate!==1)return res(rate===2?409:429,{error:'Limite de verificações atingido ou pedido repetido.'});
    const devices=await store.tokens(body.uid);
    return res(200,{registeredDevices:devices.length,enabled:enabled()});
   }
   if(!exact(body,['mode','audience','uid','title','message','category','requestId'])||!['validate','send'].includes(body.mode)||!['all','player'].includes(body.audience)||!['aviso','campanha','atualizacao','premio'].includes(body.category)||!clean(body.title,60)||!clean(body.message,180)||!idOk(body.requestId)||(body.audience==='all'?body.uid!==null:!uidOk(body.uid)))return res(400,{error:'Notificação inválida.'});
   const dry=body.mode==='validate';if(!dry&&!enabled())return res(503,{error:'Envio real ainda desativado. Usa Validar sem enviar.'});
   if(body.audience==='player'&&!(await isGamePlayer(body.uid)))return res(404,{error:'Jogador não encontrado.'});
   const reserve=await store.reserve(t.uid,body.requestId,dry);if(reserve===2)return res(409,{error:'Pedido já utilizado. Consulta o histórico antes de repetir.'});if(reserve!==1)return res(429,{error:'Limite de envios atingido.'});
   const tokens=body.audience==='player'?await store.tokens(body.uid):[null];if(!tokens.length)return res(409,{error:'O jogador não tem um dispositivo registado com notificações. No jogo, abre o sino, ativa os avisos e toca em Verificar / registar dispositivo. O envio real é uma configuração separada.'});
   const id=randomUUID();const entry={id,at:now(),title:body.title.trim(),category:body.category,audience:body.audience,uid:body.uid,dryRun:dry,requested:tokens.length,status:'pending',accepted:0,failed:0};
   // Record before any provider request; a failure here prevents fanout.
   await store.record(entry);
   const results=await Promise.allSettled(tokens.map(token=>send({title:entry.title,body:body.message.trim(),kind:body.category,uid:body.uid,token,dryRun:dry,id})));
   const accepted=results.filter(r=>r.status==='fulfilled'&&r.value===true).length,failed=tokens.length-accepted;
   const final={...entry,status:accepted?'accepted':'failed',accepted,failed};
   try{await store.record(final);}catch{return res(503,{error:'Resultado não registado. Não repitas automaticamente; consulta o histórico.',id});}
   return res(accepted?200:502,{id,accepted,failed,dryRun:dry,error:accepted?undefined:'FCM não aceitou o envio. Confirma a permissão da conta de serviço.'});
  }catch{return res(503,{error:'Serviço de notificações temporariamente indisponível.'});}
 };
}
