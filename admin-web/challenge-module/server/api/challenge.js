import {createChallengeHandler} from '../lib/challenge-handler.mjs';
import {createChallengeStore} from '../lib/challenge-store.mjs';
import {verifiedAdmin} from '../lib/model.mjs';
export default async function handler(req,res){
 const send=(status,body)=>{res.statusCode=status;res.setHeader('Content-Type','application/json; charset=utf-8');res.setHeader('Cache-Control','private, no-store');res.setHeader('X-Content-Type-Options','nosniff');res.end(JSON.stringify(body))};
 if(req.method!=='POST')return send(405,{error:'Método inválido.'});
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers?.['content-type']??''))return send(415,{error:'Formato inválido.'});
 if(process.env.CHALLENGE_PILOT_ENABLED!=='true')return send(503,{error:'Desafio ainda desativado.'});
 let body=req.body;try{if(typeof body==='string'){if(Buffer.byteLength(body)>4096)return send(413,{error:'Pedido demasiado grande.'});body=JSON.parse(body)}if(!body||Buffer.byteLength(JSON.stringify(body))>4096)return send(413,{error:'Pedido inválido.'})}catch{return send(400,{error:'Pedido inválido.'})}
 try{
  const firebase=()=>import('../lib/firebase-server.mjs');
  const fn=createChallengeHandler({store:createChallengeStore(),verifyToken:async t=>(await firebase()).verifyToken(t),isGamePlayer:async u=>(await firebase()).isGamePlayer(u),loadAvatarProfiles:async ids=>(await firebase()).loadChallengeAvatarPhotos(ids),enabled:()=>true,isAdmin:c=>verifiedAdmin(c,process.env.ADMIN_UID),adminEnabled:()=>process.env.CHALLENGE_TEST_GRANTS_ENABLED==='true'});
  const result=await fn({method:req.method,auth:req.headers?.authorization,body});return send(result.status,result.body);
 }catch{return send(503,{error:'Desafio temporariamente indisponível.'})}
}
