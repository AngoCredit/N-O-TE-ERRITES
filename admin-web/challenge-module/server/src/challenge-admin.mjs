// Deliberately temporary, non-purchased credits; separate from the live wallet.
export function renderChallengeAdmin(root,{submit,active=()=>true}){
 const el=(tag,txt)=>{const e=document.createElement(tag);if(txt!==undefined)e.textContent=txt;return e};
 const section=el('section');section.className='panel';section.style.marginTop='18px';
 section.append(el('h2','Poderes do desafio · teste privado'),el('p','Só créditos de teste para salas à espera. Expiram com a sala e não representam pagamentos nem saldos permanentes.'));
 const form=el('div');form.style.display='grid';form.style.gap='10px';section.append(form);
 const code=el('input');code.placeholder='Código de 12 caracteres';code.maxLength=12;code.setAttribute('aria-label','Código da sala');
 const lookup=el('button','Consultar sala');lookup.className='secondary';lookup.type='button';
 const target=el('select');target.setAttribute('aria-label','Jogador destinatário');
 const diamond=el('input');diamond.type='number';diamond.min=0;diamond.max=100;diamond.value='0';diamond.setAttribute('aria-label','Diamantes de teste');
 const hat=el('input');hat.type='number';hat.min=0;hat.max=10;hat.value='0';hat.setAttribute('aria-label','Chapéus de teste');
 const reason=el('input');reason.placeholder='Motivo da oferta de teste';reason.maxLength=120;reason.setAttribute('aria-label','Motivo');
 const credit=el('button','Atribuir oferta de teste');credit.type='button';credit.className='primary';credit.disabled=true;
 const status=el('p');status.setAttribute('role','status');status.className='muted';
 const list=el('div');const audit=el('div');const label=(name,input)=>{const l=el('label',name);l.style.display='grid';l.style.gap='5px';l.append(input);return l};
 form.append(label('Código da sala',code),lookup,label('Jogador',target),label('Diamantes (+)',diamond),label('Chapéus (+)',hat),label('Motivo',reason),credit,status,list,audit);root.append(section);
 let room=null,busy=false,pending=null;
 function refresh(r){
  if(!active())return;
  room=r;target.replaceChildren();list.replaceChildren();audit.replaceChildren();
  for(const p of r.players){const o=el('option',p.name+' · '+p.color);o.value=p.color;target.append(o);list.append(el('p',p.name+' · '+p.diamonds+' diamantes · '+p.hats+' chapéus'))}
  audit.append(el('h3','Auditoria temporária'));
  for(const a of r.audit) audit.append(el('p',a.color+' · +'+a.diamonds+' diamantes · +'+a.hats+' chapéus · '+a.reason+' · '+new Date(a.at).toLocaleString('pt-PT')));
  credit.disabled=r.status!=='WAITING';
  status.textContent=r.status==='WAITING'?'Sala pronta para ofertas de teste.':'Sala já iniciada ou encerrada.';
 }
 async function run(body){if(busy)return;busy=true;lookup.disabled=true;credit.disabled=true;try{const r=await submit(body);if(!active())return;pending=null;refresh(r)}catch(e){if(active())status.textContent=e.message||'Consulta indisponível.';if(e.status>=400&&e.status<500&&e.status!==429)pending=null}finally{busy=false;if(active()){lookup.disabled=false;credit.disabled=(!room||room.status!=='WAITING')&&!pending;credit.textContent=pending?'Repetir mesma oferta':'Atribuir oferta de teste'}}}
 lookup.onclick=()=>{if(pending){if(!confirm('Existe uma oferta pendente. Consultar sem repetir?'))return;pending=null;}const c=code.value.trim().toUpperCase();if(!/^[A-F0-9]{12}$/.test(c)){status.textContent='Código inválido.';return}room=null;credit.disabled=true;run({protocol:151,op:'adminInspect',code:c})};
 code.oninput=()=>{if(!pending){room=null;credit.disabled=true}};
 credit.onclick=()=>{
  if(pending){run(pending);return}
  if(!room||room.status!=='WAITING'||code.value.trim().toUpperCase()!==room.code)return;
  const d=Number(diamond.value),h=Number(hat.value),r=reason.value.trim(),p=room.players.find(p=>p.color===target.value);
  if(!p||!Number.isInteger(d)||d<0||d>100||!Number.isInteger(h)||h<0||h>10||d+h===0||r.length<3||r.length>120){status.textContent='Confirma quantidade e motivo.';return}
  if(!confirm('Atribuir '+d+' diamantes e '+h+' chapéus de TESTE a '+p.name+'?'))return;
  const id=crypto.randomUUID().replaceAll('-','');
  pending={protocol:151,op:'adminGrant',code:room.code,revision:room.revision,id,color:p.color,diamonds:d,hats:h,reason:r};
  run(pending);
 };
}
