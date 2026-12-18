/* Execute unmodified HTML scripts in a deterministic DOM/NativeUI test double.
   No browser / Android field equipment required. */
const fs=require('fs'), path=require('path'), vm=require('vm'), assert=require('assert/strict');
const source=path.resolve(process.argv[2]||path.join(__dirname,'patch'));
const base={model:'xx',chosen:true,message:'Pronto para configurar',ok:true,busy:false,paused:false,progress:false,percent:0,start:true,stop:false,next:false,elapsed:0,dark:false};
function makeHarness(file){
 const html=fs.readFileSync(path.join(source,file),'utf8');
 const script=html.match(/<script>([\s\S]+?)<\/script>/)[1];
 function node(id=''){ const classes=new Set(), attrs=new Map();
   return {id,hidden:false,disabled:false,type:'text',value:'',style:{},dataset:{},textContent:'',innerHTML:'',offsetWidth:100,
   classList:{add:k=>classes.add(k),remove:k=>classes.delete(k),contains:k=>classes.has(k),toggle(k,v){if(v===undefined)v=!classes.has(k);v?classes.add(k):classes.delete(k);return v;}},
   setAttribute:(k,v)=>attrs.set(k,v),getAttribute:k=>attrs.get(k)||null,focus(){},blur(){},closest(){return device;}};
 }
 const device=node('device'), ids=new Map(), eyes=[], actions=[];
 for(const x of html.matchAll(/<(\w+)\b[^>]*?\bid="([^"]+)"[^>]*>/g)){
  const n=node(x[2]);n.hidden=/\bhidden\b/.test(x[0]);n.type=(/\btype="([^"]+)"/.exec(x[0])||[])[1]||'text';ids.set(x[2],n);
 }
 function dataNodes(regex,key,arr){for(const x of html.matchAll(regex)){const n=node();n.dataset[key]=x[1];arr.push(n);}}
 dataNodes(/data-eye="([^"]+)"/g,'eye',eyes);dataNodes(/data-action="([^"]+)"/g,'action',actions);
 const note=node(), body=node(), commands=[], queue=[]; let now=0;
 const native={command:(a,p)=>commands.push([a,JSON.parse(p)])};
 const doc={getElementById:id=>{if(!ids.has(id))throw Error('missing id '+id);return ids.get(id);},querySelectorAll:s=>s==='[data-eye]'?eyes:s==='[data-action]'?actions:[],querySelector:s=>s==='.finish-note'?note:null,body,activeElement:node()};
 const context=vm.createContext({document:doc,NativeUI:native,window:null,Math,Number,String,JSON,Date:{now:()=>now},setInterval:()=>0,setTimeout:(fn,t)=>{queue.push({fn,when:now+t})}});
 context.window=context;
 vm.runInContext(script,context,{filename:file});
 function tick(delta){const limit=now+delta;while(queue.length){queue.sort((a,b)=>a.when-b.when);if(queue[0].when>limit)break;const job=queue.shift();now=job.when;job.fn();}now=limit;}
 return {get:doc.getElementById,context,commands,eyes,actions,tick,state:s=>context.renderState({...base,...s})};
}
let passed=0,failed=0;
function test(name,fn){try{fn();console.log('PASS',name);passed++;}catch(err){console.log('FAIL',name,'-',err.message);failed++;}}
for(const [file,model] of [['ui.html','xx'],['huawei-ui.html','hw']]){
 test(file+' initialization and native bridge command payloads',()=>{
   const h=makeHarness(file);assert.deepEqual(h.commands,[['ready',[]]]);
   h.state({model});
   for(const [id,value] of [['login','cliente-teste'],['ppp','passeTeste'],['ssid','redeTeste'],['password','senhaWifi1']])h.get(id).value=value;
   h.get('start').onclick();assert.deepEqual(h.commands.at(-1),['start',['cliente-teste','passeTeste','redeTeste','senhaWifi1']]);
   h.get('settings').onclick();assert.deepEqual(h.commands.at(-1),['settings',[]]);
   for(const name of ['new','stop','resume']){h.get(name).onclick();assert.deepEqual(h.commands.at(-1),[name,[]]);}
   h.eyes[0].onclick();assert.equal(h.get('ppp').type,'text');h.context.clearFields();assert.equal(h.get('ppp').type,'password');assert.equal(h.get('ppp').value,'');assert.equal(h.get('login').value,'');
 });
 test(file+' busy state blocks input and starts at 98% maximum',()=>{
   const h=makeHarness(file);h.state({model,busy:true,progress:true,percent:100,start:false,stop:true});
   assert.equal(h.get('percent').textContent,'98%');assert.equal(h.get('start').hidden,true);assert.equal(h.get('stop').hidden,false);assert.equal(h.get('ppp').disabled,true);h.tick(600);assert.equal(h.get('finishOverlay').hidden,true);
 });
 test(file+' paused state offers resume and stop',()=>{
   const h=makeHarness(file);h.state({model,paused:true,progress:true,start:false,stop:true,percent:40});
   assert.equal(h.get('resume').hidden,false);assert.equal(h.get('stop').hidden,false);assert.equal(h.get('start').hidden,true);assert.equal(h.get('ssid').disabled,true);h.tick(600);assert.equal(h.get('finishOverlay').hidden,true);
 });
 test(file+' verified completion remains confirmed and dismissible',()=>{
   const h=makeHarness(file);h.state({model,next:true,start:false,progress:true,percent:100,message:'Configuração concluída! (20 s)',finish:'verified'});
   h.tick(600);assert.equal(h.get('finishOverlay').hidden,false);assert.equal(h.get('finishTitle').textContent,'Parâmetros confirmados');assert.equal(h.get('status').classList.contains('ok'),true);assert.equal(h.get('bar').classList.contains('finished'),true);
   h.get('finishClose').onclick();h.state({model,next:true,start:false,progress:true,percent:100,message:'Configuração concluída! (20 s)',finish:'verified'});h.tick(600);assert.equal(h.get('finishOverlay').hidden,true);
 });
 test(file+' pending final send is not presented as confirmed',()=>{
   const h=makeHarness(file);h.state({model,next:true,start:false,progress:true,percent:100,ok:true,message:'Configuração enviada. Último Wi-Fi sem conferência.',finish:'pending'});
   h.tick(600);assert.equal(h.get('finishOverlay').hidden,false);assert.equal(h.get('finishTitle').textContent,'Os parâmetros foram enviados');assert.equal(h.get('finishText').hidden,false);assert.match(h.get('finishText').textContent,/confirmar/);assert.equal(h.get('status').classList.contains('ok'),false);assert.equal(h.get('bar').classList.contains('sent'),true);assert.equal(h.get('bar').classList.contains('finished'),false);assert.equal(h.get('message').textContent,'Envio concluído');
 });
 test(file+' error at 40% never opens completion',()=>{
   const h=makeHarness(file);h.state({model,next:true,ok:false,progress:true,percent:40,message:'Tempo limite.',finish:''});h.tick(600);assert.equal(h.get('finishOverlay').hidden,true);assert.equal(h.get('percent').textContent,'40%');assert.equal(h.get('message').textContent,'Tempo limite.');
 });
 test(file+' stale completion timer cannot reopen on unrelated terminal error',()=>{
   const h=makeHarness(file);h.state({model,next:true,start:false,progress:true,percent:100,message:'Configuração concluída! (20 s)',finish:'verified'});
   h.tick(150);
   h.state({model,busy:true,next:false,progress:true,percent:25,ok:false,finish:''});
   h.tick(50);
   h.state({model,busy:false,next:true,progress:true,percent:100,ok:false,message:'Erro de conexão.',finish:''});
   h.tick(1000);assert.equal(h.get('finishOverlay').hidden,true);
 });
}
test('XC final disconnection is sent/pending, not verified',()=>{
 const h=makeHarness('ui.html');
 h.state({model:'xc',next:true,start:false,progress:true,percent:100,finalSent:true,ok:true,message:'Concluído. Último salvamento enviado.'});
 h.tick(600);assert.equal(h.get('finishTitle').textContent,'Os parâmetros foram enviados');assert.equal(h.get('finishText').hidden,false);assert.equal(h.get('status').classList.contains('ok'),false);assert.equal(h.get('bar').classList.contains('finished'),false);assert.equal(h.get('message').textContent,'Envio concluído');
});
test('XC completion remains pending even when Android supplies ok=false',()=>{
 const h=makeHarness('ui.html');
 h.state({model:'xc',next:true,start:false,progress:true,percent:100,finalSent:true,ok:false,message:'Concluído. Último salvamento enviado.'});
 h.tick(600);assert.equal(h.get('finishOverlay').hidden,false);assert.equal(h.get('finishTitle').textContent,'Os parâmetros foram enviados');
});
test('XC normal verified completion stays confirmed',()=>{
 const h=makeHarness('ui.html');h.state({model:'xc',next:true,progress:true,percent:100,finalSent:false,ok:true,message:'Concluído. Internet e conexão Wi-Fi devem ser testadas.'});h.tick(600);assert.equal(h.get('finishTitle').textContent,'Parâmetros confirmados');assert.equal(h.get('status').classList.contains('ok'),true);assert.equal(h.get('bar').classList.contains('finished'),true);
});
console.log({passed,failed});process.exitCode=failed?1:0;
