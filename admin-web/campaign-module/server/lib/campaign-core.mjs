import {randomUUID} from 'node:crypto';
export const MAX_ITEMS=24,MAX_BYTES=600000,MAX_IMAGE=48000;
const kinds=['event','notice','reward','news'],themes=['gold','emerald','violet','ocean'];
const icons=['trophy','gift','star','dice','megaphone'];
const modes=['banner','popup'];
const fields=['title','body','kind','theme','icon','presentation','startMs','endMs','priority','image'];
const statuses=['draft','published','paused','archived'];
const DAY=86400000;
export const emptyCatalog=()=>({revision:0,items:[],audit:[]});
const record=x=>x!==null&&typeof x==='object'&&!Array.isArray(x);
const exact=(obj,keys)=>record(obj)&&Object.keys(obj).length===keys.length&&keys.every(k=>Object.hasOwn(obj,k));
const idOk=x=>typeof x==='string'&&/^[a-f0-9-]{36}$/.test(x);
const integer=(x,min,max)=>Number.isSafeInteger(x)&&x>=min&&x<=max;
const safeText=(x,max)=>typeof x==='string'&&x.trim()===x&&x.length>0&&x.length<=max&&!/[\x00-\x1f\x7f]/.test(x);
export function validImage(image){
 if(image==='')return true;
 if(typeof image!=='string'||image.length>Math.ceil(MAX_IMAGE/3)*4+30||!/^data:image\/webp;base64,[A-Za-z0-9+/]+={0,2}$/.test(image))return false;
 const raw=image.slice(23), b=Buffer.from(raw,'base64');
 if(b.length<30||b.length>MAX_IMAGE||b.toString('base64')!==raw||b.toString('ascii',0,4)!=='RIFF'||b.toString('ascii',8,12)!=='WEBP'||b.readUInt32LE(4)!==b.length-8)return false;
 const tag=b.toString('ascii',12,16),len=b.readUInt32LE(16);if(len+20>b.length)return false;
 let w,h;
 if(tag==='VP8X'&&len===10){w=1+b.readUIntLE(24,3);h=1+b.readUIntLE(27,3);if(b[20]&2)return false;} // no animated images
 else if(tag==='VP8 '&&len>=10&&b[23]===157&&b[24]===1&&b[25]===42){w=b.readUInt16LE(26)&16383;h=b.readUInt16LE(28)&16383;}
 else if(tag==='VP8L'&&len>=5&&b[20]===47){const n=b.readUInt32LE(21);w=(n&16383)+1;h=((n>>>14)&16383)+1;}
 else return false;
 return integer(w,1,960)&&integer(h,1,960);
}
export function validateContent(x){
 return exact(x,fields)&&safeText(x.title,72)&&safeText(x.body,280)&&kinds.includes(x.kind)&&themes.includes(x.theme)&&icons.includes(x.icon)&&modes.includes(x.presentation)&&integer(x.startMs,Date.UTC(2020,0,1),Date.UTC(2100,0,1))&&integer(x.endMs,x.startMs+60000,x.startMs+90*DAY)&&integer(x.priority,0,100)&&validImage(x.image);
}
function contentOf(x){return Object.fromEntries(fields.map(k=>[k,x[k]]));}
export function validCatalog(c){
 return exact(c,['revision','items','audit'])&&integer(c.revision,0,Number.MAX_SAFE_INTEGER-1)&&Array.isArray(c.items)&&c.items.length<=MAX_ITEMS&&new Set(c.items.map(x=>x?.id)).size===c.items.length&&c.items.every(x=>exact(x,[...fields,'id','revision','status','updatedAt'])&&idOk(x.id)&&integer(x.revision,1,Number.MAX_SAFE_INTEGER-1)&&statuses.includes(x.status)&&integer(x.updatedAt,0,Number.MAX_SAFE_INTEGER)&&validateContent(contentOf(x)))&&Array.isArray(c.audit)&&c.audit.length<=80&&c.audit.every(x=>exact(x,['id','action','at','title'])&&idOk(x.id)&&['create','edit','publish','pause','archive','remove'].includes(x.action)&&integer(x.at,0,Number.MAX_SAFE_INTEGER)&&safeText(x.title,72))&&Buffer.byteLength(JSON.stringify(c))<=MAX_BYTES;
}
export function viewStatus(x,now){
 return x.status!=='published'?x.status:now<x.startMs?'scheduled':now>=x.endMs?'ended':'active';
}
export function publicFeed(c,now){
 if(!validCatalog(c))throw Error('CATALOG_INVALID');
 return {ok:true,serverNow:now,items:c.items.filter(x=>viewStatus(x,now)==='active').sort((a,b)=>b.priority-a.priority||a.startMs-b.startMs||a.id.localeCompare(b.id)).slice(0,4).map(x=>({...contentOf(x),id:x.id,revision:x.revision}))};
}
export function adminView(c,now){
 if(!validCatalog(c))throw Error('CATALOG_INVALID');
 return {ok:true,serverNow:now,revision:c.revision,items:c.items.map(x=>({...x,state:viewStatus(x,now)})),audit:c.audit};
}
const err=(status,error)=>({status,body:{error}});
export function mutate(c,body,now,newId=randomUUID){
 if(!validCatalog(c))return err(503,'Catálogo indisponível.');
 if(!record(body)||!integer(body.expectedRevision,0,Number.MAX_SAFE_INTEGER))return err(400,'Pedido inválido.');
 if(body.expectedRevision!==c.revision)return err(409,'O catálogo mudou. Atualiza antes de repetir.');
 let items=c.items.slice(),item,action;
 if(body.op==='save'){
  if(!exact(body,['op','expectedRevision','id','content'])||!(body.id===null||idOk(body.id))||!validateContent(body.content))return err(400,'Conteúdo ou horário inválido.');
  const index=items.findIndex(i=>i.id===body.id);
  if(body.id===null){
   if(items.length>=MAX_ITEMS)return err(409,'Limite do catálogo. Arquiva e elimina campanhas antigas.');
   const id=newId();if(!idOk(id)||items.some(x=>x.id===id))return err(503,'Não foi possível gerar o identificador.');
   item={...body.content,id,revision:1,status:'draft',updatedAt:now};items.push(item);action='create';
  }else{
   if(index<0)return err(404,'Campanha não encontrada.');
   const old=items[index];if(!['draft','paused'].includes(old.status))return err(409,'Pausa a campanha antes de editar.');
   item={...body.content,id:old.id,revision:old.revision+1,status:'draft',updatedAt:now};items[index]=item;action='edit';
  }
 }else if(body.op==='status'){
  if(!exact(body,['op','expectedRevision','id','action'])||!idOk(body.id)||!['publish','pause','archive','remove'].includes(body.action))return err(400,'Pedido inválido.');
  const i=items.findIndex(x=>x.id===body.id);if(i<0)return err(404,'Campanha não encontrada.');
  const old=items[i];action=body.action;item=old;
  if(action==='publish'){
   if(!['draft','paused'].includes(old.status)||old.endMs<=now)return err(409,'Campanha terminada ou não publicável.');
   item={...old,status:'published',updatedAt:now};items[i]=item;
  }else if(action==='pause'){
   if(old.status!=='published')return err(409,'Campanha não publicada.');
   item={...old,status:'paused',updatedAt:now};items[i]=item;
  }else if(action==='archive'){
   if(old.status==='published'||old.status==='archived')return err(409,'Pausa antes de arquivar.');
   item={...old,status:'archived',updatedAt:now};items[i]=item;
  }else{
   if(old.status!=='archived')return err(409,'Arquiva antes de eliminar.');
   items.splice(i,1);
  }
 }else return err(400,'Operação inválida.');
 const next={revision:c.revision+1,items,audit:[{id:item.id,action,at:now,title:item.title},...c.audit].slice(0,80)};
 if(!validCatalog(next))return err(400,'Catálogo excede o limite permitido.');
 return {status:200,body:adminView(next,now),next};
}
export function createCampaignHandler({store,verifyToken,isAdmin,enabled=()=>false,now=Date.now,newId=randomUUID}){
 return async function handle({method,auth,body}){
  if(method!=='GET'&&method!=='POST')return err(405,'Método não permitido.');
  if(method==='POST'){
   const token=typeof auth==='string'&&auth.match(/^Bearer ([A-Za-z0-9._-]{20,8192})$/)?.[1];
   if(!token)return err(401,'Autenticação necessária.');
   let claims;try{claims=await verifyToken(token);}catch{return err(401,'Sessão inválida ou expirada.');}
   if(!isAdmin(claims))return err(403,'Sem autorização administrativa.');
  }
  if(!enabled())return err(503,'Campanhas ainda desativadas.');
  try{
   const c=await store.read();if(!validCatalog(c))return err(503,'Catálogo indisponível.');
   const time=now();
   if(method==='GET')return {status:200,body:publicFeed(c,time)};
   if(exact(body,['op'])&&body.op==='list')return {status:200,body:adminView(c,time)};
   const out=mutate(c,body,time,newId);
   if(out.next&&!(await store.write(c.revision,out.next)))return err(409,'O catálogo mudou. Atualiza antes de repetir.');
   return {status:out.status,body:out.body};
  }catch{return err(503,'Campanhas temporariamente indisponíveis.');}
 };
}
