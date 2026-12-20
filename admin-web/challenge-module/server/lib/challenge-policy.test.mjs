import test from "node:test";
import assert from "node:assert/strict";
import * as p from "./challenge-policy.mjs";
const pawn=(color,id,progress)=>({color,id,progress});
const redBase=()=>Array.from({length:4},(_,i)=>pawn("RED",i,i===0?22:-1));
test("FICHA accepts first two pieces and blocks third across colors",()=>{
 const mover=pawn("RED",0,12);
 const same=pawn("RED",1,15);
 const opponent=pawn("PURPLE",0,75);
 assert.equal(p.globalIndex("PURPLE",75),15);
 assert.equal(p.fichaLandingAllowed([mover,same],mover,15),true);
 assert.equal(p.fichaLandingAllowed([mover,same,opponent],mover,15),false);
});
test("F has same capacity, other destinations are not restricted by this policy",()=>{
 const m=pawn("RED",0,7),a=pawn("RED",1,10),b=pawn("RED",2,10);
 assert.equal(p.fichaLandingAllowed([m,a,b],m,10),false);
 assert.equal(p.fichaLandingAllowed([m,a,b],m,11),true);
});
test("third consecutive double sends only advanced pawn back when exactly 3 remain",()=>{
 const state=redBase();const x=p.tripleDoublesPenalty(state,"RED",2,[5,5]);
 assert.equal(x.forfeitsTurn,true);assert.equal(x.doubleStreak,0);
 assert.deepEqual(x.returnedPawn,{color:"RED",id:0});
 assert.equal(x.pawns[0].progress,-1);assert.equal(state[0].progress,22);
});
test("different doubles count, non-double resets, no penalty if only 2 in base",()=>{
 let pawns=redBase();
 assert.equal(p.tripleDoublesPenalty(pawns,"RED",1,[2,2]).doubleStreak,2);
 assert.equal(p.tripleDoublesPenalty(pawns,"RED",2,[2,3]).doubleStreak,0);
 pawns[1].progress=3;
 assert.equal(p.tripleDoublesPenalty(pawns,"RED",2,[4,4]).returnedPawn,null);
});
test("finished pawn is never returned",()=>{
 const state=redBase();state[0].progress=85;
 assert.equal(p.tripleDoublesPenalty(state,"RED",2,[3,3]).returnedPawn,null);
});
test("choices list separate legal die-to-pawn combinations",()=>{
 let state=[pawn("RED",0,10),pawn("RED",1,81)];
 let moves=p.legalChoices({pawns:state,color:"RED",dice:[3,5],remaining:[0,1],canMove:()=>true});
 assert.deepEqual(moves.map(m=>[m.pawnId,m.steps]),[[0,3],[0,5],[1,3]]);
});
test("choices respect engine legality and consumed dice",()=>{
 const state=[pawn("RED",0,10),pawn("RED",1,20)];
 const moves=p.legalChoices({pawns:state,color:"RED",dice:[3,5],remaining:[1],canMove:pt=>pt.id===1});
 assert.deepEqual(moves,[{pawnId:1,dieIndex:1,steps:5,target:25}]);
});
test("timer exactly 240 seconds",()=>{
 const s=p.startTimedMatch(["a","b"],1000);
 assert.equal(s.endsAt-s.startedAt,240000);
 assert.throws(()=>p.settleTimedMatch(s,240999),/TIME_REMAINING/);
 assert.equal(p.settleTimedMatch(s,241000).result.status,"DRAW");
});
test("movement accumulates even when captured, exact time boundary",()=>{
 let s=p.startTimedMatch(["a","b"],1000);
 s=p.recordTimedMove(s,{uid:"a",from:0,to:8,serverNow:1001});
 // Captured pawn returns to base; no deduction to the accumulated score.
 s=p.recordTimedMove(s,{uid:"a",from:-1,to:0,serverNow:1002});
 s=p.recordTimedMove(s,{uid:"b",from:2,to:9,serverNow:1003});
 assert.deepEqual(s.players.map(x=>x.points),[8,7]);
 assert.throws(()=>p.recordTimedMove(s,{uid:"b",from:9,to:12,serverNow:s.endsAt}),/TIME_EXPIRED/);
 assert.equal(p.settleTimedMatch(s,s.endsAt).result.winnerUid,"a");
});
test("equal points use finished pawn count",()=>{
 let s=p.startTimedMatch(["a","b"],10);
 s=p.recordTimedMove(s,{uid:"a",from:84,to:85,serverNow:11});
 s=p.recordTimedMove(s,{uid:"b",from:1,to:2,serverNow:12});
 assert.equal(p.settleTimedMatch(s,s.endsAt).result.winnerUid,"a");
});
test("entry point policy and illegal movement rejection",()=>{
 let s=p.startTimedMatch(["a","b"],10);
 s=p.recordTimedMove(s,{uid:"a",from:-1,to:0,serverNow:11});
 assert.equal(s.players[0].points,0);
 assert.throws(()=>p.recordTimedMove(s,{uid:"a",from:-1,to:6,serverNow:11}),/INVALID_ADVANCE/);
 assert.throws(()=>p.recordTimedMove(s,{uid:"other",from:1,to:2,serverNow:11}),/NOT_MEMBER/);
});
test("diamonds double per match, 20 -> 16 -> 8, third unavailable",()=>{
 let wallet={uid:"a",diamonds:20,hats:1};
 let session={uid:"a",rerolls:0,phase:"SELECTING_PAWN",completedMoves:0,remaining:[0,1],pendingBonus:false};
 assert.deepEqual([0,1,2,3].map(p.rerollPrice),[4,8,16,32]);
 for(let i=0;i<2;i++){let v=p.spendForReroll({wallet,session,uid:"a",rollPair:()=>[3,5],operationId:"op"+i});wallet=v.wallet;session=v.session;}
 assert.equal(wallet.diamonds,8);assert.equal(session.rerolls,2);
 assert.throws(()=>p.spendForReroll({wallet,session,uid:"a",rollPair:()=>[1,2],operationId:"op2"}),/INSUFFICIENT_DIAMONDS/);
});
test("reroll rejects another wallet, after move or during bonus",()=>{
 const wallet={uid:"a",diamonds:20};
 const base={uid:"a",rerolls:0,phase:"SELECTING_PAWN",completedMoves:0,remaining:[0,1]};
 const call=(wallet,session)=>p.spendForReroll({wallet,session,uid:"a",rollPair:()=>[3,5],operationId:"op"});
 assert.throws(()=>call({...wallet,uid:"b"},base),/NOT_OWNER/);
 assert.throws(()=>call(wallet,{...base,completedMoves:1}),/REROLL_UNAVAILABLE/);
 assert.throws(()=>call(wallet,{...base,remaining:[1]}),/REROLL_UNAVAILABLE/);
 assert.throws(()=>call(wallet,{...base,pendingBonus:true}),/REROLL_UNAVAILABLE/);
 assert.equal(wallet.diamonds,20);
});
test("shield costs one, protects selected active pawn for 3 own turns",()=>{
 const selected=pawn("RED",0,22);
 const x=p.activateShield({wallet:{uid:"a",hats:2},uid:"a",selectedPawn:selected,playerColor:"RED",activeShields:[],operationId:"hat1"});
 assert.equal(x.wallet.hats,1);
 assert.equal(p.protectedPawn(x.shields,selected),true);
 assert.equal(p.protectedPawn(x.shields,pawn("RED",1,23)),false);
 let shields=p.afterOwnTurn(x.shields,"b");assert.equal(shields[0].remaining,3);
 for(let i=0;i<2;i++){shields=p.afterOwnTurn(shields,"a");assert.equal(p.protectedPawn(shields,selected),true)}
 assert.equal(p.protectedPawn(p.afterOwnTurn(shields,"a"),selected),false);
});
test("shield rejects base, foreign pawn and active duplicate",()=>{
 const base={wallet:{uid:"a",hats:2},uid:"a",playerColor:"RED",activeShields:[],operationId:"hat"};
 assert.throws(()=>p.activateShield({...base,selectedPawn:pawn("RED",0,-1)}),/SHIELD_UNAVAILABLE/);
 assert.throws(()=>p.activateShield({...base,selectedPawn:pawn("BLUE",0,5)}),/SHIELD_UNAVAILABLE/);
 let x=p.activateShield({...base,selectedPawn:pawn("RED",0,5)});
 assert.throws(()=>p.activateShield({...base,selectedPawn:pawn("RED",0,5),activeShields:x.shields}),/ALREADY_PROTECTED/);
});

test("equal points and goal counts: earliest committed goal among leaders wins",()=>{
 let s=p.startTimedMatch(["a","b","c"],10);
 s=p.recordTimedMove(s,{uid:"c",from:84,to:85,serverNow:11});
 s=p.recordTimedMove(s,{uid:"b",from:83,to:85,serverNow:12});
 s=p.recordTimedMove(s,{uid:"a",from:83,to:85,serverNow:12});
 assert.deepEqual(s.players.map(x=>x.firstGoalOrder),[3,2,1]);
 assert.equal(p.settleTimedMatch(s,s.endsAt).result.winnerUid,"b");
});
test("same accumulated advance without a goal ends in a draw",()=>{
 let s=p.startTimedMatch(["a","b"],10);
 s=p.recordTimedMove(s,{uid:"a",from:0,to:9,serverNow:11});
 s=p.recordTimedMove(s,{uid:"b",from:0,to:9,serverNow:12});
 assert.equal(p.settleTimedMatch(s,s.endsAt).result.status,"DRAW");
});
test("reaching the goal a second time does not overwrite earliest arrival",()=>{
 let s=p.startTimedMatch(["a","b"],10);
 s=p.recordTimedMove(s,{uid:"a",from:84,to:85,serverNow:11});
 s=p.recordTimedMove(s,{uid:"b",from:84,to:85,serverNow:12});
 s=p.recordTimedMove(s,{uid:"a",from:84,to:85,serverNow:13});
 s=p.recordTimedMove(s,{uid:"b",from:84,to:85,serverNow:14});
 assert.deepEqual(s.players.map(x=>x.firstGoalOrder),[1,2]);
 assert.equal(p.settleTimedMatch(s,s.endsAt).result.winnerUid,"a");
});
