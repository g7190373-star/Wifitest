/* Reproducible collector tests: node bifrost-extractor/tests/collector.test.js
 * No router, network access, or credentials required. Native bridge is a local double.
 */
'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/collector.js'), 'utf8');
const ROOT = 'http://192.168.1.1';
const SECRET = 'BIFROST_CANARY_4E97D2_SECRETO';
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

function harness({mode='document-start',hash='#/wizard',iframe=false,loading=false,dom=[]}={}) {
    const events=[], calls=[], xhrCalls=[], fetchQueue=[];
    let forbidden=0, lastPromise=null, clones=0;
    const documentEvents=new EventTarget(), windowEvents=new EventTarget();
    const loc={};
    function move(url) {
        const u = new URL(url, loc.href || ROOT);
        Object.assign(loc,{href:u.href,origin:u.origin,pathname:u.pathname,protocol:u.protocol,hash:u.hash});
    }
    move('/'+hash);
    function elem(tag,attrs={},form=null) {
        const node={localName:tag,form,
            getAttribute:name=>Object.hasOwn(attrs,name)?String(attrs[name]):null,
            hasAttribute:name=>Object.hasOwn(attrs,name)};
        for(const prop of ['value','innerText','textContent','checked','selected','innerHTML','outerHTML','dataset'])
            Object.defineProperty(node,prop,{get(){forbidden++;throw Error('forbidden '+prop);}});
        return node;
    }
    const defaultForm=elem('form',{id:'loginform',method:'POST',action:'/api/login?token='+SECRET});
    const nodes=dom.length?dom:[
        defaultForm,elem('input',{id:'pc-login-password',name:'password',type:'password',value:SECRET,placeholder:SECRET}, defaultForm),
        elem('input',{id:SECRET,name:SECRET,type:'hidden',value:SECRET},defaultForm),
        elem('textarea',{id:'data',name:'data',value:SECRET}),elem('label',{for:'pc-login-password',title:SECRET}),
        elem('button',{id:'savebtn',type:'submit','aria-label':SECRET}),elem('a',{role:'button',id:'wan_lan_list',href:'/api/'+SECRET})
    ];
    function makeResponse({url=ROOT+'/api/status',status=200,type='basic',mime='application/json',body='{}',delay=0}={}) {
        const base=new Response(body,{status:200,headers:{'Content-Type':mime,'X-Secret':SECRET}});
        return {url,status,type,headers:base.headers, original:base, clone(){
            clones++;
            if(!delay)return base.clone();
            const chunk=new TextEncoder().encode(body);let n=0;
            return {body:{getReader(){return {
                async read(){await sleep(delay);return n++===0?{done:false,value:chunk}:{done:true};},
                cancel(){return Promise.resolve();},releaseLock(){}
            };}}};
        }};
    }
    class MockXHR extends EventTarget {
        constructor(){super();this.responseType='';this.status=0;this.responseURL='';this.responseText='';this.response=null;}
        open(method,url,async=true){this.m=method;this.u=url;this.async=async;this.status=0;return 'native-open';}
        send(body){
            xhrCalls.push({xhr:this,body});
            if(this.throwSend)throw this.throwSend;
            const complete=()=>{const options=this.options||{};this.status=options.status??200;
                this.responseURL=options.url??new URL(this.u,loc.href).href;
                this.responseText=options.body??'{"password":"'+SECRET+'"}';
                this.response=options.json??null;
                if(options.aborted)this.dispatchEvent(new Event('abort'));
                this.dispatchEvent(new Event('loadend'));};
            if(this.async)queueMicrotask(complete);else complete();
            return 'native-send';
        }
        getResponseHeader(name){return name==='content-type'?(this.options?.mime??'application/json'):SECRET;}
    }
    const sandbox={
        location:loc, URL, URLSearchParams, FormData, Request, TextDecoder, TextEncoder, Uint8Array,
        EventTarget, XMLHttpRequest:MockXHR, Promise, performance, setTimeout, clearTimeout,
        document:{readyState:loading?'loading':'complete',querySelectorAll:()=>nodes,
            addEventListener:documentEvents.addEventListener.bind(documentEvents)},
        history:{pushState(a,b,url){if(url)move(url);return 'push-native';},
            replaceState(a,b,url){if(url)move(url);return 'replace-native';}},
        addEventListener:windowEvents.addEventListener.bind(windowEvents),
        __bifrostMode:mode, BifrostBridge:{record(s){events.push(JSON.parse(s));}},
        fetch(...args){calls.push(args);const item=fetchQueue.shift();
            lastPromise=item instanceof Error?Promise.reject(item):Promise.resolve(item||makeResponse({url:new URL(args[0],loc.href).href}));
            return lastPromise;}
    };
    sandbox.window=sandbox;sandbox.top=iframe?{}:sandbox;sandbox.self=sandbox;
    vm.createContext(sandbox);
    vm.runInContext(source,sandbox);
    return {sandbox,events,calls,xhrCalls,fetchQueue,makeResponse,elem,move,documentEvents,windowEvents,
        forbidden:()=>forbidden,clones:()=>clones,lastPromise:()=>lastPromise,
        types:type=>events.filter(e=>e.type===type)};
}
let passed=0,failed=0;
async function test(name,fn) {
    try { await fn(); console.log('PASS '+name);passed++; }
    catch(e){console.error('FAIL '+name+' — '+e.stack);failed++;}
}
function privateReport(h) {
    const json=JSON.stringify(h.events);
    assert(!json.includes(SECRET),'canary escaped');
    assert(!json.includes('token='+SECRET));
    assert.equal(h.forbidden(),0,'DOM value/text property accessed');
}

(async()=>{
    await test('document-start ready precedes DOMContentLoaded; sanitized hash route & one automatic snapshot',()=>{
        const h=harness({loading:true,hash:'#/wizard?password='+SECRET+'#'+SECRET});
        assert.equal(h.events.length,1);
        assert.deepEqual({type:h.events[0].type,mode:h.events[0].mode,path:h.events[0].path,route:h.events[0].route},
            {type:'ready',mode:'document-start',path:'/',route:'/wizard'});
        h.documentEvents.dispatchEvent(new Event('DOMContentLoaded'));
        h.documentEvents.dispatchEvent(new Event('DOMContentLoaded'));
        assert.equal(h.types('snapshot').length,1);
        assert.equal(h.sandbox.__bifrostCollector.snapshot(),true);
        assert.equal(h.types('snapshot').length,2);
        privateReport(h);
    });

    await test('late fallback is labeled; singleton does not double-install; iframe has no capture',()=>{
        const h=harness({mode:'late'});assert.equal(h.types('ready')[0].mode,'late');
        const old=h.sandbox.fetch;vm.runInContext(source,h.sandbox);
        assert.equal(h.sandbox.fetch,old);assert.equal(h.types('ready').length,1);
        const frame=harness({iframe:true});assert.equal(frame.events.length,0);assert(!frame.sandbox.__bifrostCollector);
    });

    await test('DOM only structural attributes; no text/values and unknown ids masked',()=>{
        const h=harness(); const items=h.types('snapshot')[0].items;
        assert(items.some(i=>i.id==='pc-login-password'&&i.name==='password'&&i.inputType==='password'));
        assert(items.some(i=>i.id==='~'&&i.name==='~'));
        assert(items.some(i=>i.tag==='label'&&i.for==='pc-login-password'));
        assert.equal(items.find(i=>i.tag==='form').action,'/api/login');
        for(const i of items)assert.deepEqual(Object.keys(i).sort(),['action','disabled','for','form','id','inputType','method','name','readOnly','required','role','tag'].sort());
        privateReport(h);
    });

    await test('fetch passes original arguments/Promise, captures nested JSON keys/types and not values, clone does not consume original',async()=>{
        const h=harness();
        const raw=JSON.stringify({data:{username:SECRET,password:SECRET,token:SECRET,[SECRET]:'hidden',enabled:true,channel:6,items:[{name:SECRET}],null:null}});
        const response=h.makeResponse({url:ROOT+'/api/status?token='+SECRET,body:raw});
        const url='/api/wan/'+SECRET+'?username='+SECRET+'#'+SECRET, init={method:'POST',body:raw,headers:{Authorization:SECRET,Cookie:SECRET}};
        h.fetchQueue.push(response);
        const p=h.sandbox.fetch(url,init);
        assert.equal(p,h.lastPromise());assert.equal(await p,response);
        assert.equal(h.calls.length,1);assert.equal(h.calls[0][0],url);assert.equal(h.calls[0][1],init);
        await sleep(30);
        const req=h.types('request')[0],res=h.types('response')[0];
        assert.equal(req.path,'/api/wan/~');assert.equal(req.method,'POST');assert.equal(req.transport,'fetch');
        assert.equal(res.path,'/api/status');assert.equal(res.status,200);assert.equal(res.id,req.id);
        assert(req.schema.fields.some(f=>f.path.join('/')==='data/password'&&f.type==='string'));
        assert(req.schema.fields.some(f=>f.path.join('/')==='data/items/[]/name'));
        assert(req.schema.fields.some(f=>f.path.includes('~')));
        assert.equal(await response.original.text(),raw,'Original body was altered or consumed');
        privateReport(h);
    });

    await test('cross-origin fetch not observed, same-origin redirect to another origin masked opaque',async()=>{
        const h=harness();
        h.fetchQueue.push(h.makeResponse({url:'http://example.test/'+SECRET,body:'{"password":"'+SECRET+'"}'}));
        await h.sandbox.fetch('http://example.test/'+SECRET);
        h.fetchQueue.push(h.makeResponse({url:'https://example.test/'+SECRET}));
        await h.sandbox.fetch('/api/login');
        await sleep(20);
        assert.equal(h.types('request').length,1);
        const r=h.types('response')[0];assert.equal(r.outcome,'opaque');assert.equal(r.status,0);assert.equal(r.path,'/api/login');
        assert.equal(h.clones(),0);
        privateReport(h);
    });

    await test('request form URLSearchParams/FormData names and types only; no filename or value',async()=>{
        const h=harness();
        const a=new URLSearchParams();a.append('username',SECRET);a.append(SECRET,SECRET);
        const b=new FormData();b.append('password',SECRET);b.append('data',new Blob([SECRET]),SECRET+'.txt');
        await h.sandbox.fetch('/api/login',{method:'POST',body:a});
        await h.sandbox.fetch('/api/config',{method:'POST',body:b});
        await sleep(30);
        const entries=h.types('request');
        assert.equal(entries[0].schema.kind,'form');assert(entries[0].schema.fields.some(f=>f.path[0]==='~'));
        assert(entries[1].schema.fields.some(f=>f.path[0]==='data'&&f.type==='file'));
        privateReport(h);
    });

    await test('Request body stream is not consumed, arbitrary binary is not parsed',async()=>{
        const h=harness(),req=new Request(ROOT+'/api/login',{method:'POST',body:SECRET});
        h.fetchQueue.push(h.makeResponse());
        await h.sandbox.fetch(req);await sleep(20);
        assert.equal(req.bodyUsed,false);
        assert.equal(h.types('request')[0].schema.kind,'unsupported');
        privateReport(h);
    });

    await test('fetch rejection preserves original Promise and error',async()=>{
        const h=harness(),err=new Error(SECRET);
        h.fetchQueue.push(err);const p=h.sandbox.fetch('/api/status');
        assert.equal(p,h.lastPromise());await assert.rejects(p,e=>e===err);await sleep(10);
        assert.equal(h.types('response')[0].outcome,'error');
        privateReport(h);
    });

    await test('XHR synchronous and asynchronous: exact original calls, correlated response, no raw body',async()=>{
        const h=harness();const x=new h.sandbox.XMLHttpRequest();
        const raw='username='+SECRET+'&password='+SECRET;
        assert.equal(x.open('POST','/goform/login?password='+SECRET,false),'native-open');
        assert.equal(x.send(raw),'native-send');assert.equal(h.xhrCalls[0].body,raw);
        const y=new h.sandbox.XMLHttpRequest();y.responseType='json';y.options={json:{data:{ssid:SECRET,enabled:true}},status:201};
        y.open('GET','/api/device/0');y.send();
        await sleep(20);
        const request=h.types('request'),response=h.types('response');
        assert.equal(request.length,2);assert.equal(response.length,2);
        assert.equal(request[0].path,'/goform/login');assert.equal(request[0].schema.kind,'form');
        assert.equal(response[0].id,request[0].id);assert.equal(response[1].id,request[1].id);
        assert.equal(response[1].path,'/api/device/~');assert.equal(response[1].status,201);
        assert(response[1].schema.fields.some(f=>f.path.join('/')==='data/ssid'));
        privateReport(h);
    });

    await test('XHR rejected send throws identical error and creates no misleading request; cross origin not captured',async()=>{
        const h=harness();let x=new h.sandbox.XMLHttpRequest(),err=new Error(SECRET);
        x.open('POST','/api/status');x.throwSend=err;assert.throws(()=>x.send(SECRET),e=>e===err);
        x=new h.sandbox.XMLHttpRequest();x.open('POST','http://example.test/'+SECRET);x.send(SECRET);
        await sleep(10);assert.equal(h.types('request').length,0);assert.equal(h.types('response').length,0);
        privateReport(h);
    });

    await test('firmware only exact model and contextual strict version, not SN/MAC/IP or arbitrary version field',async()=>{
        const h=harness();
        const body=JSON.stringify({data:{modelName:'W6-1500',firmwareVersion:'12.3.4',serialNumber:SECRET,macAddress:SECRET,ipAddress:SECRET,password:SECRET}});
        h.fetchQueue.push(h.makeResponse({url:ROOT+'/api/device',body}));
        await h.sandbox.fetch('/api/device');
        h.fetchQueue.push(h.makeResponse({url:ROOT+'/api/wan',body}));
        await h.sandbox.fetch('/api/wan');
        h.fetchQueue.push(h.makeResponse({url:ROOT+'/api/system',body:JSON.stringify({version:'1.2.3',model:SECRET,firmwareVersion:'1.2.3-beta'})}));
        await h.sandbox.fetch('/api/system');
        h.fetchQueue.push(h.makeResponse({url:ROOT+'/api/status',status:403,body}));
        await h.sandbox.fetch('/api/status');
        await sleep(50);
        const f=h.types('firmware');assert.equal(f.length,1);assert.equal(f[0].model,'W6-1500');assert.equal(f[0].version,'12.3.4');
        privateReport(h);
    });

    await test('SPA logs navigation path and sanitized route only, no state object or arbitrary hash',()=>{
        const h=harness();
        assert.equal(h.sandbox.history.pushState({user:SECRET},'', '/#/wan_lan_list/'+SECRET+'?token='+SECRET),'push-native');
        assert.equal(h.types('navigation')[0].route,'/wan_lan_list/~');
        h.sandbox.history.replaceState({token:SECRET},'', '/api/status#'+SECRET);
        assert.equal(h.types('navigation')[1].path,'/api/status');assert.equal(h.types('navigation')[1].route,'');
        h.move('/#/global_routing?login='+SECRET);h.windowEvents.dispatchEvent(new Event('hashchange'));
        h.windowEvents.dispatchEvent(new Event('popstate'));
        assert.equal(h.types('navigation')[2].source,'hashchange');assert.equal(h.types('navigation')[2].route,'/global_routing');
        assert.equal(h.types('navigation')[3].source,'popstate');
        privateReport(h);
    });

    await test('response body size/concurrency bounded, non-JSON content not cloned',async()=>{
        const h=harness();
        // Oversized data is discarded; metadata retained.
        const big=h.makeResponse({body:'{"data":"'+SECRET.repeat(10000)+'"}'});
        h.fetchQueue.push(big);await h.sandbox.fetch('/api/status');
        h.fetchQueue.push(h.makeResponse({mime:'text/html',body:'<html>'+SECRET+'</html>'}));
        await h.sandbox.fetch('/api/status');
        await sleep(30);
        const b=h.types('response');assert.equal(b.length,2);
        const bigResult=b.find(e=>e.id===h.types('request')[0].id),htmlResult=b.find(e=>e.id===h.types('request')[1].id);
        assert.equal(bigResult.schema.kind,'unsupported');assert.equal(bigResult.schema.truncated,true);
        assert.equal(htmlResult.schema.kind,'unsupported');
        const before=h.clones();
        for(let i=0;i<6;i++){
            h.fetchQueue.push(h.makeResponse({delay:50,body:'{"data":"'+SECRET+'"}'}));
            h.sandbox.fetch('/api/status');
        }
        await sleep(150);
        assert(h.clones()-before<=4,'Too many simultaneous clone reads');
        assert.equal(h.types('response').length,8);
        privateReport(h);
    });

    await test('schema field/depth/array budget is enforced',async()=>{
        const h=harness();const large={};for(let i=0;i<120;i++)large['unknown_'+i]={data:{data:{data:{data:{data:SECRET}}}}};
        const raw=JSON.stringify(large);
        h.fetchQueue.push(h.makeResponse({body:raw}));
        await h.sandbox.fetch('/api/config',{method:'POST',body:raw});await sleep(30);
        for(const e of [...h.types('request'),...h.types('response')]){
            assert.equal(e.schema.truncated,true);assert(e.schema.fields.length<=160);assert(e.schema.fields.every(x=>x.path.length<=8));
        }
        privateReport(h);
    });

    await test('event cap, monotonic sequence and terminal limit; no additional capture',()=>{
        const h=harness();
        for(let i=0;i<4200;i++)h.sandbox.history.pushState({},'', '/#/wizard');
        assert.equal(h.events.length,4000);assert.equal(h.events.at(-1).type,'limit');assert.equal(h.events.at(-1).reason,'event_limit');
        assert(h.events.every((e,i)=>e.seq===i+1&&Number.isInteger(e.ms)&&e.ms>=0&&e.ms<=86400000));
        assert.equal(h.sandbox.__bifrostCollector.snapshot(),false);
        privateReport(h);
    });

    await test('snapshot/item/event byte budgets; total report at most 3 MiB',()=>{
        const dom=Array.from({length:200},(_,i)=>({localName:'input',form:null,
            getAttribute:k=>k==='id'?'pc-login-password':k==='name'?'password':k==='type'?'password':'',
            hasAttribute:()=>false}));
        const h=harness({dom});
        for(let i=0;i<300;i++)h.sandbox.__bifrostCollector.snapshot();
        assert.equal(h.events.at(-1).type,'limit');assert.equal(h.events.at(-1).reason,'byte_limit');
        assert(h.types('snapshot').every(e=>e.items.length<=240&&e.truncated&&Buffer.byteLength(JSON.stringify(e))<=24*1024));
        assert(h.events.reduce((n,e)=>n+Buffer.byteLength(JSON.stringify(e)),0)<=3*1024*1024);
        privateReport(h);
    });

    await test('V2 exact Bifrost paths, field names and limited hints; credential canaries omitted',async()=>{
        const h=harness();
        const body=JSON.stringify({model:'W6-1500',fw_version:'1.33.19.377637',actionID:5,radioID:1,configuredChannel:6,mode:'pppoe',username:SECRET,ssid:SECRET,password:SECRET,remote_web_access:{enabled:true,rangeStart:SECRET}});
        h.fetchQueue.push(h.makeResponse({url:ROOT+'/api/v1/device/0',body}));
        await h.sandbox.fetch('/api/v1/device/0'); await sleep(40);
        const res=h.types('response')[0]; assert.equal(res.path,'/api/v1/device/0');
        for(const [name,value] of [['actionID',5],['radioID',1],['configuredChannel',6],['mode','pppoe']]) assert(res.schema.fields.some(f=>f.path[0]===name&&f.hint===value));
        assert(res.schema.fields.some(f=>f.path.join('/')==='remote_web_access/enabled'&&f.hint===true));
        assert(h.types('firmware').some(f=>f.version==='1.33.19.377637'));
        privateReport(h);
    });
    await test('V2 JSON Request clone preserves original, captures sensitive names without values',async()=>{
        const h=harness(), req=new Request(ROOT+'/api/v1/action/update',{method:'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({actionID:5,password:SECRET})});
        h.fetchQueue.push(h.makeResponse({url:ROOT+'/api/v1/action/update',body:'{"success":true}'}));
        const promise=h.sandbox.fetch(req);assert.equal(promise,h.lastPromise());await promise;await sleep(50);
        assert.equal(req.bodyUsed,false);const e=h.types('request')[0];assert(e.schema.fields.some(f=>f.path[0]==='actionID'&&f.hint===5));
        assert(e.schema.fields.some(f=>f.path[0]==='password'&&!Object.hasOwn(f,'hint')));privateReport(h);
    });
    await test('V2 safe channel options and checked controls',()=>{
        const opts={localName:'select',form:null,getAttribute:k=>k==='name'?'channel':null,hasAttribute:()=>false,options:[{value:'1'},{value:'6'},{value:'11'},{value:SECRET}]};
        const check={localName:'input',form:null,getAttribute:k=>k==='name'?'enabled':k==='type'?'checkbox':null,hasAttribute:()=>false,checked:true};
        const h=harness({dom:[opts,check]});const items=h.types('snapshot')[0].items;
        assert.deepEqual(items[0].options,[1,6,11]);assert.equal(items[1].checked,true);privateReport(h);
    });
    console.log(`${passed} passed, ${failed} failed`);
    process.exitCode=failed?1:0;
})();

