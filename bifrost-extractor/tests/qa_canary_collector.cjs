// Independent synthetic QA of collector.js. No router, no real credentials,
// no network calls. This does not test Android WebView transport confinement.
const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const path = require('node:path');
const {performance} = require('node:perf_hooks');
const js = fs.readFileSync(path.join(__dirname,'../app/src/main/assets/collector.js'),'utf8');
const marks = ['QA_PPP_SECRET_82971','QA_WIFI_SECRET_71928','QA_TOKEN_SECRET_27361','QA_USER_PII_31698',
    'QA_ADMIN_SECRET_74125','QA_COOKIE_SECRET_96281','QA_PATH_SECRET_89314','QA_TITLE_PII_53214'];
const [ppp,wifi,token,user,admin,cookie,dynamic,txt] = marks;
let checks=0;
function test(title, f) {f(); checks++; console.log('PASS:',title);}
function verifyNoCanaries(data) {
    const raw=JSON.stringify(data);
    for (const needle of marks) {
        for(const encoded of [needle,encodeURIComponent(needle),Buffer.from(needle).toString('base64')]) {
            assert(!raw.toLowerCase().includes(encoded.toLowerCase()),'canário vazou para o relatório');
        }
    }
}
function response(url, body, status=200, contentType='application/json', length=null) {
    const headers={'Content-Type':contentType,'Set-Cookie':cookie};
    if(length!==null)headers['Content-Length']=String(length);
    let r=new Response(body,{status,headers});
    Object.defineProperty(r,'url',{value:url});
    return r;
}
function node(tag, attrs) {
    const obj={localName:tag,form:null,getAttribute:k=>attrs[k]||null,hasAttribute:k=>Object.hasOwn(attrs,k)};
    for(let key of ['value','textContent','innerText','outerHTML','checked','selectedIndex','dataset']){
        Object.defineProperty(obj,key,{get(){throw Error('Leitura indesejada: '+key)}});
    }
    return obj;
}
let events=[], calls=[], replies=[], listeners={}, xhrCalls=[];
const origin='http://192.168.33.1';
let loc=new URL(origin+'/index.html?session='+token+'#'+dynamic);
const elements=[
    node('input',{id:'username',name:'username',type:'text',value:user,placeholder:txt}),
    node('input',{id:'pppoepassword',name:'password',type:'password',value:ppp,title:txt}),
    node('input',{id:dynamic,name:user,type:'hidden',value:token}),
    node('input',{id:'ssid',name:'ssid',type:'text',value:wifi}),
    node('form',{id:'login',name:'login',method:'POST',action:origin+'/api/login/'+dynamic+'?auth='+token}),
    node('label',{for:'username',title:txt}),
];
class FakeXHR extends EventTarget {
    open(method,url){this.method=method;this.responseURL=new URL(url,origin).href; xhrCalls.push(['open',method,url]);}
    send(body){xhrCalls.push(['send',body]);this.status=200;this.responseType='json';this.response={
        username:user,password:ppp,session:token,[dynamic]:cookie,ssid:wifi};this.dispatchEvent(new Event('loadend'));}
    getResponseHeader(){return 'application/json';}
}
const box={
    top:null, location:loc, URL, URLSearchParams, Request, Response, FormData, TextDecoder, Uint8Array,
    performance, XMLHttpRequest:FakeXHR, setTimeout, clearTimeout, console,
    document:{readyState:'complete',querySelectorAll:()=>elements,addEventListener:()=>{}},
    history:{pushState(){return 42;},replaceState(){return 17;}},
    addEventListener:(event,fn)=>listeners[event]=fn,
    BifrostBridge:{record:s=>events.push(JSON.parse(s))},
    __BIFROST_DOCUMENT_START:true, __bifrostMode:'document-start',
    fetch:function(){calls.push([...arguments]);assert(replies.length,'unexpected synthetic fetch');return replies.shift();}
};
box.window=box; box.top=box;
const ctx=vm.createContext(box);
vm.runInContext(js,ctx);
const delay=ms=>new Promise(r=>setTimeout(r,ms));
async function main(){
    test('injeção/snapshot passivos não enviam requests',()=>assert.strictEqual(calls.length+xhrCalls.length,0));
    test('document-start e snapshot inicial emitem somente estrutura',()=>{
        assert(events.some(e=>e.type==='ready'));
        let snap=events.find(e=>e.type==='snapshot');
        assert(snap&&snap.items.length===elements.length);
        assert(snap.items.some(x=>x.id==='username'));
        assert(snap.items.some(x=>x.id==='~'&&x.name==='~'));
        assert(!snap.truncated);
        verifyNoCanaries(events);
    });
    const before=calls.length;
    const reqArgs=[origin+'/api/login/'+dynamic+'?password='+admin+'#'+token,
        {method:'POST',headers:{Authorization:'Bearer '+token,Cookie:cookie},body:JSON.stringify({username:user,password:ppp,[dynamic]:wifi})}];
    const rp=Promise.resolve(response(origin+'/api/login/'+dynamic+'?token='+token,
        JSON.stringify({success:true,username:user,password:ppp,token,session:cookie,[dynamic]:txt})));
    replies.push(rp);
    const ret=box.fetch(...reqArgs);
    await ret;await delay(50);
    test('fetch manual preserva argumentos, retorno e uma única chamada',()=>{
        assert.strictEqual(ret,rp);assert.strictEqual(calls.length,before+1);
        assert.strictEqual(calls.at(-1)[0],reqArgs[0]);assert.strictEqual(calls.at(-1)[1],reqArgs[1]);
    });
    test('request/response guardam método, rota sanitizada e shape, não corpos ou headers',()=>{
        const req=events.find(e=>e.type==='request'&&e.method==='POST');
        const resp=events.find(e=>e.type==='response'&&e.method==='POST');
        assert(req&&resp&&req.path==='/api/login/~'&&resp.status===200);
        assert(req.schema.fields.some(f=>f.path.includes('password')&&f.type==='string'));
        verifyNoCanaries(events);
    });
    replies.push(Promise.resolve(response('http://example.invalid/out?auth='+token,
       JSON.stringify({token,password:admin}))));
    const beforeExternalRedirect=events.length;
    await box.fetch(origin+'/api/status');await delay(50);
    test('resposta redirect externa é ignorada pelo coletor (não certifica bloqueio de rede)',()=>{
        const resp=events.slice(beforeExternalRedirect).find(e=>e.type==='response');
        assert(resp&&resp.outcome==='opaque'&&resp.status===0);verifyNoCanaries(events);
    });
    const form=new URLSearchParams({username:user,password:ppp,token,ssid:wifi});
    replies.push(Promise.resolve(response(origin+'/api/wan',JSON.stringify({connected:false}))));
    await box.fetch(origin+'/api/wan',{method:'POST',body:form});await delay(50);
    test('form-urlencoded enumera nomes/tipos sem valores',()=>{
        const formEvt=events.find(e=>e.type==='request'&&e.path==='/api/wan');
        assert(formEvt&&formEvt.schema.kind==='form');verifyNoCanaries(events);
    });
    const xhr=new box.XMLHttpRequest();
    xhr.open('POST',origin+'/api/internet?session='+token);
    xhr.send(JSON.stringify({password:ppp,token,[dynamic]:user}));
    test('XHR original preservado, inclusive loadend síncrono',()=>{
        assert.strictEqual(xhrCalls.length,2);
        assert(events.some(e=>e.type==='response'&&e.transport==='xhr'&&e.path==='/api/internet'));
        verifyNoCanaries(events);
    });
    replies.push(Promise.resolve(response(origin+'/api/device/status',
        JSON.stringify({model:'W6-1500',firmwareVersion:'1.2.3',serial:user,token}))));
    await box.fetch(origin+'/api/device/status');await delay(50);
    test('firmware reconhecido em resposta de estrutura válida, sem serial ou token',()=>{
        assert(events.some(e=>e.type==='firmware'&&e.model==='W6-1500'&&e.version==='1.2.3'));
        verifyNoCanaries(events);
    });
    replies.push(Promise.resolve(response(origin+'/api/status','x'.repeat(160000),200,'application/json',160000)));
    await box.fetch(origin+'/api/status');await delay(50);
    test('resposta grande não captura body',()=>{
        const resp=events.at(-1);assert(resp.type==='response'&&resp.schema.truncated===true);
        verifyNoCanaries(events);
    });
    test('history original preserva retorno e evento não tem query/fragmento',()=>{
        assert.strictEqual(box.history.pushState({},'',origin+'/x'),42);
        assert(events.at(-1).type==='navigation');verifyNoCanaries(events);
    });
    for(let i=0;i<4200;i++) box.history.pushState({},'',origin+'/x'+i);
    test('flood respeita limite de eventos/bytes',()=>{
        assert(events.length<=4000);assert(events.some(e=>e.type==='limit'));
        assert(events.reduce((n,x)=>n+JSON.stringify(x).length,0)<=3*1024*1024);
        verifyNoCanaries(events);
    });
    console.log('TOTAL:',checks+'/'+checks,'testes QA sintéticos aprovados');
}
main().catch(err=>{console.error('FAIL:',err.message);process.exitCode=1;});

