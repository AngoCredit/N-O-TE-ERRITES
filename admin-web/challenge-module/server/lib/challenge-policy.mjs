// Draft domain policy for Não te errites. No network, auth, database, payment
// or production route. Inputs must come from a trusted transactional game engine.
const START = Object.freeze({RED:0,PURPLE:20,GREEN:40,BLUE:60});
const FICHA = new Set([15,35,55,75]);
export const TIMED_DURATION_MS = 240_000;
export const SHIELD_TURNS = 3;
function invariant(ok,code){if(!ok)throw new Error(code)}
function integer(n,min=0,max=Number.MAX_SAFE_INTEGER){return Number.isSafeInteger(n)&&n>=min&&n<=max}
function identity(uid){return typeof uid==="string"&&/^[A-Za-z0-9_-]{1,128}$/.test(uid)}
function pawn(p){return p&&Object.hasOwn(START,p.color)&&integer(p.id,0,3)&&integer(p.progress,-1,85)}
function uidValid(uid){invariant(identity(uid),"INVALID_PLAYER");}
export function globalIndex(color,progress){
  invariant(Object.hasOwn(START,color)&&integer(progress,-1,85),"INVALID_POSITION");
  return progress>=0&&progress<=75?(START[color]+progress)%80:null;
}
function pawnList(pawns){
  invariant(Array.isArray(pawns)&&pawns.length<=16&&pawns.every(pawn),"INVALID_PAWNS");
  invariant(new Set(pawns.map(p=>p.color+":"+p.id)).size===pawns.length,"DUPLICATE_PAWN");
}
export function fichaLandingAllowed(pawns,mover,target){
  pawnList(pawns); invariant(pawn(mover)&&integer(target,0,85),"INVALID_MOVE");
  const index=globalIndex(mover.color,target);
  if(index===null || (!FICHA.has(index)&&index%10!==0))return true;
  return pawns.filter(p=>(p.color!==mover.color||p.id!==mover.id)&&
    globalIndex(p.color,p.progress)===index).length<2;
}
// Only evaluate once for an accepted launch, never during animation or a retry.
export function tripleDoublesPenalty(pawns,color,previousDoubleStreak,dice){
  pawnList(pawns);invariant(Object.hasOwn(START,color)&&integer(previousDoubleStreak,0,2)&&
    Array.isArray(dice)&&dice.length===2&&dice.every(n=>integer(n,1,6)),"INVALID_ROLL");
  const isDouble=dice[0]===dice[1];
  const forfeitsTurn=isDouble&&previousDoubleStreak===2;
  let returned=null;
  if(forfeitsTurn){
    const mine=pawns.filter(p=>p.color===color);
    invariant(mine.length===4,"INCOMPLETE_PLAYER");
    if(mine.filter(p=>p.progress===-1).length===3){
      const candidates=mine.filter(p=>p.progress>=0&&p.progress<85)
        .sort((a,b)=>b.progress-a.progress||a.id-b.id);
      returned=candidates[0]??null;
    }
  }
  return {forfeitsTurn,doubleStreak:forfeitsTurn||!isDouble?0:previousDoubleStreak+1,
    returnedPawn:returned?{color:returned.color,id:returned.id}:null,
    pawns:returned?pawns.map(p=>p.color===returned.color&&p.id===returned.id?{...p,progress:-1}:p):pawns};
}
// Use the trusted game's actual legality function, including passage blocking,
// captures, exact goal and base-entry rules. Not a replacement for those rules.
export function legalChoices({pawns,color,dice,remaining,bonus=null,canMove}){
  pawnList(pawns);
  invariant(Object.hasOwn(START,color)&&Array.isArray(dice)&&dice.length===2&&dice.every(n=>integer(n,1,6))&&
    Array.isArray(remaining)&&remaining.every(i=>i===0||i===1)&&new Set(remaining).size===remaining.length&&
    (bonus===null||bonus===10||bonus===20)&&typeof canMove==="function","INVALID_CHOICES");
  const moves=[];
  for(const p of pawns.filter(x=>x.color===color&&x.progress<85)){
    for(const i of bonus===null?remaining:[null]){
      const steps=i===null?bonus:dice[i];
      const target=p.progress===-1?0:p.progress+steps;
      if(target<=85&&canMove(p,steps,pawns)===true&&fichaLandingAllowed(pawns,p,target)){
        moves.push({pawnId:p.id,dieIndex:i,steps,target});
      }
    }
  }
  return moves;
}
export function startTimedMatch(uids,serverNow){
  invariant(Array.isArray(uids)&&uids.length>=2&&uids.length<=4&&uids.every(identity)&&
    new Set(uids).size===uids.length&&integer(serverNow,1,Number.MAX_SAFE_INTEGER-TIMED_DURATION_MS),"INVALID_TIMED_MATCH");
  return {startedAt:serverNow,endsAt:serverNow+TIMED_DURATION_MS,
    players:uids.map(uid=>({uid,points:0,finishedPawns:0,firstGoalOrder:null})),nextGoalOrder:0,result:null};
}
function checkTimed(state,serverNow){
  invariant(state&&integer(state.startedAt,1)&&state.endsAt-state.startedAt===TIMED_DURATION_MS&&
    Array.isArray(state.players)&&state.players.length>=2&&state.players.length<=4&&
    integer(state.nextGoalOrder,0,4)&&
    state.players.every(p=>identity(p.uid)&&integer(p.points)&&integer(p.finishedPawns,0,4)&&
      (p.finishedPawns===0?p.firstGoalOrder===null:integer(p.firstGoalOrder,1,state.nextGoalOrder)))&&
    state.players.filter(p=>p.firstGoalOrder!==null).length===state.nextGoalOrder&&
    new Set(state.players.filter(p=>p.firstGoalOrder!==null).map(p=>p.firstGoalOrder)).size===state.nextGoalOrder&&
    new Set(state.players.map(p=>p.uid)).size===state.players.length&&integer(serverNow,state.startedAt),"INVALID_TIMED_STATE");
}
// Pass only an already committed legal move. Capturing another pawn does not
// invoke this function for the victim, so previously earned points stay intact.
export function recordTimedMove(state,{uid,from,to,serverNow}){
  checkTimed(state,serverNow);uidValid(uid);
  invariant(!state.result&&serverNow<state.endsAt,"TIME_EXPIRED");
  invariant(integer(from,-1,84)&&integer(to,0,85)&&to>from&&(from!==-1||to===0),"INVALID_ADVANCE");
  invariant(state.players.some(p=>p.uid===uid),"NOT_MEMBER");
  const gained=from===-1?0:to-from;
  const firstGoal=to===85&&state.players.find(p=>p.uid===uid).firstGoalOrder===null;
  const nextGoalOrder=state.nextGoalOrder+(firstGoal?1:0);
  return {...state,nextGoalOrder,players:state.players.map(p=>{
    if(p.uid!==uid)return p;
    const points=p.points+gained,finishedPawns=p.finishedPawns+(to===85?1:0);
    invariant(integer(points)&&integer(finishedPawns,0,4),"INVALID_SCORE");
    return {...p,points,finishedPawns,firstGoalOrder:firstGoal?nextGoalOrder:p.firstGoalOrder};
  })};
}
export function settleTimedMatch(state,serverNow){
  checkTimed(state,serverNow);
  if(state.result)return state;
  invariant(serverNow>=state.endsAt,"TIME_REMAINING");
  const best=Math.max(...state.players.map(p=>p.points));
  let leaders=state.players.filter(p=>p.points===best);
  if(leaders.length>1){
    const highest=Math.max(...leaders.map(p=>p.finishedPawns));
    leaders=leaders.filter(p=>p.finishedPawns===highest);
    if(leaders.length>1&&highest>0){
      const earliest=Math.min(...leaders.map(p=>p.firstGoalOrder));
      leaders=leaders.filter(p=>p.firstGoalOrder===earliest);
    }
  }
  return {...state,result:{status:leaders.length===1?"WINNER":"DRAW",
    winnerUid:leaders.length===1?leaders[0].uid:null,leaderUids:leaders.map(p=>p.uid),points:best}};
}
export function rerollPrice(used){
  invariant(integer(used,0,50),"INVALID_REROLL_COUNT");
  const price=4*2**used;
  invariant(integer(price,4),"PRICE_OVERFLOW");return price;
}
// This transition MUST execute inside a transaction on the authenticated user's
// wallet and current match revision. The server supplies the roller (CSPRNG).
// A caller must not accept client-supplied dice, state, clock or wallet values.
export function spendForReroll({wallet,session,uid,rollPair,operationId}){
  uidValid(uid);invariant(wallet?.uid===uid&&session?.uid===uid,"NOT_OWNER");
  invariant(identity(operationId)&&integer(wallet.diamonds)&&integer(session.rerolls,0,50)&&
    typeof rollPair==="function"&&session.phase==="SELECTING_PAWN"&&session.completedMoves===0&&
    Array.isArray(session.remaining)&&session.remaining.length===2&&session.remaining.includes(0)&&session.remaining.includes(1)&&
    !session.pendingBonus,"REROLL_UNAVAILABLE");
  const price=rerollPrice(session.rerolls);
  invariant(wallet.diamonds>=price,"INSUFFICIENT_DIAMONDS");
  const dice=rollPair();
  invariant(Array.isArray(dice)&&dice.length===2&&dice.every(x=>integer(x,1,6)),"INVALID_SERVER_DICE");
  return {wallet:{...wallet,diamonds:wallet.diamonds-price},
    session:{...session,dice:[...dice],rerolls:session.rerolls+1},
    receipt:{operationId,uid,kind:"REROLL",debited:price}};
}
// Shield consumes one item, not virtual chips. The server resolves ownership
// from authenticated match membership, and ticks only on completed own turns.
export function activateShield({wallet,uid,selectedPawn,playerColor,activeShields,operationId}){
  uidValid(uid);invariant(wallet?.uid===uid&&identity(operationId)&&integer(wallet.hats)&&
    wallet.hats>0&&pawn(selectedPawn)&&selectedPawn.color===playerColor&&
    selectedPawn.progress>=0&&selectedPawn.progress<85&&Array.isArray(activeShields),"SHIELD_UNAVAILABLE");
  invariant(!activeShields.some(s=>s.uid===uid&&s.pawnId===selectedPawn.id&&s.remaining>0),"ALREADY_PROTECTED");
  return {wallet:{...wallet,hats:wallet.hats-1},
    shields:[...activeShields,{uid,color:playerColor,pawnId:selectedPawn.id,remaining:SHIELD_TURNS}],
    receipt:{operationId,uid,kind:"SHIELD",debited:1}};
}
export function afterOwnTurn(shields,uid){
  uidValid(uid);invariant(Array.isArray(shields),"INVALID_SHIELDS");
  return shields.map(s=>s.uid===uid?{...s,remaining:s.remaining-1}:s).filter(s=>s.remaining>0);
}
export function protectedPawn(shields,p){
  invariant(Array.isArray(shields)&&pawn(p),"INVALID_PAWN");
  return shields.some(s=>s.color===p.color&&s.pawnId===p.id&&integer(s.remaining,1,SHIELD_TURNS));
}
