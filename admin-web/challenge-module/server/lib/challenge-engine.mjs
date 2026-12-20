import {randomInt,randomBytes} from 'node:crypto';
import {globalIndex,fichaLandingAllowed,tripleDoublesPenalty,startTimedMatch,recordTimedMove,settleTimedMatch,rerollPrice,activateShield,afterOwnTurn,protectedPawn,TIMED_DURATION_MS} from './challenge-policy.mjs';

export const PROTOCOL=151;
export const COLORS=['RED','PURPLE','GREEN','BLUE'];
const SAFE=new Set([0,10,15,20,30,35,40,50,55,60,70,75]);
const validUid=x=>typeof x==='string'&&/^[A-Za-z0-9_-]{1,128}$/.test(x);
export const validCode=x=>typeof x==='string'&&/^[A-F0-9]{12}$/.test(x);
const isInt=(x,a,b)=>Number.isInteger(x)&&x>=a&&x<=b;
const assert=(x,code)=>{if(!x)throw Error(code)};
const copy=x=>structuredClone(x);
export const generateCode=()=>randomBytes(6).toString('hex').toUpperCase();
export const rollDice=()=>[randomInt(1,7),randomInt(1,7)];
function nameOf(n){return typeof n==='string'&&n.trim()?n.trim().replace(/[\x00-\x1f\x7f]/g,'').slice(0,28)||'Jogador':'Jogador'}
export function newRoom({code,uid,name,color,capacity,now}){
 assert(validCode(code)&&validUid(uid)&&COLORS.includes(color)&&[2,4].includes(capacity)&&Number.isSafeInteger(now),'INVALID_ROOM');
 return {protocol:PROTOCOL,code,capacity,hostUid:uid,createdAt:now,revision:1,status:'WAITING',players:[{uid,name:nameOf(name),color,diamonds:20,hats:2,rerolls:0}],pawns:[],turn:0,phase:'ROLL',dice:[],remaining:[],bonuses:[],streak:0,rollAccepted:false,shields:[],score:null,event:'À espera de jogadores.',ops:[],result:null,reactionSeq:0,reactionBatches:[]};
}
const player=(s,uid)=>s.players.find(p=>p.uid===uid);
const current=s=>s.players[s.turn];
// Visual events derive exclusively from accepted server actions; bounded and public by color only.
function emit(s,now,reactions){
 if(!reactions.length)return;
 s.reactionSeq=(s.reactionSeq??0)+1;
 s.reactionBatches=[...(s.reactionBatches??[]).filter(b=>now-b.at<=5000),{seq:s.reactionSeq,at:now,reactions}].slice(-8);
}
const reaction=(kind,color)=>({kind,color});

function blocked(pawns,index,color){
 const count={};
 for(const p of pawns){if(p.color!==color&&globalIndex(p.color,p.progress)===index){count[p.color]=(count[p.color]??0)+1;if(count[p.color]>=2)return true}}
 return false;
}
export function canMove(s,p,steps){
 if(!p||p.progress>=85||!isInt(steps,1,20))return false;
 if(p.progress===-1&&steps!==6)return false;
 const target=p.progress===-1?0:p.progress+steps;
 if(target>85||!fichaLandingAllowed(s.pawns,p,target))return false;
 const index=globalIndex(p.color,target);
 if(index!==null&&!SAFE.has(index)&&s.pawns.some(o=>o.color!==p.color&&globalIndex(o.color,o.progress)===index&&protectedPawn(s.shields,o)))return false;
 for(let t=Math.max(0,p.progress+1);t<=Math.min(target,75);t++)if(blocked(s.pawns,globalIndex(p.color,t),p.color))return false;
 return true;
}
function third(s){return !s.rollAccepted&&s.streak===2&&s.dice.length===2&&s.dice[0]===s.dice[1]}
export function choices(s){
 if(s.status!=='PLAYING'||s.phase!=='CHOOSE'||third(s))return [];
 const p=current(s),result=[];
 for(const piece of s.pawns.filter(o=>o.color===p.color)){
  for(const index of s.bonuses.length?[-1]:s.remaining){
   const steps=index===-1?s.bonuses[0]:s.dice[index];
   if(canMove(s,piece,steps))result.push({pawnId:piece.id,dieIndex:index,steps,target:piece.progress===-1?0:piece.progress+steps});
  }
 }
 return result;
}
function settle(s,now){
 s.score=settleTimedMatch(s.score,Math.max(now,s.score.endsAt));s.result=s.score.result;
 if(s.result.winnerUid)emit(s,now,[reaction('VICTORY',player(s,s.result.winnerUid).color)]);
 s.status='FINISHED';s.phase='OVER';s.dice=[];s.remaining=[];s.bonuses=[];s.event=s.result.status==='DRAW'?'Tempo terminado: empate!':'Tempo terminado: '+player(s,s.result.winnerUid).name+' venceu!';
}
export function expireRoom(s,now){
 if(s.status==='PLAYING'&&now>=s.score.endsAt){const n=copy(s);settle(n,now);n.revision++;return n}
 if(s.status==='WAITING'&&now-s.createdAt>=600000){const n=copy(s);n.status='CANCELLED';n.phase='OVER';n.event='Convite expirado.';n.revision++;return n}
 return s;
}
function clearDice(s){s.phase='ROLL';s.dice=[];s.remaining=[];s.bonuses=[];s.rollAccepted=false}
function endTurn(s){
 const uid=current(s).uid;s.shields=afterOwnTurn(s.shields,uid);clearDice(s);s.streak=0;
 for(let i=1;i<=s.players.length;i++){
  const idx=(s.turn+i)%s.players.length;
  if(s.pawns.some(p=>p.color===s.players[idx].color&&p.progress<85)){s.turn=idx;return}
 }
 // All players finished: no further legal movement; allow the result only at deadline.
 s.phase='HOLD';
}
function acceptPair(s){if(!s.rollAccepted){s.streak=s.dice[0]===s.dice[1]?s.streak+1:0;s.rollAccepted=true}}
function nextStep(s){
 // A capture or goal bonus is played first; skip unavailable bonuses, then unused dice.
 while(s.bonuses.length&&!choices(s).length)s.bonuses.shift();
 if(choices(s).length)return;
 if(s.rollAccepted&&s.dice[0]===s.dice[1]){clearDice(s);s.event+=' Jogada extra.';return}
 endTurn(s);
}
function pair(s,roller){
 const d=roller();assert(Array.isArray(d)&&d.length===2&&d.every(x=>isInt(x,1,6)),'SERVER_DICE');
 s.dice=[...d];s.remaining=[0,1];s.bonuses=[];s.phase='CHOOSE';s.rollAccepted=false;s.event='Dados: '+d.join(' e ')+'.';
 if(third(s))s.event+=' Terceira dupla: confirma a penalização ou repete os dados.';
}
export function applyAction(previous,uid,action,now,roller=rollDice){
 assert(validUid(uid)&&previous?.protocol===PROTOCOL&&Number.isSafeInteger(now),'INVALID_ACTION');
 const s=copy(previous);
 if(action.op==='join'){
  assert(s.status==='WAITING'&&now-s.createdAt<600000,'ROOM_CLOSED');
  if(player(s,uid))return s;
  assert(s.players.length<s.capacity,'ROOM_FULL');
  const host=s.players[0].color;
  const color=s.capacity===2?COLORS[(COLORS.indexOf(host)+2)%4]:COLORS.find(c=>!s.players.some(p=>p.color===c));
  s.players.push({uid,name:nameOf(action.name),color,diamonds:20,hats:2,rerolls:0});s.event='Jogador entrou na sala.';return s;
 }
 const own=player(s,uid);assert(own,'NOT_MEMBER');
 if(action.op==='start'){
  assert(s.status==='WAITING'&&s.hostUid===uid&&s.players.length===s.capacity&&now-s.createdAt<600000,'START_UNAVAILABLE');
  s.status='PLAYING';s.phase='ROLL';s.pawns=s.players.flatMap(p=>[0,1,2,3].map(id=>({id,color:p.color,progress:-1})));
  s.score=startTimedMatch(s.players.map(p=>p.uid),now);s.event='Tempo é dinheiro!';return s;
 }
 if(action.op==='cancel'){
  assert(s.status==='WAITING'&&s.hostUid===uid,'CANCEL_UNAVAILABLE');s.status='CANCELLED';s.phase='OVER';s.event='Sala cancelada.';return s;
 }
 assert(s.status==='PLAYING'&&now<s.score.endsAt,'TIME_EXPIRED');
 assert(current(s).uid===uid,'NOT_TURN');
 if(action.op==='roll'){assert(s.phase==='ROLL','ROLL_UNAVAILABLE');pair(s,roller);return s}
 if(action.op==='reroll'){
  assert(s.phase==='CHOOSE'&&!s.rollAccepted&&s.remaining.length===2&&!s.bonuses.length,'REROLL_UNAVAILABLE');
  const price=rerollPrice(own.rerolls);assert(own.diamonds>=price,'INSUFFICIENT_DIAMONDS');
  pair(s,roller);own.diamonds-=price;own.rerolls++;return s;
 }
 if(action.op==='shield'){
  assert(['ROLL','CHOOSE'].includes(s.phase),'SHIELD_UNAVAILABLE');
  const selectedPawn=s.pawns.find(p=>p.color===own.color&&p.id===action.pawnId);
  const x=activateShield({wallet:own,uid,selectedPawn,playerColor:own.color,activeShields:s.shields,operationId:action.id});
  own.hats=x.wallet.hats;s.shields=x.shields;emit(s,now,[reaction('SHIELD',own.color)]);s.event='Escudo ativado durante três turnos próprios.';return s;
 }
 if(action.op==='pass'){
  assert(s.phase==='CHOOSE'&&!s.rollAccepted&&choices(s).length===0,'PASS_UNAVAILABLE');
  if(third(s)){
   const result=tripleDoublesPenalty(s.pawns,own.color,s.streak,s.dice);s.pawns=result.pawns;
   if(result.returnedPawn)s.shields=s.shields.filter(h=>h.color!==result.returnedPawn.color||h.pawnId!==result.returnedPawn.id);
   s.event=result.returnedPawn?'Terceira dupla: peão regressou à base.':'Terceira dupla: perdeu a vez.';
  }else s.event='Sem jogada legal.';
  emit(s,now,[reaction('ANGRY',own.color)]);
  endTurn(s);return s;
 }
 if(action.op==='move'){
  assert(s.phase==='CHOOSE','MOVE_UNAVAILABLE');
  const option=choices(s).find(x=>x.pawnId===action.pawnId&&x.dieIndex===action.dieIndex);assert(option,'ILLEGAL_MOVE');
  const newDouble=!s.rollAccepted&&s.dice[0]===s.dice[1];
  acceptPair(s);
  const pawn=s.pawns.find(p=>p.color===own.color&&p.id===option.pawnId),from=pawn.progress;
  pawn.progress=option.target;
  const idx=globalIndex(pawn.color,pawn.progress);
  const captured=s.pawns.filter(p=>p.color!==own.color&&idx!==null&&!SAFE.has(idx)&&globalIndex(p.color,p.progress)===idx);
  assert(captured.every(p=>!protectedPawn(s.shields,p)),'PROTECTED');
  for(const p of captured)p.progress=-1;
  if(option.dieIndex===-1)s.bonuses.shift();else s.remaining=s.remaining.filter(i=>i!==option.dieIndex);
  s.score=recordTimedMove(s.score,{uid,from,to:pawn.progress,serverNow:now});
  if(captured.length)s.bonuses.push(20);
  if(pawn.progress===85){s.bonuses.push(10);s.shields=s.shields.filter(h=>h.color!==pawn.color||h.pawnId!==pawn.id)}
  const effects=[];
  if(captured.length){effects.push(reaction('LAUGH',own.color));for(const color of new Set(captured.map(p=>p.color)))effects.push(reaction('CRY',color));}
  else if(pawn.progress===85)effects.push(reaction('GOAL',own.color));
  else if(from===-1)effects.push(reaction('ENTRY',own.color));
  else if(newDouble)effects.push(reaction('DOUBLE',own.color));
  emit(s,now,effects);
  s.event=captured.length?'Captura! +20 de bónus.':pawn.progress===85?'Peão na meta! +10 de bónus.':'Peão avançou.';
  if(s.pawns.filter(p=>p.color===own.color).every(p=>p.progress===85)){endTurn(s);return s}
  nextStep(s);return s;
 }
 throw Error('INVALID_ACTION');
}
export function publicRoom(s,uid,now){
 assert(player(s,uid),'NOT_MEMBER');
 const mine=player(s,uid);
 return {protocol:PROTOCOL,code:s.code,revision:s.revision,status:s.status,phase:s.phase,capacity:s.capacity,host:s.hostUid===uid,
  players:s.players.map(p=>({color:p.color,name:p.name,you:p.uid===uid,points:s.score?.players.find(x=>x.uid===p.uid)?.points??0,finished:s.score?.players.find(x=>x.uid===p.uid)?.finishedPawns??0})),
  pawns:s.pawns,turnColor:current(s)?.color,dice:s.dice,remaining:s.remaining,bonus:s.bonuses[0]??0,
  choices:current(s)?.uid===uid?choices(s):[],yourTurn:s.status==='PLAYING'&&current(s)?.uid===uid,
  canReroll:s.status==='PLAYING'&&current(s)?.uid===uid&&s.phase==='CHOOSE'&&!s.rollAccepted&&s.remaining.length===2&&!s.bonuses.length&&mine.diamonds>=rerollPrice(mine.rerolls),
  canPass:s.status==='PLAYING'&&current(s)?.uid===uid&&s.phase==='CHOOSE'&&!s.rollAccepted&&choices(s).length===0,
  shieldPawnIds:s.status==='PLAYING'&&current(s)?.uid===uid&&['ROLL','CHOOSE'].includes(s.phase)&&mine.hats>0?s.pawns.filter(p=>p.color===mine.color&&p.progress>=0&&p.progress<85&&!protectedPawn(s.shields,p)).map(p=>p.id):[],
  shields:s.shields.map(({color,pawnId,remaining})=>({color,pawnId,remaining})),diamonds:mine.diamonds,hats:mine.hats,rerollCost:rerollPrice(mine.rerolls),
  reactionSeq:s.reactionSeq??0,reactionBatches:(s.reactionBatches??[]).filter(b=>now>=b.at&&now-b.at<=5000).slice(-8).map(({seq,reactions})=>({seq,reactions})),
  remainingMs:s.score?Math.max(0,s.score.endsAt-now):TIMED_DURATION_MS,event:s.event,
  winner:s.result?.winnerUid?player(s,s.result.winnerUid)?.name:null,draw:s.result?.status==='DRAW'};
}
