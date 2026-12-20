import test from 'node:test';
import assert from 'node:assert/strict';
import {newRoom,applyAction,expireRoom,canMove,choices,publicRoom} from './challenge-engine.mjs';
import {createChallengeHandler,validRequest} from './challenge-handler.mjs';
import {createChallengeStore,ROOM_CAS} from './challenge-store.mjs';
const now=100000, id='ab'.repeat(16),code='123456ABCDEF';
const start=(capacity=2)=>{
 let s=newRoom({code,uid:'a',name:'A',color:'RED',capacity,now});
 for(const uid of ['b','c','d'].slice(0,capacity-1))s=applyAction(s,uid,{op:'join',name:uid},now);
 return applyAction(s,'a',{op:'start'},now);
};
const act=(s,uid,op,extra={},dice=[6,3],t=now+1)=>applyAction(s,uid,{op,id,...extra},t,()=>dice);
const piece=(s,c,i=0)=>s.pawns.find(p=>p.color===c&&p.id===i);
test('server starts only a full room; host selects color; 2 and 4 seats',()=>{
 let s=newRoom({code,uid:'a',name:'A',color:'BLUE',capacity:2,now});
 assert.throws(()=>act(s,'a','start'),/START/);
 s=act(s,'b','join',{name:'B'});
 assert.equal(s.players[1].color,'PURPLE');
 assert.throws(()=>act(s,'b','start'),/START/);
 assert.equal(act(s,'a','start').score.endsAt-now,240001);
 assert.equal(start(4).pawns.length,16);
});
test('only current member can roll and move',()=>{
 const s=start();assert.throws(()=>act(s,'b','roll'),/NOT_TURN/);assert.throws(()=>act(s,'x','roll'),/NOT_MEMBER/);
 const r=act(s,'a','roll');
 assert.throws(()=>act(r,'a','move',{pawnId:0,dieIndex:1}),/ILLEGAL_MOVE/);
 assert.deepEqual(choices(r).map(x=>x.steps),[6,6,6,6]);
});
test('entry zero, second die may move same piece, accumulated scoring',()=>{
 let s=act(start(),'a','roll');s=act(s,'a','move',{pawnId:0,dieIndex:0});
 assert.equal(piece(s,'RED').progress,0);assert.equal(s.score.players[0].points,0);
 assert.throws(()=>act(s,'a','reroll'),/REROLL_UNAVAILABLE/);
 s=act(s,'a','move',{pawnId:0,dieIndex:1});assert.equal(piece(s,'RED').progress,3);assert.equal(s.score.players[0].points,3);
 assert.equal(s.turn,1);
});
test('reroll both dice, escalating prices and insufficient balance',()=>{
 let s=act(start(),'a','roll',{},[1,2]);s=act(s,'a','reroll',{},[3,4]);assert.deepEqual(s.dice,[3,4]);assert.equal(s.players[0].diamonds,16);
 s=act(s,'a','reroll',{},[5,6]);assert.equal(s.players[0].diamonds,8);
 assert.throws(()=>act(s,'a','reroll'),/INSUFFICIENT_DIAMONDS/);
});
test('third double only penalized on acceptance; reroll can replace it',()=>{
 let s=start();piece(s,'RED').progress=11;s.streak=2;
 let r=act(s,'a','roll',{},[3,3]);assert.equal(choices(r).length,0);assert.equal(publicRoom(r,'a',now).canPass,true);
 let rr=act(r,'a','reroll',{},[3,4]);assert.equal(rr.streak,2);assert.ok(choices(rr).length);
 r=act(r,'a','pass');assert.equal(piece(r,'RED').progress,-1);assert.equal(r.turn,1);
});
test('three doubles with two pieces in base do not return a pawn',()=>{
 let s=start();piece(s,'RED').progress=11;piece(s,'RED',1).progress=15;s.streak=2;
 s=act(s,'a','roll',{},[1,1]);s=act(s,'a','pass');assert.equal(piece(s,'RED').progress,11);
});
test('F and FICHA capacity and mixed pair passage remain correct',()=>{
 let s=start(4);piece(s,'RED').progress=7;piece(s,'PURPLE').progress=70;piece(s,'GREEN').progress=50;
 assert.equal(canMove(s,piece(s,'RED'),3),false);assert.equal(canMove(s,piece(s,'RED'),4),true);
 piece(s,'RED').progress=12;piece(s,'PURPLE').progress=75;piece(s,'GREEN').progress=55;
 assert.equal(canMove(s,piece(s,'RED'),3),false);
});
test('protected opponent cannot be landed on, ordinary capture keeps victim points',()=>{
 let s=start(4);piece(s,'RED').progress=1;piece(s,'BLUE').progress=23;
 s.score.players.find(p=>p.uid==='d').points=42;
 s.shields=[{uid:'d',color:'BLUE',pawnId:0,remaining:3}];assert.equal(canMove(s,piece(s,'RED'),2),false);
 s.shields=[];s=act(s,'a','roll',{},[2,5]);s=act(s,'a','move',{pawnId:0,dieIndex:0});
 assert.equal(piece(s,'BLUE').progress,-1);assert.equal(s.score.players.find(p=>p.uid==='d').points,42);assert.equal(s.bonuses[0],20);
});
test('shield consumes one practice item, rejects base, duplicate and foreign turn, ticks on own completed turn',()=>{
 let s=start();assert.throws(()=>act(s,'a','shield',{pawnId:0}),/SHIELD_UNAVAILABLE/);
 piece(s,'RED').progress=1;s=act(s,'a','shield',{pawnId:0});assert.equal(s.players[0].hats,1);assert.equal(s.shields[0].remaining,3);
 assert.throws(()=>act(s,'a','shield',{pawnId:0}),/ALREADY_PROTECTED/);
 s=act(s,'a','roll',{},[2,3]);s=act(s,'a','move',{pawnId:0,dieIndex:0});s=act(s,'a','move',{pawnId:0,dieIndex:1});
 assert.equal(s.shields[0].remaining,2);s=act(s,'b','roll',{},[1,2]);s=act(s,'b','pass');assert.equal(s.shields[0].remaining,2);
});
test('exact deadline settles and prohibits later actions, tie resolved by first goal',()=>{
 let s=start();s.score.players[0].points=100;s.score.players[1].points=100;
 s.score.players[0].finishedPawns=1;s.score.players[1].finishedPawns=1;s.score.players[0].firstGoalOrder=2;s.score.players[1].firstGoalOrder=1;s.score.nextGoalOrder=2;
 assert.throws(()=>act(s,'a','roll',{},[2,3],s.score.endsAt),/TIME_EXPIRED/);
 let end=expireRoom(s,s.score.endsAt);assert.equal(end.result.winnerUid,'b');assert.equal(publicRoom(end,'b',s.score.endsAt).winner,'b');
 assert.equal(expireRoom(end,s.score.endsAt+5),end);
});
test('strict schema excludes supplied dice, score, wallet, uid and old protocol',()=>{
 const b={protocol:151,op:'move',code,id,revision:2,pawnId:0,dieIndex:0};assert.equal(validRequest(b),true);
 for(const x of [{dice:[6,6]},{diamonds:500},{points:100},{uid:'victim'},{protocol:150}])assert.equal(validRequest({...b,...x}),false);
});
function memory(){
 const rooms=new Map();return {rooms,quota:async()=>true,read:async c=>structuredClone(rooms.get(c)??null),
 write:async(c,r,s)=>{if((rooms.get(c)?.revision??0)!==r)return false;rooms.set(c,structuredClone(s));return true}};
}
const claim=uid=>({uid,aud:'rede-girassol',email_verified:true,firebase:{sign_in_provider:'google.com'},name:uid});
const auth='Bearer '+'A'.repeat(30);
test('handler gates feature, authenticated verified membership, does not expose IDs',async()=>{
 const store=memory(),handler=createChallengeHandler({store,enabled:()=>true,verifyToken:async()=>claim('a'),isGamePlayer:async()=>true,now:()=>now});
 const b={protocol:151,op:'create',id,color:'RED',capacity:2};
 assert.equal((await handler({method:'POST',body:b})).status,401);
 const resp=await handler({method:'POST',auth,body:b});assert.equal(resp.status,200);assert.equal(resp.body.players[0].uid,undefined);assert.equal(resp.body.ops,undefined);
 assert.equal((await handler({method:'POST',auth,body:b})).body.code,resp.body.code);assert.equal(store.rooms.size,1);
 const disabled=createChallengeHandler({store,verifyToken:()=>{throw Error()},isGamePlayer:()=>false});
 assert.equal((await disabled({method:'POST',auth,body:b})).status,503);
 const other=createChallengeHandler({store,enabled:()=>true,verifyToken:async()=>claim('outsider'),isGamePlayer:async()=>true,now:()=>now});
 assert.equal((await other({method:'POST',auth,body:{protocol:151,op:'poll',code:resp.body.code}})).status,404);
});
test('retry and concurrent mutation debit once; stale revision rejected',async()=>{
 const store=memory();let uid='a';const fn=createChallengeHandler({store,enabled:()=>true,verifyToken:async()=>claim(uid),isGamePlayer:async()=>true,now:()=>now,roller:()=>[6,2]});
 const req=body=>fn({method:'POST',auth,body:{protocol:151,...body}});
 let r=await req({op:'create',color:'RED',capacity:2,id});const room=r.body.code;uid='b';
 r=await req({op:'join',code:room,id:'12'.repeat(16)});uid='a';
 r=await req({op:'start',code:room,id:'13'.repeat(16),revision:r.body.revision});
 r=await req({op:'roll',code:room,id:'14'.repeat(16),revision:r.body.revision});
 const request={op:'reroll',code:room,id:'15'.repeat(16),revision:r.body.revision};
 const parallel=await Promise.all([req(request),req(request)]);assert.ok(parallel.some(x=>x.status===200));assert.ok(parallel.every(x=>[200,409].includes(x.status)));
 const retry=await req(request);assert.equal(retry.body.diamonds,16);assert.equal(store.rooms.get(room).players[0].rerolls,1);
 assert.equal((await req({...request,id:'16'.repeat(16)})).status,409);
 assert.equal((await req({...request,op:'pass'})).status,409);
});
test('Redis adapter only authorized HTTPS endpoint, atomic revision + TTL',async()=>{
 const seen=[];const store=createChallengeStore({url:'https://test.upstash.io/',token:'x'.repeat(20),fetchImpl:async(u,o)=>{seen.push(JSON.parse(o.body));return {ok:true,json:async()=>({result:1})}}});
 const r=newRoom({code,uid:'a',name:'A',color:'RED',capacity:2,now});assert.equal(await store.write(code,0,r),true);
 assert.deepEqual(seen[0].slice(0,3),['EVAL',ROOM_CAS,1]);assert.equal(seen[0].at(-1),1800);
 assert.throws(()=>createChallengeStore({url:'http://evil.test/',token:'x'.repeat(20)}),/STORE_UNAVAILABLE/);
});
test('pilot admin grants are gated, temporary, capped, audited and idempotent',async()=>{
 const store=memory();let uid='a';const fn=createChallengeHandler({store,enabled:()=>true,adminEnabled:()=>true,isAdmin:c=>c.uid==='admin',verifyToken:async()=>claim(uid),isGamePlayer:async()=>true,now:()=>now});
 const req=body=>fn({method:'POST',auth,body:{protocol:151,...body}});
 let r=await req({op:'create',id,color:'RED',capacity:2});const room=r.body.code;
 const grant={op:'adminGrant',code:room,id:'aa'.repeat(16),revision:r.body.revision,color:'RED',diamonds:40,hats:2,reason:'Campanha gratuita de teste'};
 assert.equal((await req(grant)).status,403);
 uid='admin';
 r=await req(grant);assert.equal(r.status,200);assert.equal(r.body.players[0].diamonds,60);assert.equal(r.body.audit.length,1);
 assert.equal((await req(grant)).body.players[0].diamonds,60);
 uid='a';r=await req({op:'poll',code:room});assert.equal(r.body.diamonds,60);assert.equal(r.body.audit,undefined);
 uid='b';r=await req({op:'join',code:room,id:'bb'.repeat(16)});uid='a';r=await req({op:'start',code:room,id:'cc'.repeat(16),revision:r.body.revision});
 uid='admin';assert.equal((await req({...grant,id:'dd'.repeat(16),revision:r.body.revision})).status,409);
});
test('disconnect and rejoin preserve room, powers, score and original deadline',async()=>{
 const store=memory();let uid='a',clock=now;
 const fn=createChallengeHandler({store,enabled:()=>true,verifyToken:async()=>claim(uid),isGamePlayer:async()=>true,now:()=>clock,roller:()=>[6,3]});
 const req=body=>fn({method:'POST',auth,body:{protocol:151,...body}});
 let r=await req({op:'create',id,color:'RED',capacity:2});const code=r.body.code;uid='b';
 r=await req({op:'join',code,id:'21'.repeat(16)});uid='a';
 r=await req({op:'start',code,id:'22'.repeat(16),revision:r.body.revision});
 r=await req({op:'roll',code,id:'23'.repeat(16),revision:r.body.revision});
 r=await req({op:'reroll',code,id:'24'.repeat(16),revision:r.body.revision});
 clock+=100000;
 const resumed=await req({op:'join',code,id:'25'.repeat(16)});
 assert.equal(resumed.body.diamonds,16);assert.equal(resumed.body.remainingMs,140000);
 clock+=140000;
 r=await req({op:'poll',code});assert.equal(r.body.status,'FINISHED');assert.equal(r.body.remainingMs,0);assert.equal(r.body.draw,true);
});

test('avatar lookup is separate, only for room members; no UID or other profile fields',async()=>{
 const store=memory();store.rooms.set(code,start());
 let uid='stranger',reads=0;
 const fn=createChallengeHandler({store,enabled:()=>true,verifyToken:async()=>claim(uid),isGamePlayer:async()=>true,now:()=>now,
 loadAvatarProfiles:async ids=>{reads++;assert.deepEqual(ids,['a','b']);return {a:'https://lh3.googleusercontent.com/a/example',b:'data:image/jpeg;base64,AAAA',stranger:'https://lh3.googleusercontent.com/a/other'}}});
 const body={protocol:151,op:'avatars',code};
 assert.equal((await fn({method:'POST',auth,body})).status,404);assert.equal(reads,0);
 uid='a';
 assert.equal((await fn({method:'POST',auth,body:{...body,uid:'stranger'}})).status,400);
 const r=await fn({method:'POST',auth,body});
 assert.equal(r.status,200);assert.equal(reads,1);
 assert.deepEqual(r.body,{protocol:151,avatars:{RED:'https://lh3.googleusercontent.com/a/example',...Object.fromEntries(start().players.filter(p=>p.uid==='b').map(p=>[p.color,'data:image/jpeg;base64,AAAA']))}});
});

test('avatar validation rejects foreign and insecure URLs, HTML and oversized payloads',async()=>{
 const {safeAvatar}=await import('./challenge-avatars.mjs');
 for(const x of ['http://lh3.googleusercontent.com/x','https://googleusercontent.com.evil.test/x','https://127.0.0.1/x','https://name@lh3.googleusercontent.com/x','data:text/html;base64,AAAA','data:image/svg+xml;base64,AAAA','data:image/jpeg;base64,'+'A'.repeat(65001)])assert.equal(safeAvatar(x),null);
 assert.equal(safeAvatar('https://lh3.googleusercontent.com/a/x'),'https://lh3.googleusercontent.com/a/x');
 assert.equal(safeAvatar('data:image/png;base64,AAAA'),'data:image/png;base64,AAAA');
});

test('capture reaction is attributed to captor and victim; only color and kind exposed',()=>{
 let s=start(4);piece(s,'RED').progress=1;piece(s,'BLUE').progress=23;
 s=act(s,'a','roll',{},[2,5]);s=act(s,'a','move',{pawnId:0,dieIndex:0});
 const expected=[{kind:'LAUGH',color:'RED'},{kind:'CRY',color:'BLUE'}];
 for(const uid of ['a','b','c','d']){
  const result=publicRoom(s,uid,now+2);
  assert.deepEqual(result.reactionBatches,[{seq:1,reactions:expected}]);
  assert.equal(result.reactionSeq,1);
 }
 assert.deepEqual(publicRoom(s,'a',now+6000).reactionBatches,[]);
 assert.equal(publicRoom(s,'a',now+6000).reactionSeq,1);
});
test('goal, entry, shield, accepted double and penalty emit actual events only',()=>{
 let s=start();piece(s,'RED').progress=84;s=act(s,'a','shield',{pawnId:0});
 assert.equal(s.reactionBatches.at(-1).reactions[0].kind,'SHIELD');
 s=act(s,'a','roll',{},[1,5]);s=act(s,'a','move',{pawnId:0,dieIndex:0});
 assert.equal(s.reactionBatches.at(-1).reactions[0].kind,'GOAL');
 s=act(start(),'a','roll',{},[6,3]);s=act(s,'a','move',{pawnId:0,dieIndex:0});
 assert.equal(s.reactionBatches.at(-1).reactions[0].kind,'ENTRY');
 s=start();piece(s,'RED').progress=1;s=act(s,'a','roll',{},[2,2]);assert.equal(s.reactionSeq,0);
 s=act(s,'a','move',{pawnId:0,dieIndex:0});assert.equal(s.reactionBatches.at(-1).reactions[0].kind,'DOUBLE');
 s=act(s,'a','move',{pawnId:0,dieIndex:1});assert.equal(s.reactionSeq,1);
 s=start();piece(s,'RED').progress=11;s.streak=2;s=act(s,'a','roll',{},[3,3]);
 assert.equal(s.reactionSeq,0);s=act(s,'a','pass');
 assert.deepEqual(s.reactionBatches.at(-1).reactions,[{kind:'ANGRY',color:'RED'}]);
});
test('old rooms have compatible reaction defaults, recent list is bounded',()=>{
 let s=start();delete s.reactionSeq;delete s.reactionBatches;
 assert.equal(publicRoom(s,'a',now).reactionSeq,0);
 piece(s,'RED').progress=1;s=act(s,'a','shield',{pawnId:0});
 assert.equal(publicRoom(s,'a',now+1).reactionSeq,1);
 s.reactionSeq=8;s.reactionBatches=Array.from({length:8},(_,n)=>({seq:n+1,at:now,reactions:[{kind:'ENTRY',color:'RED'}]}));
 s=act(s,'a','roll',{},[6,3]);s=act(s,'a','move',{pawnId:1,dieIndex:0});
 assert.equal(s.reactionSeq,9);assert.equal(s.reactionBatches.length,8);assert.equal(s.reactionBatches[0].seq,2);
});
