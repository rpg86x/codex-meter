const {spawn,spawnSync}=require('node:child_process');
const {createInterface}=require('node:readline');
const fs=require('node:fs');
const path=require('node:path');

function packagedCodexPaths(env=process.env){
 // AppX package folders change with every desktop update. Query the registered
 // package location instead of scanning the protected WindowsApps directory.
 const script="$ErrorActionPreference='SilentlyContinue'; [Console]::OutputEncoding=[Text.UTF8Encoding]::new($false); Get-ItemProperty -Path 'Registry::HKEY_CLASSES_ROOT\\Local Settings\\Software\\Microsoft\\Windows\\CurrentVersion\\AppModel\\Repository\\Packages\\OpenAI.Codex_*' | Select-Object -ExpandProperty PackageRootFolder";
 const powershell=path.join(env.SystemRoot||'C:\\Windows','System32','WindowsPowerShell','v1.0','powershell.exe');
 try{
  const result=spawnSync(powershell,['-NoProfile','-NonInteractive','-Command',script],{windowsHide:true,encoding:'utf8',timeout:5000,maxBuffer:65536,env});
  if(result.error||result.status!==0)return [];
  return result.stdout.split(/\r?\n/).map(s=>s.trim()).filter(Boolean)
   .sort((a,b)=>b.localeCompare(a,undefined,{numeric:true}))
   .map(root=>path.join(root,'app','resources','codex.exe'));
 }catch{return [];}
}

function resolveCodexExecutable({env=process.env,platform=process.platform,exists=fs.existsSync,packagedPaths=packagedCodexPaths}={}){
 if(env.CODEX_METER_CLI){
  if(platform!=='win32'||exists(env.CODEX_METER_CLI))return env.CODEX_METER_CLI;
  throw new Error('connection_closed');
 }
 if(platform!=='win32')return 'codex';
 const local=env.LOCALAPPDATA;
 const candidates=local?[
  path.join(local,'Programs','OpenAI','Codex','bin','codex.exe'),
  path.join(local,'Programs','OpenAI','Codex','resources','codex.exe'),
  path.join(local,'Programs','OpenAI','Codex','app','resources','codex.exe')
 ]:[];
 for(const directory of (env.PATH||env.Path||'').split(path.delimiter)){
  if(directory.trim())candidates.push(path.join(directory.trim().replace(/^"|"$/g,''),'codex.exe'));
 }
 const found=candidates.find(file=>exists(file));
 if(found)return found;
 const packaged=packagedPaths(env).find(file=>exists(file));
 if(packaged)return packaged;
 if(local){const alias=path.join(local,'Microsoft','WindowsApps','codex.exe');if(exists(alias))return alias;}
 throw new Error('connection_closed');
}

class Client {
 constructor({spawnImpl=spawn,resolveExecutable=resolveCodexExecutable,timeoutMs=20000}={}){this.next=0;this.pending=new Map();this.spawnImpl=spawnImpl;this.resolveExecutable=resolveExecutable;this.timeoutMs=timeoutMs;this.dead=false;}
 fail(){
  this.dead=true;
  for(const p of this.pending.values()){clearTimeout(p.timer);p.reject(new Error('connection_closed'));}
  this.pending.clear();
 }
 async start(){
  const exe=this.resolveExecutable();
  this.proc=this.spawnImpl(exe,['app-server','--stdio'],{windowsHide:true,stdio:['pipe','pipe','pipe'],env:process.platform==='win32'?{...process.env,HOME:process.env.USERPROFILE}:process.env});
  const fail=()=>this.fail();
  this.proc.on('error',fail);this.proc.on('exit',fail);this.proc.stdin.on('error',fail);this.proc.stderr.resume();
  createInterface({input:this.proc.stdout}).on('line',line=>{try{const msg=JSON.parse(line);const p=this.pending.get(msg.id);if(p){clearTimeout(p.timer);this.pending.delete(msg.id);msg.error?p.reject(new Error(msg.error.message)):p.resolve(msg.result);}}catch{}});
  await this.call('initialize',{clientInfo:{name:'codex_meter',title:'Codex Meter',version:require('./package.json').version}});
  this.proc.stdin.write(JSON.stringify({method:'initialized'})+'\n');
 }
 call(method,params){return new Promise((resolve,reject)=>{if(this.dead||!this.proc||this.proc.stdin.destroyed){reject(new Error('connection_closed'));return;}const id=++this.next;const timer=setTimeout(()=>{this.pending.delete(id);reject(new Error('request_timeout'));},this.timeoutMs);this.pending.set(id,{resolve,reject,timer});try{this.proc.stdin.write(JSON.stringify({id,method,...(params?{params}:{})})+'\n');}catch{this.fail();}});}
 close(){this.fail();this.proc?.kill();}
}
module.exports={Client,resolveCodexExecutable,packagedCodexPaths};
if(require.main===module){(async()=>{const c=new Client();try{await c.start();const r=await c.call('account/rateLimits/read');console.log(JSON.stringify({rateLimits:r.rateLimits,rateLimitsByLimitId:r.rateLimitsByLimitId}));}catch(e){console.error(e.message);process.exitCode=1;}finally{c.close();}})();}
