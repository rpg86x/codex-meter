const test=require('node:test');
const assert=require('node:assert/strict');
const path=require('node:path');
const {EventEmitter}=require('node:events');
const {PassThrough,Writable}=require('node:stream');
const {Client,resolveCodexExecutable}=require('./client.cjs');

function resolve(env,files,packages=[]){
 return resolveCodexExecutable({env,platform:'win32',exists:file=>files.includes(file),packagedPaths:()=>packages});
}
test('discovers the old desktop installation',()=>{
 const exe=path.join('C:\\Local','Programs','OpenAI','Codex','bin','codex.exe');
 assert.equal(resolve({LOCALAPPDATA:'C:\\Local'},[exe]),exe);
});
test('discovers the CLI on PATH without requiring the old installation',()=>{
 const exe=path.join('C:\\Codex Desktop','codex.exe');
 assert.equal(resolve({Path:'"C:\\Codex Desktop";C:\\Windows'},[exe]),exe);
});
test('discovers a registered Store package with a clean Explorer PATH',()=>{
 const exe='C:\\Program Files\\WindowsApps\\OpenAI.Codex_26.1218.14179.0_x64__example\\app\\resources\\codex.exe';
 assert.equal(resolve({LOCALAPPDATA:'C:\\Local',PATH:'C:\\Windows'},[exe],[exe]),exe);
});
test('skips removed package versions and finds an updated package',()=>{
 const removed='C:\\old\\codex.exe',current='C:\\new\\codex.exe';
 assert.equal(resolve({},[current],[removed,current]),current);
});
test('explicit CLI override wins and an invalid override is not silently ignored',()=>{
 const exe='D:\\Tools\\codex.exe';
 assert.equal(resolve({CODEX_METER_CLI:exe},[exe]),exe);
 assert.throws(()=>resolve({CODEX_METER_CLI:exe},[],['C:\\fallback\\codex.exe']),/connection_closed/);
});
test('missing CLI reports a translated connection error',()=>assert.throws(()=>resolve({},[]),/connection_closed/));
test('non-Windows installations keep using PATH',()=>assert.equal(resolveCodexExecutable({env:{},platform:'linux'}),'codex'));

function fakeSpawn(handler){
 return ()=>{
  const proc=new EventEmitter();proc.stdout=new PassThrough();proc.stderr=new PassThrough();
  proc.stdin=new Writable({write(chunk,encoding,done){const request=JSON.parse(chunk.toString());queueMicrotask(()=>handler(request,proc));done();}});
  proc.kill=()=>{proc.killed=true;proc.emit('exit',0);};return proc;
 };
}
test('initializes the app server and reads the real RPC shape',async()=>{
 const client=new Client({resolveExecutable:()=> 'fake',spawnImpl:fakeSpawn((request,proc)=>{
  if(request.id)proc.stdout.write(JSON.stringify({id:request.id,result:request.method==='initialize'?{}:{rateLimits:{primary:{usedPercent:8}},rateLimitsByLimitId:{}}})+'\n');
 })});
 await client.start();const data=await client.call('account/rateLimits/read');assert.equal(data.rateLimits.primary.usedPercent,8);client.close();assert.equal(client.pending.size,0);
});
test('spawn failure rejects immediately and does not leave pending timers',async()=>{
 const client=new Client({resolveExecutable:()=> 'missing',spawnImpl:fakeSpawn((request,proc)=>proc.emit('error',new Error('ENOENT')))});
 await assert.rejects(client.start(),/connection_closed/);assert.equal(client.pending.size,0);
 await assert.rejects(client.call('account/rateLimits/read'),/connection_closed/);client.close();
});
test('closing a client rejects in-flight calls and prevents further writes',async()=>{
 const client=new Client({resolveExecutable:()=> 'fake',spawnImpl:fakeSpawn(()=>{})});
 const pending=client.start();client.close();await assert.rejects(pending,/connection_closed/);assert.equal(client.pending.size,0);
});
test('unanswered requests expire and are removed from the pending map',async()=>{
 const client=new Client({resolveExecutable:()=> 'fake',timeoutMs:10,spawnImpl:fakeSpawn(()=>{})});
 await assert.rejects(client.start(),/request_timeout/);assert.equal(client.pending.size,0);client.close();
});
