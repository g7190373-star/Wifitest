'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path=require('node:path');
const fixture=JSON.parse(fs.readFileSync(path.join(__dirname,'fixture_observed_writes.json')));
const profile=JSON.parse(fs.readFileSync(path.join(__dirname,'profile_w6.json')));
const writes=fixture.writes;
let n=0;
function test(name, fn){ fn(); n++; console.log('PASS',name); }
const describe=x=>x.method+' '+x.path;
const byRoute=(r)=>writes.filter(x=>x.route===r&&x.ack);
function names(r) { return r.schema.map(x=>x.path.join('.')); }
function get(p) { return writes.find(x=>x.path===p&&x.method==='PUT'); }
test('modelo exato; versões nunca inventadas',()=>{
 assert.equal(fixture.model,'W6-1500'); assert.equal(profile.model,fixture.model);
 assert.equal(profile.firmwareVersion,null); assert.equal(profile.hardwareRevision,null);
 assert.equal(fixture.firmware,null); assert.equal(fixture.hardwareRevision,null);
});
test('22 anteriores + 5 operações novas; sem considerar duplicatas',()=>{
 assert.equal(fixture.eventCount,1368); assert.equal(writes.length,27);
 assert.equal(writes.filter(x=>x.ack).length,26); assert.equal(fixture.truncated,false);
});
test('POST de sessão sem retorno não recebe sucesso',()=>{
 const pending=writes.filter(x=>!x.ack); assert.equal(pending.length,1);
 assert.equal(pending[0].path,'/api/v1/session'); assert.equal(pending[0].status,null);
 assert.equal(pending[0].responseAt,null);
});
test('wizard usa sequência e quantidade observadas',()=>{
 assert.deepEqual(byRoute('/wizard/confirm').map(describe),profile.observed.wizard);
 assert.equal(byRoute('/wizard/confirm').every(x=>x.responseAt>x.at),true);
});
test('PPPoE sequência WAN, credenciais PPPoE, ação de aplicação',()=>{
 const rs=byRoute('/network/wan/pppoe');
 assert.deepEqual(rs.map(describe),profile.observed.pppoe);
 assert.equal(rs.length,3); assert.ok(rs.every(x=>x.status===200));
 assert.ok(names(rs[0]).includes('mode')); assert.ok(names(rs[0]).includes('interfaceID'));
 assert.ok(names(rs[1]).includes('username')); assert.ok(names(rs[1]).includes('password'));
 assert.deepEqual(names(rs[2]),['','actionID']);
});
test('PPPoE salvo distinto de autenticação real',()=>{
 assert.equal(profile.preset.pppoe.authenticationRequiredForSavedStatus,false);
 assert.equal(profile.preset.pppoe.credentials,'user-input-only');
});
test('remoto depende de autorização, preset explícito conforme foto',()=>{
 const r=byRoute('/system/management/management');
 assert.deepEqual(r.map(describe),profile.observed.remote);
 const p=profile.preset.remote;
 assert.equal(p.requiresOperatorAuthorization,true);
 assert.equal(p.enabled,true); assert.equal(p.port,8080);assert.equal(p.https_enable,true); assert.equal(p.https_port,8443);
 assert.equal(p.enable_ip_range,false);assert.equal(p.ipv6Enabled,false);assert.equal(p.pingWan,true);
 const fields=names(r[0]);
 for (const k of Object.keys(p).filter(k=>!['requiresOperatorAuthorization','preserveUnspecifiedFields'].includes(k))) assert.ok(fields.includes(k),k);
 assert.equal(p.preserveUnspecifiedFields,true); assert.ok(fields.includes('rangeStart')); assert.ok(fields.includes('rangeEnd'));
});
test('canal radio0 possui configuredChannel/channel e frequência; preset 6',()=>{
 const r=byRoute('/network/wifi/radio');
 assert.deepEqual(r.map(describe),profile.observed.channel24);assert.equal(profile.preset.wifi24.channel,6);
 for(const k of ['configuredChannel','channel','frequency']) assert.ok(names(r[0]).includes(k));
});
test('separação de bandas e updates duplos observados',()=>{
 const r=byRoute('/network/wifi/wlan1').concat(byRoute('/network/wifi'));
 assert.deepEqual(r.map(describe),profile.observed.wirelessSplit);
 for (const band of ['wlan0','wlan1']) {
  const row=get('/api/v1/wireless/'+band);
  for(const field of ['ssid','key','radioID','crypto']) assert.ok(names(row).includes(field));
 }
 assert.equal(profile.preset.wifi.separateBands,true);
});
test('perda da rede não equivale a confirmação',()=>{
 assert.equal(profile.evidence.noBlindRetries,true);assert.equal(profile.evidence.noFalseSuccess,true);
 assert.equal(profile.evidence.pendingIfDisconnectedBeforeReadback,true);
 assert.ok(Number(fixture.httpStatusCounts['0'])>0);
 assert.ok(Number(fixture.httpStatusCounts['401'])>0);
});
test('fixture nunca inclui valor de campo ou corpo bruto',()=>{
 const s=JSON.stringify(fixture); const keys=new Set();
 function walk(x){if(Array.isArray(x)) x.forEach(walk); else if (x && typeof x==='object') {Object.keys(x).forEach(k=>keys.add(k));Object.values(x).forEach(walk);}}
 walk(fixture); for (const k of ['password','username','key','value','rawBody','body','rawResponse','headers','cookie']) assert.ok(!keys.has(k),k);
 assert.ok(!s.includes('V2PPPOE_PASS_7943')); assert.ok(!s.includes('V2WIFI_PASS_7943'));
 for (const w of writes) for (const f of w.schema) assert.deepEqual(Object.keys(f).sort(),['path','type']);
});
console.log('PROFILE/FIXTURE:',n+'/'+n,'testes passaram. Não são validação física.');
