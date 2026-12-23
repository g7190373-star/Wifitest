/* Original WiFi Config adapter: Intelbras W6-1500.
 * UI selectors and routes derived from observed main.a7922d41.chunk.js;
 * all writes occur through the router's own authenticated UI.
 * No vendor code, credentials, token, or configuration values in result/logs.
 */
(function () {
  'use strict';
  if (window.W6Automation && window.W6Automation.version === '2.46.1') return;
  const S = {runId:'', stage:'', entered:0, checks:{}, cache:{}, attempts:{}, lastClick:{}, model:false, fw:'', wizard:null, pending:{}, clickedLogin:false};
  const FRESH = 1800;
  const SAFE_ROUTES = new Set(['detect','factory','login','pppoe','remote','channel','wifi5','wifi24','verify','done']);
  const PATHS = ['device','radio','wireless','wan','pppoe','remote_web_access','easymesh','system/0'];
  const by = id => document.getElementById(id);
  const now = () => Date.now();
  const route = () => String(location.hash||'').replace(/^#/,'').split('?')[0];
  const local = () => /^(10\.(?:\d{1,3}\.){2}\d{1,3}|192\.168\.\d{1,3}\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3})$/.test(location.hostname) && /^(http:|https:)$/.test(location.protocol);
  const arr = x => Array.isArray(x) ? x : (x && typeof x==='object' ? [x] : []);
  const first = x => arr(x)[0] || null;
  const txt = a => String(a == null ? '' : a);
  const visible = el => !!el && (!el.getClientRects || el.getClientRects().length>0) && !el.hidden && !(el.closest && el.closest('[hidden],.itb-modal-container:not(.show)'));
  const usable = el => visible(el) && !el.disabled && !(el.closest && el.closest('.checkbox-group.disabled'));
  const modelName = m => txt(m).toUpperCase().trim().replace(/_/g,'-');
  function ret(status, stage, detail, nextStage, extra) {
    return JSON.stringify(Object.assign({status,stage,detail,nextStage:nextStage||stage,modelVerified:S.model===true,firmwareVersion:S.model?S.fw:'',retryAfterMs:700},extra||{}));
  }
  function up(el, value) {
    if (!usable(el) || !('value' in el)) return false;
    value=txt(value);
    if (el.value===value) return true;
    let proto;
    if (el.tagName==='SELECT') proto=window.HTMLSelectElement && HTMLSelectElement.prototype;
    else if (el.tagName==='TEXTAREA') proto=window.HTMLTextAreaElement && HTMLTextAreaElement.prototype;
    else proto=window.HTMLInputElement && HTMLInputElement.prototype;
    const setter=proto && Object.getOwnPropertyDescriptor(proto,'value');
    if (setter && setter.set) setter.set.call(el,value); else el.value=value;
    el.dispatchEvent(new Event('input',{bubbles:true}));
    el.dispatchEvent(new Event('change',{bubbles:true}));
    return el.value===value;
  }
  function select(id,value) {
    const el=by(id);
    if (!el || !el.options || !Array.from(el.options).some(o=>o.value===txt(value))) return false;
    return up(el,value);
  }
  function click(idOrEl,key) {
    const el=typeof idOrEl==='string'?by(idOrEl):idOrEl;
    if (!usable(el)) return false;
    key=key|| (typeof idOrEl==='string'?idOrEl:el.id||'button');
    if (now()-(S.lastClick[key]||0)<1600) return false;
    S.lastClick[key]=now(); el.click(); return true;
  }
  function toggle(id,target) {
    const el=by(id);
    if (!el || !visible(el) || typeof el.checked!=='boolean') return 'missing';
    if (el.checked===target) return 'ok';
    if (!usable(el)) return 'blocked';
    return click(el,'toggle:'+id)?'changed':'wait';
  }
  function nav(path) { if (route()!==path) { location.hash=path; return true; } return false; }
  function authToken() { try {return sessionStorage.getItem('token')||'';} catch (_) {return '';} }
  function sanitize(path,raw) {
    if (path==='device') {
      const x=first(raw); return x?{model:modelName(x.model),fw:txt(x.fw_version).slice(0,50),wizard:typeof x.show_wizard==='boolean'?x.show_wizard:null}:null;
    }
    if (path==='radio') return arr(raw).map(x=>({id:txt(x.id),frequency:Number(x.frequency),configuredChannel:Number(x.configuredChannel),channel:Number(x.channel),enabled:x.enabled===true||x.enable===true}));
    if (path==='wireless') return arr(raw).map(x=>({id:txt(x.id),radioID:txt(x.radioID),ssid:txt(x.ssid),isRoot:x.isRoot===true,enabled:x.enabled===true,cipher:Number(x.cipher===undefined?x.cypher:x.cipher)}));
    if (path==='wan') return arr(raw).map(x=>({mode:Number(x.mode)}));
    if (path==='pppoe') return arr(raw).map(x=>({present:typeof x.username==='string'&&x.username.length>0&&typeof x.password==='string'&&x.password.length>0}));
    if (path==='remote_web_access') {const x=first(raw);return x?{https_enable:x.https_enable,https_port:Number(x.https_port),enabled:x.enabled,port:Number(x.port),enable_ip_range:x.enable_ip_range,ipv6Enabled:x.ipv6Enabled,pingWan:x.pingWan}:null;}
    if (path==='easymesh') {const x=first(raw);return x?{enabled:x.enabled===true,type:x.type,neighbors:Array.isArray(x.neighbors)?x.neighbors.length:0}:null;}
    if (path==='system/0') {const x=first(raw);return x?{operationMode:Number(x.operationMode)}:null;}
    return null;
  }
  function read(path, age=FRESH) {
    if (!PATHS.includes(path)) return {status:'error'};
    let ent=S.cache[path];
    if (ent && (ent.status==='pending' || now()-ent.time<age)) return ent;
    ent={status:'pending',time:now(),value:null}; S.cache[path]=ent;
    const token=authToken(), headers={'Cache-Control':'no-cache'};
    if (token) headers.Authorization='Bearer '+token;
    const ac=typeof AbortController==='function'?new AbortController():null;
    const timer=ac?setTimeout(()=>ac.abort(),4000):null;
    Promise.resolve().then(()=>fetch('/api/v1/'+path,{method:'GET',headers,credentials:'same-origin',cache:'no-store',redirect:'error',signal:ac?ac.signal:undefined})).then(async r=>{
      if (!r.ok) {ent.status=r.status===401?'unauthorized':'error';return;}
      const raw=await r.json();
      ent.value=sanitize(path,raw);ent.status=ent.value!==null?'ok':'error';
    }).catch(()=>{ent.status='error';}).finally(()=>{if(timer)clearTimeout(timer);ent.time=now();});
    return ent;
  }
  function fresh() {S.cache={};}
  function mark(stage,kind) {
    S.pending[stage]={kind:kind||'sent',at:now()};
    if (S.runId) try {sessionStorage.setItem('w6.helper.'+S.runId+'.'+stage,JSON.stringify(S.pending[stage]));}catch(_){}
  }
  function pending(stage) {
    if (S.pending[stage])return S.pending[stage];
    if (S.runId)try{let a=JSON.parse(sessionStorage.getItem('w6.helper.'+S.runId+'.'+stage)||'null');if(a&&typeof a.at==='number'&&now()-a.at<1800000){S.pending[stage]=a;return a;}}catch(_){}
    return null;
  }
  function clearMark(stage) {
    delete S.pending[stage]; if(S.runId)try{sessionStorage.removeItem('w6.helper.'+S.runId+'.'+stage);}catch(_){}
  }
  function changeStage(stage) {
    if(S.stage!==stage){S.stage=stage;S.entered=now();S.lastClick={};fresh();}
  }
  const elapsed=()=>now()-S.entered;
  function wait(stage, detail, limit=40000) {
    return elapsed()>limit?ret('NEED_MANUAL',stage,'TIMEOUT_'+detail):ret('WAIT',stage,detail);
  }
  function modal(id) {const m=by(id+'-modal-container');return m&&m.classList&&m.classList.contains('show')?m:null;}
  function anyModals() {return Array.from(document.querySelectorAll('.itb-modal-container.show')).filter(visible);}
  function modalButtonByText(title, buttonText) {
    for (const m of anyModals()) {
      const t=m.querySelector('.itb-modal-title');
      if (t&&txt(t.textContent).trim()===title) {
        const b=Array.from(m.querySelectorAll('.dismiss-button')).find(x=>txt(x.textContent).trim()===buttonText);
        return b||null;
      }
    }
    return null;
  }
  function modalGeneric(kind) {
    return anyModals().find(m=>m.querySelector('.itb-modal-content')&&m.id===kind+'-modal-container')||null;
  }
  function genericSuccess() {
    const m=modalGeneric('success');
    return m&&m.querySelector('.dismiss-button');
  }
  function genericError() {return !!modalGeneric('error');}
  function fieldError() {return Array.from(document.querySelectorAll('.itb-input-error-text')).some(e=>visible(e)&&txt(e.textContent).trim()!=='');}
  function configRemote(c) {
    const r=c.remote||{};
    return {httpsEnabled:r.httpsEnabled!==false,httpsPort:Number(r.httpsPort===undefined?8443:r.httpsPort),httpEnabled:r.httpEnabled!==false,httpPort:Number(r.httpPort===undefined?8080:r.httpPort),ipRangeEnabled:r.ipRangeEnabled===true,ipv6Enabled:r.ipv6Enabled===true,pingWan:r.pingWan!==false,rangeStart:r.rangeStart,rangeEnd:r.rangeEnd};
  }
  function remoteMatches(x,r) {
    if (!x)return false;
    return x.https_enable===r.httpsEnabled && (!r.httpsEnabled||x.https_port===r.httpsPort) && x.enabled===r.httpEnabled && (!r.httpEnabled||x.port===r.httpPort) && x.enable_ip_range===r.ipRangeEnabled && x.ipv6Enabled===r.ipv6Enabled && x.pingWan===r.pingWan;
  }
  function mapping(rad,wl) {
    const r24=arr(rad).find(x=>x.frequency===0),r5=arr(rad).find(x=>x.frequency===1);
    if(!r24||!r5)return null;
    const a=arr(wl).filter(x=>x.isRoot&&x.radioID===r24.id),b=arr(wl).filter(x=>x.isRoot&&x.radioID===r5.id);
    if(a.length!==1||b.length!==1||!/^wlan\d+$/.test(a[0].id)||!/^wlan\d+$/.test(b[0].id))return null;
    return {r24,r5,w24:a[0],w5:b[0],combined:a[0].ssid===b[0].ssid};
  }
  function verified(c,stage,next,checks) {
    clearMark(stage); fresh();return ret('ADVANCE',stage,'VERIFIED',next,{checks:checks||{}});
  }
  function login(c, stage) {
    if(modal('invalid-credentials')) return ret('ERROR',stage,'INVALID_CREDENTIALS');
    if(by('login-user')&&by('login-password')) {
      if(S.clickedLogin||pending(stage)) return wait(stage,'LOGIN_RESPONSE',15000);
      if(!c.adminUser||!c.adminPassword) return ret('NEED_MANUAL',stage,'ADMIN_REQUIRED');
      if(!up(by('login-user'),c.adminUser)||!up(by('login-password'),c.adminPassword))return wait(stage,'LOGIN_INPUT');
      if(click('button-login')){S.clickedLogin=true;mark(stage);fresh();return ret('ACTION',stage,'LOGIN_SUBMITTED');}
      return wait(stage,'LOGIN_READY');
    }
    if(authToken() && route()!=='/login') {clearMark(stage); S.clickedLogin=false; const n=SAFE_ROUTES.has(c.resumeStage)&&!['detect','factory','login','done'].includes(c.resumeStage)?c.resumeStage:'pppoe';return ret('ADVANCE',stage,'SESSION_READY',n);}
    if(route()!=='/login' && !authToken()){nav('/login');return ret('ACTION',stage,'NAV_LOGIN');}
    return wait(stage,'LOGIN_PAGE');
  }
  function factory(c) {
    const stage='factory';
    if(!c.termsAccepted) return ret('NEED_CONSENT',stage,'TERMS_REQUIRED');
    if(modal('wizard-error'))return ret('ERROR',stage,'WIZARD_SAVE_ERROR');
    if(modal('wizard-welcome')) {if(click('wizard-welcome-btn-dismiss'))return ret('ACTION',stage,'WIZARD_START');return wait(stage,'WIZARD_START');}
    if(visible(by('wizard-saving')))return wait(stage,'WIZARD_APPLY_IN_PROGRESS',120000);
    if(visible(by('wizard-finish')))return ret('RECONNECT',stage,'WIZARD_APPLIED','login',{resumeStage:'pppoe'});
    if(route()==='/login'||S.wizard===false)return ret('ADVANCE',stage,'WIZARD_FINISHED','login',{resumeStage:'pppoe'});
    if(visible(by('terms_of_use'))) {
      if(!c.adminUser||!c.adminPassword)return ret('NEED_MANUAL',stage,'ADMIN_REQUIRED');
      up(by('username'),c.adminUser);up(by('password'),c.adminPassword);up(by('confirmation'),c.adminPassword);
      const t=toggle('terms_of_use',true);
      if(t==='changed')return ret('ACTION',stage,'TERMS_SELECTED');
      if(t==='blocked'||t==='missing')return ret('NEED_MANUAL',stage,'TERMS_CONTROL');
      if(!fieldError()&&click('users-form-segment-next'))return ret('ACTION',stage,'WIZARD_CREDENTIALS');
      return wait(stage,'WIZARD_CREDENTIALS_VALIDATION');
    }
    if(visible(by('mesh-onboarding-input'))) {
      if(!by('mesh-onboarding-input').value) {up(by('mesh-onboarding-input'),c.routerLocation||'Sala');return ret('ACTION',stage,'WIZARD_LOCATION');}
      if(click('location-form-segment-next'))return ret('ACTION',stage,'WIZARD_LOCATION_NEXT');
      return wait(stage,'WIZARD_LOCATION_VALIDATION');
    }
    if(modal('confirmation')) {if(click('confirmation-btn-no'))return ret('ACTION',stage,'WIZARD_MANUAL_WAN');return wait(stage,'WIZARD_MANUAL_WAN');}
    if(visible(by('mode-router'))) {
      const a=toggle('mode-router',true);
      if(a==='changed')return ret('ACTION',stage,'WIZARD_ROUTER_MODE');
      if(a==='ok'&&click('opmode-form-segment-next'))return ret('ACTION',stage,'WIZARD_MODE_NEXT');
      return wait(stage,'WIZARD_MODE');
    }
    // Factory WAN is skipped deliberately; normal panel will save PPPoE before the final Wi-Fi change.
    const skipModals=[['wizard-cable-warn','wizard-cable-warn-btn-no'],['wizard-no-internet','wizard-no-internet-btn-no'],['wizard-internet-found','wizard-internet-found-btn-no'],['wizard-dhcp-found','wizard-dhcp-found-btn-no'],['wizard-pppoe-found','wizard-pppoe-found-btn-dismiss']];
    for(const [m,b] of skipModals)if(modal(m)){if(click(b))return ret('ACTION',stage,'WIZARD_WAN_PROMPT');return wait(stage,'WIZARD_WAN_PROMPT');}
    if(route().startsWith('/wizard/wan')&&visible(by('div-skip'))){if(click('div-skip'))return ret('ACTION',stage,'WIZARD_WAN_DEFERRED');return wait(stage,'WIZARD_WAN_DEFERRED');}
    if(route()==='/wizard/wifi'&&visible(by('ssid'))) {
      if(!c.ssid24||!c.wifiPassword)return ret('NEED_MANUAL',stage,'WIFI_REQUIRED');
      const mesh=by('wizard-mesh-enable');
      if(mesh&&mesh.checked===true&&c.ssid24!==c.ssid5&&!c.allowMeshDisable)return ret('NEED_CONSENT',stage,'MESH_DISABLE_REQUIRED');
      if(mesh&&mesh.checked===true&&c.ssid24!==c.ssid5){const t=toggle('wizard-mesh-enable',false);if(t==='changed')return ret('ACTION',stage,'MESH_DISABLED');if(t!=='ok')return wait(stage,'MESH_CONTROL');}
      // Wizard does not expose split SSID. Use target 2.4 SSID, then separate after router reconnect.
      up(by('ssid'),c.ssid24);up(by('wireless-password'),c.wifiPassword);
      if(visible(by('ssid-5')))up(by('ssid-5'),c.ssid5);
      if(!fieldError()&&click('wifi-form-segment-next'))return ret('ACTION',stage,'WIZARD_WIFI_NEXT');
      return wait(stage,'WIZARD_WIFI_VALIDATION');
    }
    if(route()==='/wizard/confirm'&&visible(by('button-confirm'))) {
      if(pending(stage))return wait(stage,'WIZARD_CONFIRM_ALREADY_SENT',120000);
      if(click('button-confirm')){mark(stage);return ret('ACTION',stage,'WIZARD_CONFIRM_SENT');}
      return wait(stage,'WIZARD_CONFIRM');
    }
    if(route()==='/download-app'&&visible(by('download-app-skip'))){if(click('download-app-skip'))return ret('ACTION',stage,'WIZARD_SKIP_APP');return wait(stage,'WIZARD_SKIP_APP');}
    if(!route().startsWith('/wizard')) {nav('/wizard');return ret('ACTION',stage,'WIZARD_NAV');}
    return wait(stage,'WIZARD_PAGE',120000);
  }
  function pppoe(c) {
    const stage='pppoe', next='remote';
    if(!c.pppoeUser||!c.pppoePassword)return ret('NEED_MANUAL',stage,'PPPOE_REQUIRED');
    if(modal('wan-error'))return ret('ERROR',stage,'PPPOE_UI_SAVE_ERROR');
    if(modal('wan-success')){if(click('wan-success-btn-dismiss')){mark(stage,'uiAcknowledged');fresh();return ret('ACTION',stage,'PPPOE_UI_SAVED');}return wait(stage,'PPPOE_ACK');}
    const p=pending(stage);
    if(p) {
      const w=read('wan'),x=read('pppoe');
      if(w.status==='ok'&&x.status==='ok'&&arr(w.value).some(y=>y.mode===2)&&arr(x.value).some(y=>y.present)) {
        if(p.kind==='uiAcknowledged')return verified(c,stage,next,{pppoeMode:true,pppoeCredentialsPresent:true,pppoeUiSave:true});
        // After reload, require form's own decoded values to match before declaring success.
        if(route()!=='/network/wan/pppoe'&&!visible(by('wan-mode'))){nav('/network/wan/pppoe');return ret('ACTION',stage,'PPPOE_READBACK_PAGE');}
        const u=by('wan-pppoe-username'),v=by('wan-pppoe-password');
        if(u&&v&&u.value===c.pppoeUser&&v.value===c.pppoePassword)return verified(c,stage,next,{pppoeMode:true,pppoeCredentialsMatch:true});
      }
      return now()-p.at>30000?ret('NEED_MANUAL',stage,'PPPOE_READBACK_UNCONFIRMED'):wait(stage,'PPPOE_READBACK',60000);
    }
    if(!route().startsWith('/network/wan')){nav('/network/wan');return ret('ACTION',stage,'PPPOE_NAV');}
    if(!visible(by('wan-mode')))return wait(stage,'PPPOE_PAGE');
    if(by('wan-mode').value!=='2') {if(select('wan-mode',2))return ret('ACTION',stage,'PPPOE_MODE_SELECTED');return wait(stage,'PPPOE_MODE');}
    const u=by('wan-pppoe-username'),v=by('wan-pppoe-password');
    if(!u||!v)return wait(stage,'PPPOE_FIELDS');
    // Existing exact credentials; confirm by matching fresh form + stored mode, without another write.
    const w=read('wan');
    if(u.value===c.pppoeUser&&v.value===c.pppoePassword&&w.status==='ok'&&arr(w.value).some(y=>y.mode===2))return verified(c,stage,next,{pppoeMode:true,pppoeCredentialsMatch:true});
    if(!up(u,c.pppoeUser)||!up(v,c.pppoePassword))return wait(stage,'PPPOE_INPUT');
    if(fieldError())return wait(stage,'PPPOE_INPUT_VALIDATION');
    if(click('button-save')){mark(stage);fresh();return ret('ACTION',stage,'PPPOE_SAVE_SENT');}
    return wait(stage,'PPPOE_SAVE_READY');
  }
  function remote(c) {
    const stage='remote', next='channel', r=configRemote(c);
    if(c.enableRemote===false)return ret('ADVANCE',stage,'REMOTE_USER_SKIPPED',next,{checks:{remoteSkipped:true}});
    if(c.enableRemote!==true)return ret('NEED_CONSENT',stage,'REMOTE_PERMISSION_REQUIRED');
    if(r.ipRangeEnabled)return ret('NEED_MANUAL',stage,'CUSTOM_IP_RANGE_REQUIRES_REVIEW');
    if(!Number.isInteger(r.httpsPort)||!Number.isInteger(r.httpPort)||r.httpsPort<1||r.httpsPort>65535||r.httpPort<1||r.httpPort>65535||r.httpsPort===r.httpPort)return ret('ERROR',stage,'REMOTE_PORT_INVALID');
    if(genericError())return ret('ERROR',stage,'REMOTE_UI_SAVE_ERROR');
    const success=genericSuccess(); if(success&&click(success,'remote-success')){mark(stage,'uiAcknowledged');fresh();return ret('ACTION',stage,'REMOTE_UI_SAVED');}
    const x=read('remote_web_access');
    if(x.status==='ok'&&remoteMatches(x.value,r))return verified(c,stage,next,{remote:true});
    const p=pending(stage);
    if(p)return now()-p.at>30000?ret('NEED_MANUAL',stage,'REMOTE_READBACK_UNCONFIRMED'):wait(stage,'REMOTE_READBACK');
    if(route()!=='/system/management/management'){nav('/system/management/management');return ret('ACTION',stage,'REMOTE_NAV');}
    if(!by('remote-access-page'))return wait(stage,'REMOTE_PAGE');
    for(const [id,val] of [['remote-access-https',r.httpsEnabled],['remote-access-http',r.httpEnabled],['config-ip-range',false],['remote-access-ipv6',r.ipv6Enabled],['ping-wan',r.pingWan]]) {
      const t=toggle(id,val);
      if(t==='changed')return ret('ACTION',stage,'REMOTE_TOGGLE');
      if(t==='wait')return wait(stage,'REMOTE_TOGGLE');
      if(t!=='ok'&&!(t==='missing'&&!r.httpEnabled&&!r.httpsEnabled&&['config-ip-range','remote-access-ipv6'].includes(id)))return wait(stage,'REMOTE_CONTROL');
    }
    if(r.httpsEnabled&&!up(by('remote-port-https'),r.httpsPort))return wait(stage,'REMOTE_HTTPS_PORT');
    if(r.httpEnabled&&!up(by('remote-port-http'),r.httpPort))return wait(stage,'REMOTE_HTTP_PORT');
    if(fieldError())return wait(stage,'REMOTE_VALIDATION');
    const b=modalButtonByText('Alteração de configuração de WAN','Sim, quero salvar');
    // A local workflow should not need a WAN-session confirmation. Fail closed.
    if(b)return ret('NEED_MANUAL',stage,'REMOTE_WAN_SESSION_CONFIRM');
    if(click('button-save-management')){mark(stage);fresh();return ret('ACTION',stage,'REMOTE_SAVE_SENT');}
    return wait(stage,'REMOTE_SAVE_READY');
  }
  function channel(c) {
    const stage='channel',next='wifi5';
    if(genericError())return ret('ERROR',stage,'RADIO_UI_SAVE_ERROR');
    const success=genericSuccess();if(success&&click(success,'radio-success')){mark(stage,'uiAcknowledged');fresh();return ret('ACTION',stage,'RADIO_UI_SAVED');}
    const rad=read('radio');
    const r24=rad.status==='ok'?arr(rad.value).find(x=>x.frequency===0):null;
    if(r24&&r24.configuredChannel===6)return verified(c,stage,next,{channel24Configured6:true,channel24Operational6:r24.channel===6});
    const p=pending(stage);
    if(p)return now()-p.at>30000?ret('NEED_MANUAL',stage,'CHANNEL_READBACK_UNCONFIRMED'):wait(stage,'CHANNEL_READBACK',60000);
    const conf=modalButtonByText('Alteração de configurações de Rádio','Confirmar');
    if(conf){if(click(conf,'channel-confirm')){mark(stage);fresh();return ret('ACTION',stage,'CHANNEL_APPLY_SENT',stage,{reconnectMayBeRequired:true});}return wait(stage,'CHANNEL_CONFIRM');}
    if(!r24)return wait(stage,'RADIO_IDENTITY');
    if(!/^radio\d+$/.test(r24.id)||!r24.enabled)return ret('NEED_MANUAL',stage,'RADIO24_DISABLED_OR_UNKNOWN');
    if(route()!=='/network/wifi/radio'){nav('/network/wifi/radio');return ret('ACTION',stage,'RADIO_NAV');}
    if(!by(r24.id+'-channel'))return wait(stage,'RADIO_PAGE');
    // Never assume radio0 is 2.4 GHz; identify frequency through API.
    if(!select(r24.id+'-channel',6))return wait(stage,'RADIO_CHANNEL_CONTROL');
    if(click('radio-save-2_4'))return ret('ACTION',stage,'CHANNEL_SAVE_REQUESTED');
    return wait(stage,'RADIO_SAVE_READY');
  }
  function wifi(c, stage) {
    const is5=stage==='wifi5',next=is5?'wifi24':'verify';
    const rad=read('radio'), wl=read('wireless'),mesh=read('easymesh');
    if(rad.status!=='ok'||wl.status!=='ok')return wait(stage,'WIFI_READBACK');
    const m=mapping(rad.value,wl.value);
    if(!m)return ret('NEED_MANUAL',stage,'ROOT_WIFI_MAPPING_UNKNOWN');
    if(!m.w24.enabled||!m.w5.enabled)return ret('NEED_MANUAL',stage,'WIFI_RADIO_DISABLED');
    if(m.combined&&is5)return ret('ADVANCE',stage,'DUALBAND_EDIT_TOGETHER','wifi24');
    if(m.combined&&mesh.status==='ok'&&mesh.value&&mesh.value.enabled&&c.ssid24!==c.ssid5)return ret(c.allowMeshDisable?'NEED_MANUAL':'NEED_CONSENT',stage,c.allowMeshDisable?'DISABLE_MESH_IN_PANEL':'MESH_DISABLE_REQUIRED');
    if(mesh.status==='ok'&&mesh.value&&mesh.value.enabled&&mesh.value.neighbors>0)return ret('NEED_MANUAL',stage,'ACTIVE_MESH_NETWORK');
    const target=is5?m.w5:m.w24, desired=is5?c.ssid5:c.ssid24;
    if(!desired||!c.wifiPassword||!c.ssid5||!c.ssid24)return ret('NEED_MANUAL',stage,'WIFI_REQUIRED');
    const p=pending(stage);
    if(modal('wifi-error'))return ret('ERROR',stage,'WIFI_UI_SAVE_ERROR');
    if(modal('wifi-success')){if(click('wifi-success-btn-dismiss')){mark(stage,'uiAcknowledged');fresh();return ret('ACTION',stage,'WIFI_UI_SAVED');}return wait(stage,'WIFI_ACK');}
    if(p) {
      const namesOk=target.ssid===desired && (!is5?m.w5.ssid===c.ssid5:true);
      if(namesOk && target.cipher>0 && (!is5?m.w5.ssid===c.ssid5&&m.w5.cipher>0:true)) {
        return verified(c,stage,next,{wifiSsid:true,wifiSecurityEnabled:true,wifiPasswordVerified:false});
      }
      if(now()-p.at>12000)return ret('RECONNECT',stage,'WIFI_APPLY_UNCONFIRMED',next,{resumeStage:next});
      return wait(stage,'WIFI_APPLY');
    }
    const path='/network/wifi/'+target.id;
    if(route()!==path&&!visible(by('edit-wifi-page'))){nav(path);return ret('ACTION',stage,'WIFI_NAV');}
    if(!visible(by('ssid'))||!visible(by('wireless-password')))return wait(stage,'WIFI_FORM');
    // If combined edit both SSIDs with one apply; split control is explicit and may be disabled by Mesh.
    if(m.combined&&c.ssid24!==c.ssid5) {
      const t=toggle('different-ssid',true);
      if(t==='changed')return ret('ACTION',stage,'WIFI_SPLIT');
      if(t!=='ok')return ret('NEED_MANUAL',stage,'WIFI_SPLIT_UNAVAILABLE');
      if(!visible(by('ssid-5')))return wait(stage,'WIFI_SPLIT_FIELD');
    }
    const pw=by('wireless-password');
    const match=by('ssid').value===desired&&pw.value===c.wifiPassword&&(!m.combined||c.ssid24===c.ssid5||by('ssid-5')&&by('ssid-5').value===c.ssid5);
    if(match&&target.ssid===desired&&target.cipher>0&&(!m.combined||m.w5.ssid===c.ssid5))return verified(c,stage,next,{wifiSsid:true,wifiSecurityEnabled:true,wifiPasswordVerified:true});
    if(!up(by('ssid'),desired))return wait(stage,'WIFI_SSID_INPUT');
    if(m.combined&&c.ssid24!==c.ssid5&&!up(by('ssid-5'),c.ssid5))return wait(stage,'WIFI_SSID5_INPUT');
    if(!up(pw,c.wifiPassword))return wait(stage,'WIFI_PASSWORD_INPUT');
    if(fieldError())return wait(stage,'WIFI_VALIDATION');
    if(click('button-save')){mark(stage);fresh();return ret('ACTION',stage,'WIFI_SAVE_SENT',stage,{reconnectMayBeRequired:true});}
    return wait(stage,'WIFI_SAVE_READY');
  }
  function verify(c) {
    const stage='verify', rad=read('radio'),wl=read('wireless'),wan=read('wan'),pp=read('pppoe'),remoteData=c.enableRemote===true?read('remote_web_access'):{status:'ok',value:null};
    if([rad,wl,wan,pp,remoteData].some(x=>x.status!=='ok'))return wait(stage,'FINAL_READBACK',50000);
    const m=mapping(rad.value,wl.value);
    const checks={pppoeMode:arr(wan.value).some(x=>x.mode===2),pppoeCredentialsPresent:arr(pp.value).some(x=>x.present),channel24Configured6:!!m&&m.r24.configuredChannel===6,ssid24:!!m&&m.w24.ssid===c.ssid24,ssid5:!!m&&m.w5.ssid===c.ssid5,wifiSecurityEnabled:!!m&&m.w24.cipher>0&&m.w5.cipher>0,remote:c.enableRemote===true?remoteMatches(remoteData.value,configRemote(c)):null};
    const good=Object.keys(checks).every(k=>checks[k]!==false);
    if(!good)return ret('NEED_MANUAL',stage,'FINAL_READBACK_MISMATCH',stage,{checks});
    // API exposes encoded keys, not plaintext. Do not report exact password readback as confirmed.
    return ret('DONE',stage,'CONFIGURATION_READBACK_OK','done',{checks,verified:true,wifiPasswordExactReadback:false,pppoePasswordExactReadback:false});
  }
  function step(c) {
    c=c&&typeof c==='object'?c:{};
    const stage=SAFE_ROUTES.has(c.stage)?c.stage:'detect';
    try {
      if(!local())return ret('ERROR',stage,'LOCAL_ROUTER_REQUIRED');
      const run=txt(c.runId).replace(/[^a-zA-Z0-9_-]/g,'').slice(0,64);
      if(S.runId!==run){S.runId=run;S.stage='';S.entered=0;S.pending={};S.lastClick={};S.clickedLogin=false;S.model=false;S.fw='';S.wizard=null;fresh();}
      changeStage(stage);
      const dev=read('device',5000);
      if(dev.status==='ok') {
        const d=dev.value;
        if(d.model!=='W6-1500'){S.model=false;return ret('ERROR',stage,'MODEL_MISMATCH');}
        S.model=true;S.fw=d.fw;S.wizard=d.wizard;
      } else if(dev.status==='error'||dev.status==='unauthorized') {
        if(!S.model)return wait(stage,'DEVICE_IDENTITY',15000);
      }
      if(!S.model)return wait(stage,'DEVICE_IDENTITY',15000);
      if(stage==='detect')return ret('ADVANCE',stage,'MODEL_VERIFIED',S.wizard===true?'factory':'login');
      if(stage==='factory')return factory(c);
      if(stage==='login')return login(c,stage);
      if(S.wizard===true)return ret('NEED_MANUAL',stage,'FACTORY_WIZARD_REQUIRED','factory');
      if(!authToken() || route()==='/login')return ret('ADVANCE',stage,'LOGIN_REQUIRED','login',{resumeStage:stage});
      if(stage==='pppoe')return pppoe(c);
      if(stage==='remote')return remote(c);
      if(stage==='channel')return channel(c);
      if(stage==='wifi5'||stage==='wifi24')return wifi(c,stage);
      if(stage==='verify')return verify(c);
      return ret('DONE',stage,'ALREADY_DONE','done');
    }catch(_){return ret('ERROR',stage,'ADAPTER_EXCEPTION');}
  }
  window.W6Automation={version:'2.46.1',step};
}());
