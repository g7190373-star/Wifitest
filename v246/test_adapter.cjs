const assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs');
const src=fs.readFileSync(__dirname+'/w6-automation.js','utf8');
const r={device:{model:'W6-1500',show_wizard:false},radio:[{id:'radio0',frequency:0,configuredChannel:6,channel:6,enabled:true},{id:'radio1',frequency:1,enabled:true}],wireless:[{id:'wlan0',radioID:'radio0',isRoot:true,ssid:'Teste24',cipher:2,enabled:true},{id:'wlan1',radioID:'radio1',isRoot:true,ssid:'Teste5',cipher:2,enabled:true}],wan:{mode:2},pppoe:{username:'fixture',password:'fixture'},remote_web_access:{https_enable:true,https_port:8443,enabled:true,port:8080,enable_ip_range:false,ipv6Enabled:false,pingWan:true}};
function make(data,hash='#/home',controls={},host='10.0.0.1'){
 const ss=new Map([['token','fixture']]),fetches=[];
 const window={},loc={hostname:host,protocol:'http:',hash};
 const ctx={window,location:loc,sessionStorage:{getItem:k=>ss.get(k),setItem:(k,v)=>ss.set(k,v),removeItem:k=>ss.delete(k)},document:{getElementById:k=>controls[k]||null,querySelectorAll:()=>[]},setTimeout,clearTimeout,AbortController,fetch:async(p,o)=>{fetches.push([p,o.method]);return {ok:true,json:async()=>data[p.replace('/api/v1/','')]};}};
 vm.runInNewContext(src,ctx);
 const c={runId:'test',termsAccepted:true,enableRemote:true,ssid24:'Teste24',ssid5:'Teste5',wifiPassword:'fixture123',pppoeUser:'fixture',pppoePassword:'fixture'};
 async function step(stage){let x;for(let i=0;i<12;i++){x=JSON.parse(window.W6Automation.step({...c,stage}));await new Promise(r=>setImmediate(r));if(x.status!=='WAIT')break;}return x;}
 return {step,fetches,c};
}
(async()=>{
 let t=make({...r,device:{model:'W6-3000',show_wizard:false}});assert.equal((await t.step('detect')).detail,'MODEL_MISMATCH');console.log('PASS wrong model blocks');
 t=make(r);assert.equal((await t.step('detect')).nextStage,'login');console.log('PASS model detection');
 t=make(r,'#/home',{},'example.com');assert.equal((await t.step('detect')).detail,'LOCAL_ROUTER_REQUIRED');assert.equal(t.fetches.length,0);console.log('PASS nonlocal rejected');
 t=make(r);t.c.enableRemote=false;assert.equal((await t.step('remote')).detail,'REMOTE_USER_SKIPPED');console.log('PASS remote optional');
 t=make(r);let z=await t.step('verify');assert.equal(z.status,'DONE');assert.equal(z.verified,true);assert.equal(z.wifiPasswordExactReadback,false);console.log('PASS verified final readback');
 t=make({...r,radio:r.radio.map(x=>({...x,configuredChannel:1}))});z=await t.step('verify');assert.equal(z.detail,'FINAL_READBACK_MISMATCH');assert.notEqual(z.verified,true);console.log('PASS mismatch not success');
 let clicks=0;t=make({...r,device:{model:'W6-1500',show_wizard:true}},'#/wizard/confirm',{'button-confirm':{click:()=>clicks++,getClientRects:()=>[1]}});
 z=await t.step('factory');assert.equal(z.status,'ACTION');assert.equal(clicks,1);z=await t.step('factory');assert.equal(z.status,'WAIT');assert.equal(clicks,1);console.log('PASS wizard waits and never double-submits');
 t=make({...r,device:{model:'W6-1500',show_wizard:true}},'#/wizard/confirm',{'wizard-finish':{getClientRects:()=>[1]}});assert.equal((await t.step('factory')).status,'RECONNECT');console.log('PASS wizard finish requests reconnect');
 console.log('8 adapter simulation tests passed');
})().catch(e=>{console.error(e);process.exitCode=1});
