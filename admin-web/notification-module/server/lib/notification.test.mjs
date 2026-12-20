import {test} from 'node:test';import assert from 'node:assert/strict';
import {createNotificationHandler} from './notification-handler.mjs';import {createFcmSender,TOPIC} from './notification-provider.mjs';
import {createNotificationStore} from './notification-store.mjs';
const admin={uid:'admin1',aud:'rede-girassol',email:'bytekwanza@gmail.com',email_verified:true,firebase:{sign_in_provider:'google.com'}};
const player={...admin,uid:'player1',email:'player@test.invalid'};
const token='a'.repeat(40),requestId='a'.repeat(36),auth='Bearer '+'x'.repeat(50);
const body={mode:'send',audience:'all',uid:null,title:'Aviso',message:'Nova atualização',category:'atualizacao',requestId};
function fixture(opts={}){const calls=[],records=[];const store={history:async()=>[],reserve:async()=>1,deviceQuota:async()=>1,register:async(...a)=>{calls.push(['register',...a]);return 1},tokens:async()=>[token],record:async e=>records.push(e),...opts.store};const h=createNotificationHandler({verifyToken:async()=>opts.user??admin,isGamePlayer:async uid=>uid==='player1',store,send:async m=>{calls.push(m);return true},getAdminUid:()=> 'admin1',enabled:()=>opts.enabled??true,...opts.overrides});return{h,calls,records};}
const req=(b=body,route='admin')=>({route,method:'POST',authorization:auth,body:b});
test('unauthenticated and normal player cannot send or read admin notifications',async()=>{const f=fixture({user:player});assert.equal((await f.h({...req(),authorization:null})).status,401);assert.equal((await f.h(req())).status,403);assert.equal((await f.h({...req(),method:'GET'})).status,403);assert.equal(f.calls.length,0);});
test('disabled send fails closed but dry run remains available',async()=>{const f=fixture({enabled:false});assert.equal((await f.h(req())).status,503);assert.equal(f.calls.length,0);assert.equal((await f.h(req({...body,mode:'validate'}))).status,200);assert.equal(f.calls[0].dryRun,true);});
test('broadcast fixed target and auditable accepted, not delivered',async()=>{const f=fixture();const r=await f.h(req());assert.equal(r.status,200);assert.equal(f.calls[0].uid,null);assert.equal(f.calls[0].token,null);assert.equal(f.records[0].status,'pending');assert.equal(f.records[1].status,'accepted');});
test('individual only to registered player devices',async()=>{const f=fixture();assert.equal((await f.h(req({...body,audience:'player',uid:'unknown'}))).status,404);assert.equal((await f.h(req({...body,audience:'player',uid:'player1'}))).status,200);assert.equal(f.calls[0].uid,'player1');assert.equal(f.calls[0].token,token);});
test('no device rejects individual, malformed or arbitrary topic rejected',async()=>{const f=fixture({store:{tokens:async()=>[]}});assert.equal((await f.h(req({...body,audience:'player',uid:'player1'}))).status,409);assert.equal((await f.h(req({...body,topic:'other'}))).status,400);assert.equal(f.calls.length,0);});
test('registration is bound to authenticated game player and cannot spoof recipient',async()=>{const f=fixture({user:player});const b={op:'register',token,requestId};assert.equal((await f.h(req({...b,uid:'other'},'device'))).status,400);assert.equal((await f.h(req(b,'device'))).status,200);assert.deepEqual(f.calls[0],['register','player1',token,false]);});
test('unverified or unrelated Firebase user cannot register',async()=>{for(const t of [{...player,email_verified:false},{...player,aud:'wrong'},{...player,uid:'other'}]){const f=fixture({user:t});assert.notEqual((await f.h(req({op:'register',token,requestId},'device'))).status,200);assert.equal(f.calls.length,0);}});
test('rate limit and duplicate prevent sending',async()=>{for(const limit of [0,2]){const f=fixture({store:{reserve:async()=>limit}});assert.equal((await f.h(req())).status,limit===0?429:409);assert.equal(f.calls.length,0);}});
test('audit unavailable before send prevents fanout',async()=>{const f=fixture({store:{record:async()=>{throw Error()}}});assert.equal((await f.h(req())).status,503);assert.equal(f.calls.length,0);});
test('FCM request uses restricted Android package, topic or token, validate_only and no notification payload',async()=>{let q;const send=createFcmSender({getAccessToken:async()=>'test',fetchImpl:async(url,params)=>{q={url,body:JSON.parse(params.body)};return {ok:true,json:async()=>({name:'projects/rede-girassol/messages/1'})}}});await send({title:'T',body:'B',kind:'aviso',uid:null,token:null,dryRun:true,id:requestId});assert.equal(q.body.message.topic,TOPIC);assert.equal(q.body.validate_only,true);assert.equal(q.body.message.android.restricted_package_name,'com.aistudio.naoteerrites.vkpzqw');assert.equal(q.body.message.notification,undefined);await send({title:'T',body:'B',kind:'aviso',uid:'player1',token,dryRun:false,id:requestId});assert.equal(q.body.message.data.targetUid,'player1');assert.equal(q.body.message.token,token);assert.equal(q.body.message.topic,undefined);});
test('Redis store rejects insecure destination, and never uses raw UID as key',async()=>{assert.throws(()=>createNotificationStore({url:'https://example.com/',token:'a'.repeat(30)}));let args;const s=createNotificationStore({url:'https://test.upstash.io/',token:'a'.repeat(30),fetchImpl:async(u,r)=>{args=JSON.parse(r.body);return {ok:true,json:async()=>({result:1})}}});await s.register('player1',token,false);assert.equal(args.slice(3,5).some(x=>x.includes('player1')),false);assert.equal(args.includes(2592000),true);});

test('device status is admin-only, read-only and shows count independently of real send',async()=>{
 const b={mode:'checkDevice',uid:'player1',requestId};
 const f=fixture({enabled:false});const r=await f.h(req(b));
 assert.equal(r.status,200);assert.deepEqual(r.body,{registeredDevices:1,enabled:false});
 assert.equal(f.calls.length,0);assert.equal(f.records.length,0);
 const zero=fixture({store:{tokens:async()=>[]}});
 assert.equal((await zero.h(req(b))).body.registeredDevices,0);
 assert.equal((await fixture({user:player}).h(req(b))).status,403);
 assert.equal((await f.h(req({...b,uid:'other'}))).status,404);
 assert.equal((await f.h(req({...b,token}))).status,400);
 assert.equal((await fixture({store:{reserve:async()=>0}}).h(req(b))).status,429);
});
