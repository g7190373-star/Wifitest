const fs=require('fs'),vm=require('vm'),assert=require('assert'),path=require('path');
const source=fs.readFileSync(path.join(__dirname,'ModelFingerprint.java'),'utf8');
const js=JSON.parse(source.match(/static final String JS=(.*);/)[1]);
function run({title='',body='',meta=[],labels=[],ids=[],scripts=[]}){
 const make=x=>({innerText:x,tagName:'H1',getClientRects:()=>[1]});
 const d={title,body:{innerText:body},scripts:scripts.map(src=>({src})),getElementById:id=>ids.includes(id)?make(id):null,querySelectorAll:q=>q.startsWith('meta')?meta.map(content=>({content})):labels.map(make)};
 return vm.runInNewContext(js,{document:d,location:{href:'http://192.168.1.1/'},URL,getComputedStyle:()=>({display:'block',visibility:'visible'})});
}
const common=['pc-login-password','pc-login-btn','usrPPPoEPon','pwdPPPoEPon','saveBtnPon','basic','advanced'];
const tests=[
 ['XX530V with shared fields',{title:'TP-Link XX530V',ids:common},'xx'],
 ['XC220-G3 with shared fields',{title:'XC220-G3',ids:common},'xc'],
 ['generic login not XC',{title:'TP-Link',ids:common},''],
 ['SSID not model',{title:'TP-Link',body:'XX530V XC220-G3',ids:common},''],
 ['ambiguous model names',{title:'XX530V',meta:['XC220-G3']},'ambiguous'],
 ['case and separators',{meta:['XC220_G3']},'xc'],
 ['other G1',{title:'XC220-G1'},''],
 ['AX3000 marketing not model',{title:'AX3000'},''],
 ['explicit header',{labels:['TP-Link XX530V']},'xx'],
 ['Huawei model',{title:'Huawei AX2'},'hw'],
 ['Huawei shell',{scripts:['/views/login/login.js'],ids:['userpassword_ctrl']},'hw'],
 ['Huawei guide',{scripts:['/pages/guide/guide.js'],ids:['guide_user_agree_ctrl_checkbox_option','privacylink']},'hw'],
 ['explicit TP-Link and Huawei conflict',{title:'XX530V',scripts:['/views/login/login.js'],ids:['userpassword_ctrl']},'ambiguous'],
 ['script names not model',{scripts:['/xc220-g3.js'],ids:common},''],
];
for(const [name,args,expected] of tests){assert.equal(run(args),expected,name);console.log('PASS',name);}
console.log(tests.length+' fingerprint tests passed');
