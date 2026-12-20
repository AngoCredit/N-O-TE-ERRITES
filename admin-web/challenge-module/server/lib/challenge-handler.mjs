import {createHash} from 'node:crypto';
import {PROTOCOL,COLORS,newRoom,applyAction,expireRoom,publicRoom,validCode,rollDice} from './challenge-engine.mjs';
import {roomCodeFor} from './challenge-store.mjs';
import {roomAvatars} from './challenge-avatars.mjs';
const uidOk=x=>typeof x==='string'&&/^[A-Za-z0-9_-]{1,128}$/.test(x);
const idOk=x=>typeof x==='string'&&/^[a-f0-9]{32}$/.test(x);
const exact=(o,k)=>o&&typeof o==='object'&&!Array.isArray(o)&&Object.keys(o).length===k.length&&k.every(x=>Object.hasOwn(o,x));
const int=(x,a,b)=>Number.isSafeInteger(x)&&x>=a&&x<=b;
const digest=o=>createHash('sha256').update(JSON.stringify(Object.keys(o).sort().map(k=>[k,o[k]]))).digest('hex');
const result=(status,body)=>({status,body});
const fail=(status,error)=>result(status,{error});
const errorMap={TIME_EXPIRED:'Tempo terminado ou partida indisponível.',NOT_TURN:'Não é a tua vez.',NOT_MEMBER:'Sala indisponível.',ROOM_FULL:'Sala cheia.',ROOM_CLOSED:'A sala já não aceita jogadores.',START_UNAVAILABLE:'Apenas o anfitrião pode iniciar uma sala completa.',CANCEL_UNAVAILABLE:'A sala não pode ser cancelada.',ILLEGAL_MOVE:'Movimento não permitido.',REROLL_UNAVAILABLE:'Só podes repetir antes de mover.',INSUFFICIENT_DIAMONDS:'Diamantes de teste insuficientes.',SHIELD_UNAVAILABLE:'Escudo indisponível.',ALREADY_PROTECTED:'Este peão já tem escudo.',PASS_UNAVAILABLE:'Existe uma jogada válida.',ROLL_UNAVAILABLE:'Dados já lançados.',MOVE_UNAVAILABLE:'Não podes mover agora.'};
export function validRequest(b){
 if(b?.protocol!==PROTOCOL)return false;
 if(b.op==='create')return exact(b,['protocol','op','id','color','capacity'])&&idOk(b.id)&&COLORS.includes(b.color)&&[2,4].includes(b.capacity);
 if(b.op==='adminInspect')return exact(b,['protocol','op','code'])&&validCode(b.code);
 if(b.op==='adminGrant')return exact(b,['protocol','op','code','id','revision','color','diamonds','hats','reason'])&&validCode(b.code)&&idOk(b.id)&&int(b.revision,1,Number.MAX_SAFE_INTEGER)&&COLORS.includes(b.color)&&int(b.diamonds,0,100)&&int(b.hats,0,10)&&(b.diamonds+b.hats>0)&&typeof b.reason==='string'&&b.reason.trim()===b.reason&&b.reason.length>=3&&b.reason.length<=120&&!/[\x00-\x1f\x7f]/.test(b.reason);
 if(['poll','avatars'].includes(b.op))return exact(b,['protocol','op','code'])&&validCode(b.code);
 if(b.op==='join')return exact(b,['protocol','op','code','id'])&&validCode(b.code)&&idOk(b.id);
 const keys=['protocol','op','code','id','revision'];
 if(!validCode(b.code)||!idOk(b.id)||!int(b.revision,1,Number.MAX_SAFE_INTEGER))return false;
 if(b.op==='move')return exact(b,[...keys,'pawnId','dieIndex'])&&int(b.pawnId,0,3)&&int(b.dieIndex,-1,1);
 if(b.op==='shield')return exact(b,[...keys,'pawnId'])&&int(b.pawnId,0,3);
 return ['start','cancel','roll','reroll','pass'].includes(b.op)&&exact(b,keys);
}
export function createChallengeHandler({store,verifyToken,isGamePlayer,loadAvatarProfiles=async()=>({}),isAdmin=()=>false,enabled=()=>false,adminEnabled=()=>false,now=Date.now,roller=rollDice}){
 return async function handle({method,auth,body}){
  if(method!=='POST')return fail(405,'Método inválido.');
  if(!enabled())return fail(503,'Desafio ainda desativado.');
  if(!validRequest(body))return fail(400,'Pedido inválido ou versão incompatível.');
  const token=typeof auth==='string'&&auth.match(/^Bearer ([A-Za-z0-9._-]{20,8192})$/)?.[1];
  if(!token)return fail(401,'Autenticação necessária.');
  let c;try{c=await verifyToken(token)}catch{return fail(401,'Sessão inválida.')}
  if(!uidOk(c?.uid)||c.aud!=='rede-girassol'||c.email_verified!==true||!['google.com','password'].includes(c.firebase?.sign_in_provider))return fail(403,'Conta não autorizada.');
  const uid=c.uid,op=body.op,adminOp=['adminInspect','adminGrant'].includes(op);
  if(adminOp&&(!adminEnabled()||!isAdmin(c)))return fail(403,'Créditos de teste não autorizados.');
  try{
   if(!(await store.quota(uid,op==='create')))return fail(429,'Demasiados pedidos. Aguarda.');
   if(['create','join'].includes(op)&&!(await isGamePlayer(uid)))return fail(403,'Perfil de jogo necessário.');
   if(op==='create'){
    const code=roomCodeFor(uid,body.id),existing=await store.read(code);
    if(existing){if(existing.hostUid!==uid||existing.capacity!==body.capacity||existing.players[0].color!==body.color)return fail(409,'Identificador já utilizado.');return result(200,publicRoom(existing,uid,now()))}
    const room=newRoom({code,uid,name:c.name??'Jogador',color:body.color,capacity:body.capacity,now:now()});
    if(!(await store.write(code,0,room)))return fail(409,'Repete o mesmo pedido.');
    return result(200,publicRoom(room,uid,now()));
   }
   let room=await store.read(body.code);
   if(!room)return fail(404,'Sala indisponível ou expirada.');
   if(!adminOp&&op!=='join'&&!room.players.some(p=>p.uid===uid))return fail(404,'Sala indisponível.');
   if(op==='avatars'){
    // Membership has already been checked above. Only exact participants' public images.
    const photos=await loadAvatarProfiles(room.players.map(p=>p.uid));
    return result(200,{protocol:PROTOCOL,avatars:roomAvatars(room.players,photos)});
   }
   const timed=expireRoom(room,now());
   if(timed!==room){
    if(!(await store.write(room.code,room.revision,timed)))return fail(409,'Sala atualizada. Tenta novamente.');
    room=timed;
   }
   if(adminOp){
    const view=s=>({code:s.code,revision:s.revision,status:s.status,players:s.players.map(p=>({color:p.color,name:p.name,diamonds:p.diamonds,hats:p.hats})),audit:s.audit??[]});
    if(op==='adminInspect')return result(200,view(room));
    const fp=digest(body),same=room.ops.find(o=>o.uid===uid&&o.id===body.id);
    if(same)return same.hash===fp?result(200,view(room)):fail(409,'Identificador reutilizado.');
    if(room.status!=='WAITING'||room.revision!==body.revision)return fail(409,'Só é possível atribuir créditos de teste antes da partida. Atualiza a sala.');
    const next=structuredClone(room),target=next.players.find(p=>p.color===body.color);
    if(!target||target.diamonds+body.diamonds>120||target.hats+body.hats>12||next.ops.length>=800)return fail(409,'Jogador indisponível ou limite de teste excedido.');
    target.diamonds+=body.diamonds;target.hats+=body.hats;
    next.audit=[...(next.audit??[]),{color:target.color,diamonds:body.diamonds,hats:body.hats,reason:body.reason,at:now(),adminUid:uid,id:body.id}];
    if(next.audit.length>50)return fail(409,'Limite de créditos de teste atingido.');
    next.revision++;next.ops.push({uid,id:body.id,hash:fp});
    if(!(await store.write(room.code,room.revision,next)))return fail(409,'A sala foi atualizada. Confirma novamente.');
    return result(200,view(next));
   }
   if(op==='poll')return result(200,publicRoom(room,uid,now()));
   const same=room.ops.find(o=>o.uid===uid&&o.id===body.id),fp=digest(body);
   if(same)return same.hash===fp?result(200,publicRoom(room,uid,now())):fail(409,'Identificador reutilizado.');
   if(op==='join'&&room.players.some(p=>p.uid===uid))return result(200,publicRoom(room,uid,now()));
   if(op!=='join'&&room.revision!==body.revision)return fail(409,'A sala foi atualizada. Confirma novamente.');
   if(room.ops.length>=800)return fail(409,'Limite de operações do teste atingido.');
   let next;
   try{next=applyAction(room,uid,{...body,name:c.name??'Jogador'},now(),roller)}catch(e){return fail(e.message==='NOT_MEMBER'?404:409,errorMap[e.message]??'Operação não disponível.')}
   next.revision=room.revision+1;next.ops.push({uid,id:body.id,hash:fp});
   if(!(await store.write(room.code,room.revision,next)))return fail(409,'A sala foi atualizada. Confirma novamente.');
   return result(200,publicRoom(next,uid,now()));
  }catch{return fail(503,'Desafio temporariamente indisponível.')}
 };
}
