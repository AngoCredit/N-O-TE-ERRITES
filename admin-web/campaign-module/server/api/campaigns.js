import {createCampaignHandler} from '../lib/campaign-core.mjs';
import {createCampaignStore} from '../lib/campaign-store.mjs';
import {verifiedAdmin} from '../lib/model.mjs';
export default async function handler(req,res) {
 const send=(status,body)=>{
  res.statusCode=status;res.setHeader('Content-Type','application/json; charset=utf-8');
  res.setHeader('X-Content-Type-Options','nosniff');
  res.setHeader('Cache-Control',req.method==='GET'&&status===200?'public, max-age=0, s-maxage=15':'private, no-store');
  res.end(JSON.stringify(body));
 };
 if(!['GET','POST'].includes(req.method))return send(405,{error:'Método não permitido.'});
 if(req.method==='POST'&&!/^application\/json(?:\s*;|$)/i.test(req.headers?.['content-type']??''))return send(415,{error:'Formato inválido.'});
 let body=req.body;
 try{
  if(req.method==='POST'){
   if(typeof body==='string'){if(Buffer.byteLength(body)>75000)return send(413,{error:'Pedido demasiado grande.'});body=JSON.parse(body);}
   if(!body||Buffer.byteLength(JSON.stringify(body))>75000)return send(413,{error:'Pedido demasiado grande.'});
  }
 }catch{return send(400,{error:'Pedido inválido.'});}
 // The flag controls public and admin usage; authentication is always checked on POST.
 try{
  const handle=createCampaignHandler({
   verifyToken:async token=>(await import('../lib/firebase-server.mjs')).verifyToken(token),
   isAdmin:claims=>verifiedAdmin(claims,process.env.ADMIN_UID),
   store:{read:()=>createCampaignStore().read(),write:(...args)=>createCampaignStore().write(...args)},
   enabled:()=>process.env.CAMPAIGNS_ENABLED==='true'
  });
  const result=await handle({method:req.method,auth:req.headers?.authorization,body});return send(result.status,result.body);
 }catch{return send(503,{error:'Campanhas temporariamente indisponíveis.'});}
}
