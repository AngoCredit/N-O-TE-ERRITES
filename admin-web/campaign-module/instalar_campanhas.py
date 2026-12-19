"""Install and locally validate scheduled campaigns 1.4.0 (build 9)."""
from pathlib import Path
import argparse,datetime as dt,json,os,re,shutil,subprocess,sys,hashlib
ROOT=Path(__file__).resolve().parent
PROJECT="angocredits-projects/nao-te-errites-admin"
REPO="AngoCredit/N-O-TE-ERRITES"
APP="com.aistudio.naoteerrites.vkpzqw"
JAVA=Path("app/src/main/java/com/example")
MARK="// NTE_CAMPAIGNS_140"
def need(ok,msg):
 if not ok:raise RuntimeError(msg)
def read(p):
 need(p.is_file(),f"Ficheiro em falta: {p}")
 return p.read_text(encoding="utf-8-sig")
def once(s,old,new,label):
 need(s.count(old)==1,"Versão local não reconhecida: "+label)
 return s.replace(old,new,1)
def patch_admin_app(s,page):
 if MARK in s:
  need("renderCampaigns($('page')" in s,"Integração parcial.");return s
 anchor="import {drawBoard} from '../public/board-renderer.mjs';"
 s=once(s,anchor,anchor+"\nimport {renderCampaigns} from './campaigns.mjs';\n"+MARK,"import painel")
 branch=""" if(p==='PAGE_ID'&&!isPublic){
  const campaignRequest=async body=>{
   const headers={Authorization:'Bearer '+await user.getIdToken(),'Content-Type':'application/json'};
   const r=await fetch('/api/campaigns',{method:'POST',headers,cache:'no-store',body:JSON.stringify(body),...(body.op==='list'?{signal:controller.signal}:{})});
   const data=await r.json().catch(()=>({}));if(!r.ok){const e=new Error(data.error||'Campanhas indisponíveis.');e.status=r.status;throw e;}return data;
  };
  const config=await campaignRequest({op:'list'});if(n!==epoch)return;
  renderCampaigns($('page'),{config,submit:campaignRequest,active:()=>n===epoch});return;
 }
""".replace("PAGE_ID",page)
 # These exact names are used by the existing authorized Notificações branch.
 for name in ("user.getIdToken()","controller.signal","n!==epoch","$('page')","!isPublic"):
  need(name in s,"A API da página mudou: "+name)
 # Intercept the existing content branch, before the old static placeholder, if present.
 match=re.search(r"(?m)^[ \t]*if\s*\(\s*p\s*===\s*['\"]"+re.escape(page)+r"['\"]",s)
 if match:return s[:match.start()]+branch+s[match.start():]
 return once(s," if(p==='players'){",branch+" if(p==='players'){","render páginas")
def prepare(game,admin):
 gt=game/"app/build.gradle.kts"; gradle=read(gt)
 need(APP in gradle,"Pacote Android incorreto.")
 version=re.findall(r"(?m)^\s*versionName\s*=\s*\"([^\"]+)\"",gradle);code=re.findall(r"(?m)^\s*versionCode\s*=\s*(\d+)",gradle)
 need((version,code) in [(["1.3.3"],["8"]),(["1.4.0"],["9"])],"A base necessária é 1.3.3 (8). Publica-a primeiro.")
 need("NTE_VOICE_RESUME_133" in read(game/JAVA/"audio/LiveVoiceManager.kt"),"Atualização de reconexão em falta.")
 need(json.loads(read(admin/"package.json")).get("name")=="nao-te-errites-admin-firebase","Pasta admin incorreta.")
 main=game/JAVA/"MainActivity.kt"; m=read(main)
 if MARK not in m:
  m=once(m,"import com.example.notifications.NotificationPreference","import com.example.notifications.NotificationPreference\nimport com.example.campaigns.LobbyCampaigns\n"+MARK,"import Android")
  m=once(m,"""        composable(ROUTE_LOBBY) {
            Column(Modifier.fillMaxSize()) {
              Box(Modifier.weight(1f)) {""","""        composable(ROUTE_LOBBY) {
            Column(Modifier.fillMaxSize()) {
              LobbyCampaigns(user.uid)
              Box(Modifier.weight(1f)) {""","lobby Android")
 else:need("LobbyCampaigns(user.uid)" in m,"Integração Android parcial.")
 if version==["1.3.3"]:
  gradle=once(gradle,'versionName = "1.3.3"','versionName = "1.4.0"',"versão")
  gradle=once(gradle,"versionCode = 8","versionCode = 9","build")
 html=admin/"public/index.html"; h=read(html)
 page_ids=re.findall(r'<(?:button|a)\b[^>]*\bdata-page\s*=\s*["\'](contents?|conteudos|campaigns)["\']',h,re.I)
 need(len(page_ids)==1,"Não encontrei um único menu Conteúdos; envia o HTML atual para adaptar.")
 page=page_ids[0]; a=admin/"src/app.js"; app=patch_admin_app(read(a),page)
 old="Dados reais do Firebase. Notificações usam autorização própria; restantes operações de escrita continuam bloqueadas."
 new="Dados reais do Firebase. Campanhas e notificações têm autorização própria; restantes operações de escrita continuam bloqueadas."
 if old in h:h=once(h,old,new,"estado do painel")
 proposed={main:m.encode(),gt:gradle.encode(),a:app.encode(),html:h.encode()}
 for root,target in [(ROOT/"android",game),(ROOT/"server",admin)]:
  for p in root.rglob("*"):
   if not p.is_file():continue
   dst=target/p.relative_to(root);data=p.read_bytes()
   need(not dst.exists() or dst.read_bytes()==data or dst.read_text(encoding="utf-8-sig")==p.read_text(encoding="utf-8-sig"),"Não substituir ficheiro diferente: "+str(dst))
   proposed[dst]=data
 return {p:d for p,d in proposed.items() if not p.exists() or p.read_bytes()!=d}
def run(args,cwd,env=None,capture=False):
 p=subprocess.run([str(x) for x in args],cwd=cwd,env=env,check=True,text=True,encoding="utf-8",errors="replace",stdout=subprocess.PIPE if capture else None,stderr=subprocess.PIPE if capture else None)
 return p.stdout if capture else None
def check_link(admin,vc):
 cfg=json.loads(read(admin/".vercel/project.json"))
 if cfg.get("projectName"):need(cfg["projectName"]=="nao-te-errites-admin","Projeto Vercel incorreto.")
 listing=run(vc+["env","ls","--scope","angocredits-projects"],admin,capture=True)
 need(PROJECT in listing,"Projeto Vercel de produção não confirmado.")
 for key in ["ADMIN_UID","GCP_AUDIENCE","GCP_SERVICE_ACCOUNT_EMAIL","FIREBASE_WEB_CONFIG","VOICE_TURN_ENABLED","VOICE_SIGNAL_ENABLED"]:
  need(key in listing,"Variável existente em falta: "+key)
 need(("KV_REST_API_URL" in listing and "KV_REST_API_TOKEN" in listing) or ("UPSTASH_REDIS_REST_URL" in listing and "UPSTASH_REDIS_REST_TOKEN" in listing),"Armazenamento Redis não confirmado.")
def apply(changes,game,admin,stage):
 java=Path("C:/Program Files/Android/Android Studio/jbr/bin/java.exe");sdk=Path(os.environ.get("LOCALAPPDATA",""))/"Android/Sdk"
 npm=shutil.which("npm.cmd");npx=shutil.which("npx.cmd")
 need(java.is_file() and sdk.is_dir() and npm and npx,"Android Studio, SDK e Node.js necessários.")
 env=os.environ.copy();env["JAVA_HOME"]=str(java.parent.parent);env["ANDROID_HOME"]=str(sdk);env["PATH"]=os.pathsep.join([str(java.parent),str(Path(npm).parent),env.get("PATH","")])
 if Path("C:/RobolectricCache").is_dir() and "-Dmaven.repo.local=" not in env.get("JAVA_TOOL_OPTIONS",""):env["JAVA_TOOL_OPTIONS"]=(env.get("JAVA_TOOL_OPTIONS","")+" -Dmaven.repo.local=C:\\RobolectricCache").strip()
 vc=[npx,"--yes","vercel@69.4.0"];check_link(admin,vc)
 stamp=dt.datetime.now().strftime("%Y%m%d-%H%M%S-%f")
 backup=game.parent/("NaoTeErrites-backup-campanhas-"+stamp);backup.mkdir()
 originals={p:p.read_bytes() if p.exists() else None for p in changes}
 for p,data in originals.items():
  if data is not None:
   rel=Path("android")/p.relative_to(game) if p.is_relative_to(game) else Path("admin")/p.relative_to(admin)
   dest=backup/rel;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(data)
 print("Cópia de segurança:",backup)
 try:
  for p,data in changes.items():p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
  run([npm,"test"],admin,env);run([npm,"run","build"],admin,env)
  run([java,"-classpath","gradle/wrapper/gradle-wrapper.jar","org.gradle.wrapper.GradleWrapperMain",":app:compileDebugKotlin",":app:compileReleaseKotlin",":app:testDebugUnitTest",":app:assembleDebug","--no-daemon","--no-configuration-cache","--console=plain"],game,env)
  apk=game/"app/build/outputs/apk/debug/app-debug.apk";need(apk.is_file(),"APK em falta.")
  aapt=sorted(sdk.glob("build-tools/*/aapt.exe"),reverse=True);need(bool(aapt),"aapt.exe em falta.")
  badging=run([aapt[0],"dump","badging",apk],game,env,capture=True)
  need(f"name='{APP}' versionCode='9' versionName='1.4.0'" in badging,"APK não corresponde à versão 1.4.0.")
  dest=Path.home()/"Downloads"/("Nao-te-errites-1.4.0-build9-campanhas-"+stamp+".apk");shutil.copy2(apk,dest)
  print("APK verificado:",dest)
  with dest.open("rb") as f:print("SHA-256:",hashlib.file_digest(f,"sha256").hexdigest())
 except BaseException:
  for p,data in originals.items():
   if data is None:p.unlink(missing_ok=True)
   else:p.write_bytes(data)
  print("Ficheiros de código restaurados. Não utilizar artefactos de uma compilação incompleta.")
  raise
 if stage:
  print("A preparar deploy com configuração de produção, SEM alterar o domínio público.")
  run(vc+["deploy","--prod","--skip-domain","--env","CAMPAIGNS_ENABLED=true","--yes","--scope","angocredits-projects"],admin,env)
  print("Valida o URL de staging, login, rascunho e ausência de campanhas publicadas indevidamente. Só depois promove o deployment.")
 else:print("Nenhum deploy efetuado. Para preparar staging: executar novamente com --run --stage.")
def main():
 parser=argparse.ArgumentParser(description=__doc__);parser.add_argument("--game",type=Path,default=Path.home()/"Documents"/"Nao-te-errites");parser.add_argument("--admin",type=Path,default=Path.home()/"Documents"/"NaoTeErrites-Admin-20261217160438"/"Nao-te-errites_Admin_Firebase_OIDC");parser.add_argument("--run",action="store_true");parser.add_argument("--stage",action="store_true");args=parser.parse_args()
 need(not args.stage or args.run,"--stage exige --run.")
 game,admin=args.game.resolve(),args.admin.resolve();changes=prepare(game,admin)
 print("Ficheiros a alterar:",len(changes))
 for p in changes:print(" -",p)
 if args.run:apply(changes,game,admin,args.stage)
 else:print("Pré-verificação concluída. Execute com --run para instalar e compilar.")
if __name__=="__main__":
 try:main()
 except (OSError,ValueError,RuntimeError,subprocess.CalledProcessError,KeyboardInterrupt) as e:
  print("PAROU:",str(e),file=sys.stderr);sys.exit(1)
