const themes={gold:{label:'Ouro',bg:'#382b11',accent:'#f2c66d'},emerald:{label:'Esmeralda',bg:'#0a332b',accent:'#68e4b7'},violet:{label:'Violeta',bg:'#35204f',accent:'#d9b2ff'},ocean:{label:'Oceano',bg:'#14334d',accent:'#91d8ff'}};
const kinds={event:'Evento',notice:'Comunicado',reward:'Prémio virtual (anúncio)',news:'Novidade'};
const icons={trophy:'🏆',gift:'🎁',star:'✦',dice:'🎲',megaphone:'📣'};
const presentations={banner:'Banner no lobby',popup:'Aviso visual + banner'};
const states={draft:'Rascunho',scheduled:'Agendada',active:'Ativa',ended:'Terminada',paused:'Pausada',archived:'Arquivada'};
const fmt=t=>new Date(t).toLocaleString('pt-PT',{dateStyle:'short',timeStyle:'short'});
const inputDate=t=>{const d=new Date(t);return new Date(t-d.getTimezoneOffset()*60000).toISOString().slice(0,16);};
const el=(tag,attrs={},...children)=>{const node=document.createElement(tag);for(const [k,v] of Object.entries(attrs)){if(k==='class')node.className=v;else if(k==='style')Object.assign(node.style,v);else if(k==='text')node.textContent=v;else if(k==='value')node.value=v;else if(k==='disabled')node.disabled=v;else node.setAttribute(k,v);}for(const child of children.flat())if(child!==null&&child!==undefined)node.append(child instanceof Node?child:document.createTextNode(String(child)));return node;};
const button=(label,fn,primary=false)=>{const b=el('button',{type:'button',class:primary?'primary':'secondary'},label);b.onclick=fn;return b;};
const select=(options,value)=>{const node=el('select');for(const [k,label] of Object.entries(options))node.append(el('option',{value:k},label));node.value=value;return node;};
const field=(label,node)=>el('label',{style:{display:'grid',gap:'6px',fontWeight:'600'}},label,node);
const safeImage=x=>typeof x==='string'&&/^data:image\/webp;base64,[A-Za-z0-9+/]+={0,2}$/.test(x)&&x.length<64030;
function banner(data){
 const palette=themes[data.theme]||themes.gold;
 const card=el('div',{style:{background:`linear-gradient(125deg,${palette.bg},#171923)`,border:'1px solid '+palette.accent,borderRadius:'18px',padding:'18px',display:'grid',gap:'10px',color:'#fff',minWidth:'0',overflow:'hidden'}});
 if(safeImage(data.image)){const img=el('img',{src:data.image,alt:'Imagem da campanha',style:{width:'100%',maxHeight:'180px',objectFit:'cover',borderRadius:'12px'}});card.append(img);}
 card.append(el('div',{style:{color:palette.accent,fontSize:'13px',fontWeight:'700'}},(icons[data.icon]||icons.star)+'  '+(kinds[data.kind]||'Evento')),
  el('strong',{style:{fontSize:'24px',lineHeight:'1.1',overflowWrap:'anywhere'}},data.title||'Título da campanha'),
  el('div',{style:{fontSize:'14px',lineHeight:'1.5',overflowWrap:'anywhere'}},data.body||'Mensagem da campanha'),
  el('small',{style:{color:palette.accent}},data.startMs&&data.endMs?fmt(data.startMs)+' — '+fmt(data.endMs):'Define o horário'));
 return card;
}
async function encodeImage(file){
 if(!file||!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>8*1024*1024)throw Error('Seleciona uma imagem PNG, JPEG ou WebP até 8 MB.');
 const bitmap=await createImageBitmap(file);
 try{
  if(bitmap.width*bitmap.height>25000000)throw Error('Imagem demasiado grande.');
  const canvas=document.createElement('canvas'),ratio=Math.min(1,960/bitmap.width,960/bitmap.height);
  canvas.width=Math.max(1,Math.round(bitmap.width*ratio));canvas.height=Math.max(1,Math.round(bitmap.height*ratio));
  canvas.getContext('2d').drawImage(bitmap,0,0,canvas.width,canvas.height);
  for(const q of [.8,.65,.5,.38,.25]){const result=canvas.toDataURL('image/webp',q);if(safeImage(result))return result;}
  throw Error('Imagem demasiado complexa. Reduz a dimensão e tenta novamente.');
 }finally{bitmap.close();}
}
export function renderCampaigns(root,{config,submit,active=()=>true}){
 let catalog=config,editing=null,image='',busy=false;
 const status=el('p',{role:'status',class:'live-meta'}),list=el('div',{style:{display:'grid',gap:'12px',marginTop:'12px'}}),preview=el('div'),form=el('form',{style:{display:'grid',gap:'12px'}});
 const title=el('input',{required:'',maxlength:'72',placeholder:'Ex.: Desafio de fim de semana'}),body=el('textarea',{required:'',maxlength:'280',rows:'4',placeholder:'Mensagem para os jogadores',style:{width:'100%',resize:'vertical',padding:'10px',color:'inherit',background:'#14151a',border:'1px solid #444854',borderRadius:'8px'}}),
 kind=select(kinds,'event'),theme=select(Object.fromEntries(Object.entries(themes).map(([k,v])=>[k,v.label])),'gold'),icon=select(Object.fromEntries(Object.entries(icons).map(([k,v])=>[k,v])),'trophy'),presentation=select(presentations,'popup'),
 start=el('input',{type:'datetime-local',required:''}),end=el('input',{type:'datetime-local',required:''}),priority=el('input',{type:'number',min:'0',max:'100',value:'50',required:''}),
 upload=el('input',{type:'file',accept:'image/png,image/jpeg,image/webp'}),removeImage=button('Remover imagem',()=>{image='';upload.value='';showPreview();}),
 save=el('button',{type:'submit',class:'primary'},'Guardar rascunho'),heading=el('h2',{},'Nova campanha');
 function data(){return {title:title.value.trim(),body:body.value.trim().replace(/\s+/g,' '),kind:kind.value,theme:theme.value,icon:icon.value,presentation:presentation.value,startMs:new Date(start.value).getTime(),endMs:new Date(end.value).getTime(),priority:Number(priority.value),image};}
 function showPreview(){preview.replaceChildren(banner(data()));}
 function fill(item){
  editing=item?.id??null;image=item?.image??'';upload.value='';
  title.value=item?.title??'';body.value=item?.body??'';kind.value=item?.kind??'event';theme.value=item?.theme??'gold';icon.value=item?.icon??'trophy';presentation.value=item?.presentation??'popup';
  const base=Math.ceil(Date.now()/60000)*60000;start.value=inputDate(item?.startMs??base);end.value=inputDate(item?.endMs??base+86400000);priority.value=String(item?.priority??50);
  heading.textContent=editing?'Editar campanha':'Nova campanha';showPreview();
 }
 const errors=(e)=>{if(active())status.textContent=e?.message||'Operação indisponível. Atualiza antes de repetir.';};
 async function act(payload){
  if(busy||!active())return false;
  busy=true;save.disabled=true;list.querySelectorAll('button').forEach(b=>b.disabled=true);status.textContent='A guardar…';
  try{const response=await submit({...payload,expectedRevision:catalog.revision});if(!active())return false;catalog=response;drawList();status.textContent='Alterações guardadas.';return true;}
  catch(e){errors(e);return false;}
  finally{if(active()){busy=false;save.disabled=false;list.querySelectorAll('button').forEach(b=>b.disabled=false);}}
 }
 function drawList(){
  list.replaceChildren();
  if(!catalog.items?.length){list.append(el('p',{class:'muted'},'Ainda não existem campanhas. Cria o primeiro rascunho.'));return;}
  for(const item of [...catalog.items].sort((a,b)=>b.updatedAt-a.updatedAt)){
   const controls=el('div',{style:{display:'flex',gap:'8px',flexWrap:'wrap'}});
   const action=(a,label)=>button(label,async()=>{if(busy)return;if(['publish','archive','remove'].includes(a)&&!window.confirm(label+' esta campanha?'))return;if(await act({op:'status',id:item.id,action:a})&&editing===item.id)fill(null);},a==='publish');
   if(['draft','paused'].includes(item.status))controls.append(button('Editar',()=>{fill(item);heading.scrollIntoView({block:'start'});}),action('publish','Publicar'));
   if(item.status==='published')controls.append(action('pause','Pausar'));
   if(['draft','paused'].includes(item.status))controls.append(action('archive','Arquivar'));
   if(item.status==='archived')controls.append(action('remove','Eliminar'));
   const state=states[item.state]||'Desconhecido';
   const wrap=el('div',{style:{border:'1px solid #353743',borderRadius:'14px',padding:'14px',display:'grid',gridTemplateColumns:'minmax(0,1fr)',gap:'10px'}},
    el('div',{style:{display:'flex',gap:'10px',alignItems:'center',flexWrap:'wrap'}},el('strong',{},item.title),el('span',{style:{padding:'4px 10px',borderRadius:'999px',background:item.state==='active'?'#164d38':'#30313b',color:item.state==='active'?'#96f0b5':'#e2d3ac'}},state)),
    el('small',{class:'muted'},fmt(item.startMs)+' → '+fmt(item.endMs)+' · '+(kinds[item.kind]||'')),controls);
   list.append(wrap);
  }
  audit.replaceChildren(...(catalog.audit||[]).slice(0,12).map(x=>el('li',{},fmt(x.at)+' · '+({create:'Criada',edit:'Editada',publish:'Publicada',pause:'Pausada',archive:'Arquivada',remove:'Eliminada'}[x.action]||x.action)+' · '+x.title)));
 }
 const audit=el('ul',{style:{margin:'8px 0',paddingLeft:'22px',lineHeight:'1.7'}});
 const grid=el('div',{style:{display:'grid',gridTemplateColumns:'repeat(auto-fit,minmax(min(100%,290px),1fr))',gap:'24px',alignItems:'start'}},
  el('div',{},heading,form),el('div',{},el('h3',{},'Pré-visualização no jogo'),preview,el('p',{class:'muted'},'O aviso visual aparece no lobby; não interrompe partidas.')));
 form.append(field('Título',title),field('Mensagem',body),field('Categoria',kind),field('Tema visual',theme),field('Ícone',icon),field('Apresentação',presentation),
  el('div',{style:{display:'grid',gridTemplateColumns:'repeat(auto-fit,minmax(180px,1fr))',gap:'10px'}},field('Início',start),field('Fim',end)),
  el('small',{class:'muted'},'Fuso horário do navegador: '+Intl.DateTimeFormat().resolvedOptions().timeZone+'. Os horários são armazenados em UTC.'),
  field('Prioridade (0–100)',priority),field('Imagem opcional',upload),removeImage,
  el('small',{class:'muted'},'Prémios são apenas anúncios; não são creditadas fichas automaticamente. Não publiques dados pessoais.'),
  el('div',{style:{display:'flex',gap:'8px',flexWrap:'wrap'}},save,button('Novo rascunho',()=>fill(null))),status);
 root.replaceChildren(el('section',{class:'panel'},grid),el('section',{class:'panel',style:{marginTop:'16px'}},el('h2',{},'Campanhas'),list),el('section',{class:'panel',style:{marginTop:'16px'}},el('h2',{},'Histórico de alterações'),audit));
 for(const input of [title,body,kind,theme,icon,presentation,start,end,priority])input.addEventListener('input',showPreview);
 upload.onchange=async()=>{if(busy)return;busy=true;save.disabled=true;try{if(upload.files?.[0]){image=await encodeImage(upload.files[0]);if(active())showPreview();}}catch(e){errors(e);upload.value='';}finally{busy=false;if(active())save.disabled=false;}};
 form.onsubmit=async e=>{e.preventDefault();if(!form.reportValidity()||busy)return;const content=data();if(!content.title||!content.body||!Number.isFinite(content.startMs)||content.endMs<content.startMs+60000){status.textContent='Verifica título, mensagem e datas.';return;}if(await act({op:'save',id:editing,content}))fill(null);};
 fill(null);drawList();
}
