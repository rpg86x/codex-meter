// Synthetic fixture only: never load a user's Codex data or pairing key.
const {createHost}=require('../../sync.cjs');
const key=Buffer.alloc(32,7).toString('base64url');
const quota=(used,minutes)=>({usedPercent:used,windowDurationMins:minutes,resetsAt:Math.floor(Date.now()/1000)+3600});
const codex={planType:'plus',credits:{balance:'12.5',unlimited:false,hasCredits:true},primary:quota(17,300),secondary:quota(28,10080)};
const reserve={limitName:'gpt-reserve',normalModelSlug:'luna',primary:quota(null,300)};
const server=createHost(key,()=>({updated:Date.now(),data:{rateLimits:codex,rateLimitsByLimitId:{codex,base_model_inference:reserve}},error:null}));
server.listen(43127,'127.0.0.1',()=>console.log('Synthetic Sync source ready on loopback:43127'));
process.on('SIGINT',()=>server.close(()=>process.exit(0)));
