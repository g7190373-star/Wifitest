(function(){
const g=id=>document.getElementById(id);
const visible=e=>!!(e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden'&&getComputedStyle(e).display!=='none');
// Only identity surfaces, never SSID, arbitrary body text or common TP-Link form controls.
const meta=[...document.querySelectorAll('meta[name="product"],meta[name="model"],meta[name="application-name"]')].map(e=>e.content||'');
const labels=[...document.querySelectorAll('header h1,header h2,h1,.model-name,#modelName,#productName,#deviceModel')].filter(e=>visible(e)&&!['INPUT','SELECT','TEXTAREA'].includes(e.tagName)).map(e=>(e.innerText||'').trim()).filter(t=>t.length<=100);
const identity=[document.title||'',...meta,...labels].join(' ').toLowerCase();
const xx=/\bxx530v\b/.test(identity),xc=/\bxc220[-_ ]?g3\b/.test(identity),hwName=/\bws7001\b|\bhuawei\s+ax2\b/.test(identity);
const scripts=[...document.scripts].map(e=>{try{return new URL(e.src,location.href).pathname.toLowerCase()}catch(_){return ''}});
const hwShell=scripts.includes('/views/login/login.js')||scripts.includes('/views/home/home.js');
const hw=hwName||(hwShell&&(!!g('userpassword_ctrl')||!!g('content_wifi_name2G_ctrl')||!!g('wlan_setting_form')||/\bhuawei\b/i.test(document.title||'')))||(scripts.includes('/pages/guide/guide.js')&&g('guide_user_agree_ctrl_checkbox_option')&&g('privacylink'));
// W6 identity is exact. Bifrost main bundles can be shared by other Intelbras models.
const w6=/(?:^|[^a-z0-9-])w6-1500(?:$|[^a-z0-9-])/.test(identity);
const localScripts=[...document.scripts].map(e=>{try{const u=new URL(e.src,location.href);return u.origin===new URL(location.href).origin?u.pathname.toLowerCase():''}catch(_){return ''}});
const bifrost=localScripts.includes('/static/js/main.a7922d41.chunk.js')||(/\bintelbras\b/.test(identity)&&localScripts.some(p=>/^\/static\/js\/main\.[a-f0-9]{8,32}(?:\.chunk)?\.js$/.test(p)));
const matches=[xx?'xx':'',xc?'xc':'',hw?'hw':'',w6?'w6':''].filter(Boolean);
return matches.length===1?matches[0]:matches.length>1?'ambiguous':bifrost?'w6_candidate':'';
})()

