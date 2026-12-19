import test from 'node:test';
import assert from 'node:assert/strict';
import {emptyCatalog,validateContent,validCatalog,publicFeed,mutate,createCampaignHandler,validImage} from './campaign-core.mjs';
import {createCampaignStore,CAS} from './campaign-store.mjs';
const now=Date.UTC(2026,11,19,19,0),id='12345678-1234-4123-8123-123456789abc';
const base={title:'Desafio',body:'Participa no evento.',kind:'event',theme:'gold',icon:'trophy',presentation:'popup',startMs:now+60000,endMs:now+3600000,priority:50,image:''};
const save=(c,content=base)=>mutate(c,{op:'save',expectedRevision:c.revision,id:null,content},now,()=>id);
const change=(c,action)=>mutate(c,{op:'status',expectedRevision:c.revision,id,action},now);
test('valid content; reject extra financial fields, external links, controls and invalid schedules',()=>{
 assert(validateContent(base));
 for(const x of [{...base,coins:100},{...base,image:'https://example.com/image'},{...base,title:'x\n'},{...base,endMs:base.startMs},{...base,priority:101},{...base,body:'x'.repeat(281)},{...base,presentation:'forced'}])assert(!validateContent(x));
 assert(!validImage('data:image/svg+xml;base64,abc'));
 assert(!validImage('data:image/webp;base64,AAAA'));
});
test('draft, scheduled, active, end, pause, edit, archive, removal',()=>{
 let c=save(emptyCatalog()).next;assert(validCatalog(c));assert.equal(c.items[0].status,'draft');assert.equal(publicFeed(c,now+120000).items.length,0);
 c=change(c,'publish').next;assert.equal(publicFeed(c,now).items.length,0);assert.equal(publicFeed(c,now+60000).items.length,1);assert.equal(publicFeed(c,base.endMs).items.length,0);
 assert.equal(mutate(c,{op:'save',id,expectedRevision:c.revision,content:base},now).status,409);
 c=change(c,'pause').next;assert.equal(publicFeed(c,now+120000).items.length,0);
 c=mutate(c,{op:'save',id,expectedRevision:c.revision,content:{...base,title:'Atualização'}},now).next;
 assert.equal(c.items[0].revision,2);assert.equal(c.items[0].status,'draft');
 c=change(c,'archive').next;c=change(c,'remove').next;assert.equal(c.items.length,0);assert.equal(c.audit.length,6);
});
test('public feed only returns allowed active fields',()=>{let c=change(save(emptyCatalog()).next,'publish').next;const f=publicFeed(c,now+120000);assert.equal(f.items[0].title,base.title);assert.equal(f.items[0].status,undefined);assert.equal(f.audit,undefined);assert.equal(f.revision,undefined);assert.equal(f.items[0].updatedAt,undefined);});
test('cannot publish expired, archive live, remove draft, or mutate stale revision',()=>{
 const c=save(emptyCatalog()).next;
 assert.equal(mutate(c,{op:'status',expectedRevision:c.revision,id,action:'publish'},base.endMs).status,409);
 assert.equal(change(c,'remove').status,409);
 assert.equal(change(change(c,'publish').next,'archive').status,409);
 assert.equal(mutate(c,{op:'status',expectedRevision:0,id,action:'publish'},now).status,409);
});
function fixture({admin=true,enabled=true,conflict=false}={}){let state=emptyCatalog(),reads=0,writes=0;const h=createCampaignHandler({store:{read:async()=>{reads++;return state;},write:async(rev,next)=>{writes++;if(conflict||rev!==state.revision)return false;state=next;return true;}},verifyToken:async()=>({uid:'u'}),isAdmin:()=>admin,enabled:()=>enabled,now:()=>now,newId:()=>id});return {h,counts:()=>({reads,writes})};}
const auth='Bearer '+ 'x'.repeat(30);
test('POST unauthenticated and non-admin fail before storage',async()=>{let f=fixture();assert.equal((await f.h({method:'POST',body:{op:'list'}})).status,401);assert.deepEqual(f.counts(),{reads:0,writes:0});f=fixture({admin:false});assert.equal((await f.h({method:'POST',auth,body:{op:'list'}})).status,403);assert.deepEqual(f.counts(),{reads:0,writes:0});});
test('disabled flag and invalid method never access storage',async()=>{const f=fixture({enabled:false});assert.equal((await f.h({method:'GET'})).status,503);assert.equal((await f.h({method:'DELETE'})).status,405);assert.deepEqual(f.counts(),{reads:0,writes:0});});
test('authorized create + admin list, public list excludes drafts',async()=>{const f=fixture();assert.equal((await f.h({method:'POST',auth,body:{op:'save',id:null,expectedRevision:0,content:base}})).status,200);assert.equal((await f.h({method:'POST',auth,body:{op:'list'}})).body.items.length,1);assert.equal((await f.h({method:'GET'})).body.items.length,0);});
test('CAS conflict never reports false publication',async()=>{const f=fixture({conflict:true});const r=await f.h({method:'POST',auth,body:{op:'save',id:null,expectedRevision:0,content:base}});assert.equal(r.status,409);assert.equal((await f.h({method:'GET'})).body.items.length,0);});
test('invalid datastore fails closed',async()=>{const h=createCampaignHandler({store:{read:async()=>({revision:2,items:[{bad:true}],audit:[]})},enabled:()=>true});assert.equal((await h({method:'GET'})).status,503);});
test('Redis only uses dedicated key, bounded JSON and atomic compare-and-set',async()=>{
 const calls=[];const store=createCampaignStore({url:'https://example.upstash.io',token:'x'.repeat(30),fetchImpl:async(url,options)=>{const cmd=JSON.parse(options.body);calls.push(cmd);assert.equal(options.redirect,'error');return {ok:true,json:async()=>({result:cmd[0]==='GET'?null:1})};}});
 assert.deepEqual(await store.read(),emptyCatalog());assert(await store.write(0,save(emptyCatalog()).next));
 assert.deepEqual(calls[0],['GET','nte:{campaigns-v1}:catalog']);assert.equal(calls[1][0],'EVAL');assert.equal(calls[1][1],CAS);assert.equal(calls[1][3],'nte:{campaigns-v1}:catalog');
 assert.throws(()=>createCampaignStore({url:'https://untrusted.invalid',token:'x'.repeat(30)}));
});
test('a real small WebP is accepted, oversized dimensions and noncanonical payload rejected',()=>{
 const image='data:image/webp;base64,UklGRjoAAABXRUJQVlA4IC4AAADQAQCdASoQABAAAUAmJaACdLoB+AADsAD+8GAv/2tD6d36tD+W7/43ZCofZQAA';
 assert(validImage(image));
 const b=Buffer.from(image.slice(23),'base64');b.writeUInt16LE(961,26);
 assert(!validImage('data:image/webp;base64,'+b.toString('base64')));
 assert(!validImage(image+'='));
});
