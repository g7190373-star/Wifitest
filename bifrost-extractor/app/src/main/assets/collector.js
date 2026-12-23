/*
 * Bifrost structural collector. Run at document-start on a single approved
 * local origin, in the main frame. Late injection is explicitly identified.
 *
 * Passive: never sends requests, clicks, submits, reads credentials, or
 * changes request arguments. Response metadata uses bounded clone reads.
 * The native receiver MUST revalidate this envelope independently.
 */
(function () {
    'use strict';
    try { if (window.top !== window || window.__bifrostCollector) return; } catch (_) { return; }

    const origin = location.origin;
    if (location.protocol !== 'http:' && location.protocol !== 'https:') return;
    const bridge = window.BifrostBridge;
    if (!bridge || typeof bridge.record !== 'function') return;
    const record = bridge.record.bind(bridge);
    const parse = JSON.parse;
    const stringify = JSON.stringify;
    const URLClass = window.URL;
    const own = Object.prototype.hasOwnProperty;
    const now = typeof performance !== 'undefined' && typeof performance.now === 'function'
        ? performance.now.bind(performance) : Date.now;
    const started = now();

    const EVENT_LIMIT = 4000;
    const TOTAL_BYTES = 3 * 1024 * 1024;
    const EVENT_BYTES = 24 * 1024;
    const BODY_BYTES = 128 * 1024;
    const FIELDS = 160;
    const DEPTH = 8;
    const DOM_LIMIT = 240;
    const ARRAY_SAMPLE = 8;
    const PATH_SEGMENTS = 12;
    const CLONE_READ_LIMIT = 4;
    let activeCloneReads = 0;
    const REDACTED = '~';

    // Shared with the independent native sanitizer. Unknown names are never exported.
    // Static words can be combined only with '-', '_' or '.'; no arbitrary suffixes.
    const ATOMS = new Set((
        'api apis ajax app bin cgi cgi-bin goform form forms html htm js json asp aspx php index main home dashboard ' +
        'v1 v2 v3 v4 rest rpc web www public static assets ui view views page pages service services module modules ' +
        'device devices deviceinfo devicename devicemodel system systeminfo status statusinfo info version firmware firmwareversion ' +
        'fw fwversion software softwareversion hardware hardwareversion model modelname product productmodel productname ' +
        'bifrost w6 router routers ont onu modem equipment network networks net ntwk lan wan wlan wifi wireless internet ' +
        'ethernet eth port ports connection connections connect disconnect connected disconnected state settings setting config configuration ' +
        'configurationdata configure configured statusdata basic advanced expert quick wizard setup install installation guide overview ' +
        'operation operations action actions command commands cmd method mode type types enable enabled disable disabled active inactive ' +
        'start stop switch select selected option options apply save update submit confirm cancel continue next back close open get set read ' +
        'write list add edit delete remove reset reboot restart refresh refreshdata result results response request data payload params parameter ' +
        'parameters body object objects array arrays item items value values field fields name names id ids code error errorcode errcode err ' +
        'message messages success failure ok flag flags count total detail details configdata ret return retval resultcode ' +
        'username user users usr account password passwd pwd pass psk key keys secret token csrf csrfparam csrftoken auth authenticate ' +
        'authentication authorization login loginname loginuser loginpassword logout session sessionid admin administration administrator ' +
        'credential credentials pc logo menu nav navigation title tab tabs button btn input text label checkbox radio selectbox dialog modal alert ' +
        'popup content ctrl control container panel row table tbody tr td section group groups item hidden visibility visible required ' +
        'readonly formdata url uri path target src dst source destination interface interfaces iface protocol tcp udp http https ipv4 ipv6 ip ' +
        'ipaddress address addresses gateway default defaultgateway subnet subnetmask mask prefix prefixlength dhcp dhcpv4 dhcpv6 dns dnsserver ' +
        'dnsservers primary secondary domain hostname host server client lease leasetime route routes routing nat firewall forward forwarding ' +
        'portforwarding portmapping dmz upnp acl access remote remotemanagement remoteaccess management wanremoteaccess tr069 cwmp acs ' +
        'ppp pppoe pppoa pppuser ppppassword pppusername pppoeuser pppoepassword pppoeusername usrpppoepon pwdpppoepon savebtnpon pon gpon epon ' +
        'vlan vlanid vlanenable vlanen vid priority pbit bridge bridged routed routeid connectiontype wantype servicelist profile profiles ' +
        'defaultinterface ssid ssids ssidname ssidindex ssidsettings wlanbasic wlansettings wlanguidebasic wlanradio wlandbho ' +
        'wlanintelligent wlansecurity wlantouch radio radios band bandsteering steering frequency frequencyband channel channels channelwidth ' +
        'bandwidth smart smartconnect smartconn enablesmartconnoff enablesmartconnon load security encryption authenticationmode authmode ' +
        'wpa wpa2 wpa3 wpa2personalpwd wpa2personal wpa3personal personal enterprise wifiqos qos wps mlo mimo mesh guest guestnetwork ' +
        'rssi signal strength link links speed linkspeed rate tx rx txpower power online offline uptime time date timezone language region country ' +
        'mac macaddress serial serialnumber sn optical opticalpower optics temperature voltage statistics stats traffic counter counters ' +
        'rxbytes txbytes bytes packets txpackets rxpackets upload download uploadspeed downloadspeed mtu mtuvalue mtuauto mru mruvalue ' +
        '2g 5g 6g 2.4g 2ghz 5ghz 6ghz 2.4ghz requestid sessionkey sessiontoken access_token refresh_token access refresh ' +
        'lanip wanip wanstatus lanstatus iptype connectionstatus wanconnectionstatus wanconnection wanconfig lanconfig dnsconfig wifiinfo ' +
        'wifi_config wifiinfo wificonfig wificfg wlancfg networkconfig networkstatus internetstatus internetconfig wirelesssettings ' +
        'wirelessbasic wirelesssecurity securitysettings adminpassword newpassword oldpassword confirmpassword currentpassword confirmpwd ' +
        'setpwd setpassword loginbtn loginform loginbutton submitbutton savebutton savebtn pc-login-password pc-login-btn ' +
        'passwordinput usernameinput passwordfield userfield login_route_form userpasswordctrl userpassword_ctrl ' +
        'inputtext inputpassword enablecheckbox enablebtn settingsbtn resetbtn confirmbtn cancelbtn editbtn statusbtn ' +
        'role logintype loginstep step validation verify verification verified available unavailable max min length listdata ' +
        'authstatus authresult internetwizard wan_internet_account_ctrl wan_internet_password_ctrl ' +
        'radio0 radio1 wlan0 wlan1 wifi0 wifi1 previous netmask band_steering remote_web_access easymesh inmesh routermode connexion ' +
        'wan_lan_list wan_service_type global_routing network_status global routing connected_device interface_statistics acl_config acl_capability capability ' +
        'actionid address_mode_v6 aes alias auto backhaul backhaul_mac backhaul_rssi bandwidth beamforming broadcast bssid channel cipher client_mode_rssi clonedmac configuredchannel controllerip crypto cypher device dhcp dmz dns_v4 dns_v6 easymesh enable enable_ip_range enabled ethernet extension firmware_update frequency fw_version gateway gateway_v6 has_internet id ieee_std interface interface_id interfaceid ip4 ip6_count ip6_list ipv6 ipv6enabled is_manageable isroot key lan leds limited_user_enabled login_enable mac mode model mtu mu_mimo multicast_vlanid napt_enable neighbors netmask ofdma operationmode opmode password pingwan port power pppoe prefix_enable protocol radio radio0 radioid rangeend rangestart remote_web_access remotize_connected running server service session show_wizard sip_alg ssid static status syncing system sytem tkip twt type upnp upnp_wan_if uptime username vlan_enable vlanid wan wan_cable wireless wpa-psk wpa2 wpa2-psk wpa3 wpa3-sae wps wps_status'
    ).split(/\s+/).filter(Boolean));

    function atom(input) {
        if (typeof input !== 'string' || input.length === 0) return '';
        if (input.length > 64 || !/^[A-Za-z0-9][A-Za-z0-9._-]*$/.test(input)) return REDACTED;
        const lower = input.toLowerCase();
        if (ATOMS.has(lower)) return input;
        const parts = lower.split(/[-_.]/);
        if (parts.length > 12 || parts.some(part => !part || !ATOMS.has(part))) return REDACTED;
        return input;
    }

    function safePath(pathname) {
        if (typeof pathname !== 'string' || pathname.charAt(0) !== '/') return '/';
        if (/^\/(?:api\/v1\/)?(?:device|system)\/0$/.test(pathname)) return pathname;
        const pieces = pathname.split('/').slice(1);
        if (pieces.length === 1 && pieces[0] === '') return '/';
        const result = [];
        for (let i = 0; i < Math.min(pieces.length, PATH_SEGMENTS); i++) {
            result.push(atom(pieces[i]) || REDACTED);
        }
        if (pieces.length > PATH_SEGMENTS) result.push(REDACTED);
        const safe = '/' + result.join('/');
        return safe.length <= 512 ? safe : '/~';
    }

    function routeOf() {
        const hash = location.hash;
        if (typeof hash !== 'string' || !hash.startsWith('#/') || hash.length > 4096) return '';
        // Hash-router path only; never export fragment/query values or raw hash.
        return safePath(hash.slice(1).split(/[?#]/, 1)[0]);
    }

    function pathOf(value) {
        if (typeof value !== 'string' || value.length > 4096) return null;
        try {
            const u = new URLClass(value, location.href);
            if (u.origin !== origin || (u.protocol !== 'http:' && u.protocol !== 'https:') ||
                u.username || u.password) return null;
            return safePath(u.pathname);
        } catch (_) { return null; }
    }

    const METHODS = new Set(['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS', 'CONNECT', 'TRACE']);
    function methodOf(value) {
        if (typeof value !== 'string') return 'OTHER';
        const method = value.toUpperCase();
        return METHODS.has(method) ? method : 'OTHER';
    }

    function statusOf(n) {
        return Number.isInteger(n) && n >= 0 && n <= 599 ? n : 0;
    }

    function schema(kind, fields, truncated) {
        return {kind, fields: fields || [], truncated: !!truncated};
    }

    let seq = 0, bytes = 0, limited = false, requestId = 0;
    const ms = () => Math.max(0, Math.min(86400000, Math.floor(now() - started) || 0));

    function stop(reason) {
        if (limited) return;
        limited = true;
        try {
            const text = stringify({v: 1, type: 'limit', seq: ++seq, ms: ms(), reason});
            if (seq <= EVENT_LIMIT && bytes + text.length <= TOTAL_BYTES) record(text);
        } catch (_) {}
    }

    function emit(type, fields) {
        if (limited) return;
        try {
            if (seq >= EVENT_LIMIT - 1) { stop('event_limit'); return; }
            const event = Object.assign({v: 1, type, seq: seq + 1, ms: ms()}, fields);
            let text = stringify(event);
            // The whitelist means all serialized content is ASCII, so length equals bytes.
            while (text.length > EVENT_BYTES) {
                if (event.items && event.items.length) {
                    event.items.pop();
                    event.truncated = true;
                } else if (event.schema && event.schema.fields.length) {
                    event.schema.fields.pop();
                    event.schema.truncated = true;
                } else return;
                text = stringify(event);
            }
            // Reserve room for a single terminal limit record.
            if (bytes + text.length > TOTAL_BYTES - 160) { stop('byte_limit'); return; }
            seq++;
            bytes += text.length;
            record(text);
        } catch (_) {}
    }

    function dataProperty(obj, key) {
        try {
            if (obj === null || (typeof obj !== 'object' && typeof obj !== 'function')) return undefined;
            const desc = Object.getOwnPropertyDescriptor(obj, key);
            return desc && own.call(desc, 'value') ? desc.value : undefined;
        } catch (_) { return undefined; }
    }

    function nodeType(value) {
        if (value === null) return 'null';
        if (Array.isArray(value)) return 'array';
        const t = typeof value;
        return ['object', 'string', 'number', 'boolean'].includes(t) ? t : 'unknown';
    }

    // Only documented non-secret controls may retain a small semantic scalar.
    const BOOL_HINTS = new Set('enable enabled disable disabled active success ok connected broadcast isroot wps show_wizard login_enable has_internet wan_cable remotize_connected running napt_enable vlan_enable prefix_enable ipv6enabled pingwan enable_ip_range syncing mu_mimo beamforming ofdma twt'.split(' '));
    const ENUM_HINTS = new Set('mode operationmode opmode protocol frequency frequencyband band security authmode authenticationmode encryption cipher cypher crypto ieee_std extension type address_mode_v6 connectiontype wantype backhaul radioid'.split(' '));
    const ENUM_VALUES = new Set('pppoe dhcp static bridge auto automatic router repeater ap accesspoint wireless ethernet wpa wpa2 wpa3 wpa-psk wpa2-psk wpa3-sae wpa2/wpa3 aes tkip none 2.4ghz 5ghz 2.4g 5g 2g manual mixed radio0 radio1 ipv4 ipv6 ipv4v6 dual dualstack 802.11b 802.11g 802.11n 802.11a 802.11ac 802.11ax b g n a ac ax b/g/n a/n/ac/ax open sae psk ccmp tkip+aes'.split(' '));
    function hintOf(key, value) {
        const k = String(key || '').toLowerCase();
        if (typeof value === 'boolean' && BOOL_HINTS.has(k)) return value;
        if (typeof value === 'number' && Number.isInteger(value)) {
            if (['channel','configuredchannel'].includes(k) && value >= 0 && value <= 196) return value;
            if (['bandwidth','channelwidth'].includes(k) && [20,40,80,160].includes(value)) return value;
            if (k === 'port' && [80,443,8080,8443].includes(value)) return value;
            if (k === 'mtu' && [1280,1480,1492,1500].includes(value)) return value;
            if (['frequency','radioid'].includes(k) && [0,1].includes(value)) return value;
            if (k === 'actionid' && value >= 0 && value <= 255) return value;
            if (['mode','operationmode','opmode','protocol','crypto','cipher','cypher'].includes(k) && value >= 0 && value <= 32) return value;
            if (['code','errorcode','resultcode','status'].includes(k) && [0,1,2,200,400,401,403,500].includes(value)) return value;
        }
        if (typeof value === 'string' && ENUM_HINTS.has(k) && ENUM_VALUES.has(value.toLowerCase())) return value.toLowerCase();
        return undefined;
    }
    function jsonSchema(value) {
        const fields = [], seen = new Set();
        let truncated = false, visits = 0;
        function add(path, type, value) {
            const hint = hintOf(path[path.length - 1], value);
            const signature = stringify([path, type, hint]);
            if (seen.has(signature)) return;
            if (fields.length >= FIELDS) { truncated = true; return; }
            seen.add(signature);
            const field = {path: path.slice(), type};
            if (hint !== undefined) field.hint = hint;
            fields.push(field);
        }
        function walk(value, path, depth) {
            if (++visits > 600 || fields.length >= FIELDS) { truncated = true; return; }
            const type = nodeType(value);
            add(path, type, value);
            if (type !== 'object' && type !== 'array') return;
            if (depth >= DEPTH) { truncated = true; return; }
            if (type === 'array') {
                const n = Math.min(value.length, ARRAY_SAMPLE);
                if (value.length > n) truncated = true;
                for (let i = 0; i < n; i++) walk(dataProperty(value, i), path.concat('[]'), depth + 1);
                return;
            }
            let count = 0;
            for (const key in value) {
                if (!own.call(value, key)) continue;
                if (++count > 80 || fields.length >= FIELDS || visits > 600) { truncated = true; break; }
                walk(dataProperty(value, key), path.concat(atom(key) || REDACTED), depth + 1);
            }
        }
        try { walk(value, [], 0); }
        catch (_) { truncated = true; }
        return schema('json', fields, truncated);
    }

    function formSchema(entries) {
        const fields = [], seen = new Set();
        let truncated = false, count = 0;
        try {
            for (const entry of entries) {
                if (++count > 120 || fields.length >= FIELDS) { truncated = true; break; }
                const key = atom(entry[0]) || REDACTED;
                // Inspect type, never files' names/bytes or any string values.
                const type = typeof entry[1] === 'string' ? 'string' : 'file';
                const hint = type === 'string' ? hintOf(key, entry[1]) : undefined;
                const signature = key + ':' + type + ':' + String(hint);
                if (seen.has(signature)) continue;
                seen.add(signature);
                const field = {path: [key], type}; if (hint !== undefined) field.hint = hint; fields.push(field);
            }
        } catch (_) { truncated = true; }
        return schema('form', fields, truncated);
    }

    function contentKind(contentType) {
        // MIME inspection is internal only: no header/value is ever exported.
        if (typeof contentType !== 'string') return '';
        const type = contentType.split(';', 1)[0].trim().toLowerCase();
        if (type === 'application/json' || /^application\/[a-z0-9._-]+\+json$/.test(type)) return 'json';
        if (type === 'application/x-www-form-urlencoded') return 'form';
        return '';
    }

    function textSchema(raw, contentType, infer) {
        if (typeof raw !== 'string') return {schema: schema('unsupported'), json: undefined};
        if (raw.length > BODY_BYTES) return {schema: schema('unsupported', [], true), json: undefined};
        const kind = contentKind(contentType);
        const trimmed = raw.trimStart();
        if (kind === 'json' || (infer && /^[\[{]/.test(trimmed))) {
            try {
                const value = parse(raw);
                return {schema: jsonSchema(value), json: value};
            } catch (_) { return {schema: schema('unsupported'), json: undefined}; }
        }
        if (kind === 'form' || (infer && /^[A-Za-z0-9._%+-]+=/i.test(raw))) {
            try { return {schema: formSchema(new URLSearchParams(raw).entries()), json: undefined}; }
            catch (_) {}
        }
        return {schema: schema(raw.length === 0 ? 'none' : 'unsupported'), json: undefined};
    }

    function requestSchema(body) {
        if (body == null) return schema('none');
        try {
            if (typeof body === 'string') return textSchema(body, '', true).schema;
            if (typeof URLSearchParams !== 'undefined' && body instanceof URLSearchParams)
                return formSchema(body.entries());
            if (typeof FormData !== 'undefined' && body instanceof FormData)
                return formSchema(body.entries());
        } catch (_) {}
        // Never consume streams, Request bodies, binary data or blobs.
        return schema('unsupported');
    }

    function firmware(path, status, value) {
        if (status < 200 || status >= 300 || value == null || typeof value !== 'object') return;
        const parts = path.toLowerCase().split('/');
        if (!parts.some(p => p === 'device' || p === 'system' || p === 'status')) return;
        let model = '', version = '', conflictModel = false, conflictVersion = false, visits = 0;
        const versionPattern = /^\d{1,3}\.\d{1,3}\.\d{1,3}(?:\.\d{1,8})?$/;
        const clean = key => typeof key === 'string' ? key.toLowerCase().replace(/[-_.]/g, '') : '';
        function walk(node, context, depth) {
            if (node == null || typeof node !== 'object' || depth > DEPTH || ++visits > 120) return;
            if (Array.isArray(node)) {
                for (let i = 0; i < Math.min(node.length, ARRAY_SAMPLE); i++) walk(dataProperty(node, i), context, depth + 1);
                return;
            }
            let count = 0;
            for (const k in node) {
                if (!own.call(node, k)) continue;
                if (++count > 80 || visits > 120) break;
                const key = clean(k), val = dataProperty(node, k);
                if (['model','modelname','devicemodel','productmodel'].includes(key) && typeof val === 'string') {
                    if (val === 'W6-1500') model = val;
                    else conflictModel = true;
                }
                const firmwareKey = ['firmwareversion','fwversion','softwareversion','firmware','fw'].includes(key) ||
                    (key === 'version' && (context || parts.includes('firmware') || parts.includes('software')));
                if (firmwareKey && typeof val === 'string' && versionPattern.test(val)) {
                    if (version && version !== val) conflictVersion = true;
                    else version = val;
                }
                if (typeof val === 'object' && val !== null)
                    walk(val, context || ['firmware','fw','software'].includes(key), depth + 1);
            }
        }
        try { walk(value, false, 0); } catch (_) { return; }
        if (conflictModel) model = '';
        if (conflictVersion) version = '';
        if (model || version) emit('firmware', {path, model, version});
    }

    function responseEvent(meta, path, status, outcome, result) {
        emit('response', {id: meta.id, transport: meta.transport, method: meta.method,
            path: path || meta.path, status: statusOf(status), outcome,
            schema: result ? result.schema : schema('unsupported')});
        if (result && result.json !== undefined && outcome === 'completed')
            firmware(path || meta.path, status, result.json);
    }

    function mediaHeader(headers) {
        try { return headers.get('content-type') || ''; } catch (_) { return ''; }
    }

    async function readBoundedResponse(response, contentType) {
        if (!contentKind(contentType)) return {schema: schema('unsupported'), json: undefined};
        if (limited || activeCloneReads >= CLONE_READ_LIMIT)
            return {schema: schema('unsupported', [], true), json: undefined};
        activeCloneReads++;
        let clone = null, reader = null, finished = false, size = 0;
        const chunks = [];
        try {
            // Content length is only a safety gate and is not emitted.
            const len = response.headers.get('content-length');
            if (len && /^\d+$/.test(len) && Number(len) > BODY_BYTES)
                return {schema: schema('unsupported', [], true), json: undefined};
            clone = response.clone(); // Original body remains unconsumed.
            if (!clone.body || typeof clone.body.getReader !== 'function' || typeof TextDecoder === 'undefined')
                return {schema: schema('unsupported'), json: undefined};
            reader = clone.body.getReader();
            const deadline = now() + 3500;
            while (true) {
                // Bound waits too; a slow response is metadata-only.
                const remaining = deadline - now();
                if (remaining <= 0) return {schema: schema('unsupported', [], true), json: undefined};
                let timer;
                const chunk = await Promise.race([
                    reader.read(),
                    new Promise(resolve => { timer = setTimeout(() => resolve(null), remaining); })
                ]).finally(() => clearTimeout(timer));
                if (!chunk) return {schema: schema('unsupported', [], true), json: undefined};
                if (chunk.done) { finished = true; break; }
                if (!(chunk.value instanceof Uint8Array)) return {schema: schema('unsupported'), json: undefined};
                size += chunk.value.byteLength;
                if (size > BODY_BYTES) return {schema: schema('unsupported', [], true), json: undefined};
                chunks.push(chunk.value);
            }
            const all = new Uint8Array(size);
            let offset = 0;
            for (const chunk of chunks) { all.set(chunk, offset); offset += chunk.byteLength; }
            const decoder = new TextDecoder('utf-8', {fatal: true});
            return textSchema(decoder.decode(all), contentType, false);
        } catch (_) { return {schema: schema('unsupported'), json: undefined}; }
        finally {
            activeCloneReads--;
            if (reader) {
                // Cancel clone branch only. Do not await: cancellation can await the original branch.
                if (!finished) try { Promise.resolve(reader.cancel()).catch(() => {}); } catch (_) {}
                try { reader.releaseLock(); } catch (_) {}
            } else if (clone && clone.body) {
                try { Promise.resolve(clone.body.cancel()).catch(() => {}); } catch (_) {}
            }
        }
    }

    function fetchMetadata(input, init) {
        try {
            let raw, method = 'GET', request = false;
            if (typeof input === 'string') raw = input;
            else if (typeof Request !== 'undefined' && input instanceof Request) {
                raw = input.url;
                method = input.method;
                request = true;
            } else if (input instanceof URLClass) raw = input.href;
            else return null;
            const path = pathOf(raw);
            if (path === null) return null;
            const m = dataProperty(init, 'method');
            if (typeof m === 'string') method = m;
            const body = dataProperty(init, 'body');
            const meta = {id: ++requestId, transport: 'fetch', method: methodOf(method), path,
                schema: body !== undefined ? requestSchema(body)
                    : request && !['GET','HEAD'].includes(methodOf(method)) ? schema('unsupported') : schema('none')};
            // A Request object may already carry a JSON/form body. Clone, never consume original.
            let detail = null;
            if (request && body === undefined && !['GET','HEAD'].includes(meta.method) && contentKind(mediaHeader(input.headers)))
                detail = readBoundedResponse(input, mediaHeader(input.headers));
            return {meta, detail};
        } catch (_) { return null; }
    }

    if (typeof window.fetch === 'function') {
        const original = window.fetch;
        window.fetch = function () {
            // Invoke with exactly the original arguments and this; return the original Promise.
            let captured = null;
            if (!limited) try { captured = fetchMetadata(arguments[0], arguments[1]); } catch (_) {}
            const promise = original.apply(this, arguments);
            if (limited || !captured) return promise;
            try {
                const {meta, detail} = captured;
                const recorded = detail ? detail.then(result => { meta.schema = result.schema; emit('request', meta); }) : (emit('request', meta), Promise.resolve());
                promise.then(async response => {
                    await recorded;
                    // A same-origin request may redirect elsewhere. Never inspect external response metadata.
                    if (limited) return;
                    const path = pathOf(response.url);
                    if (!response.url || path === null || response.type === 'opaque' || response.type === 'opaqueredirect') {
                        responseEvent(meta, meta.path, 0, 'opaque', null);
                        return;
                    }
                    const status = statusOf(response.status);
                    const result = await readBoundedResponse(response, mediaHeader(response.headers));
                    responseEvent(meta, path, status, 'completed', result);
                }, async () => { await recorded; responseEvent(meta, meta.path, 0, 'error', null); }).catch(() => {});
            } catch (_) {}
            return promise;
        };
    }

    if (typeof XMLHttpRequest !== 'undefined' && typeof XMLHttpRequest.prototype.open === 'function') {
        const proto = XMLHttpRequest.prototype;
        const nativeOpen = proto.open, nativeSend = proto.send;
        const pending = new WeakMap();
        function xhrResponse(xhr, meta, aborted) {
            try {
                const raw = xhr.responseURL;
                const path = pathOf(raw);
                const status = statusOf(xhr.status);
                if (!status) { responseEvent(meta, meta.path, 0, aborted ? 'aborted' : 'error', null); return; }
                if (!raw || path === null) {
                    responseEvent(meta, meta.path, 0, 'opaque', null);
                    return;
                }
                let result = {schema: schema('unsupported'), json: undefined};
                if (xhr.responseType === 'json') {
                    const value = xhr.response;
                    result = {schema: jsonSchema(value), json: value};
                } else if (!xhr.responseType || xhr.responseType === 'text') {
                    const contentType = xhr.getResponseHeader('content-type') || '';
                    if (contentKind(contentType)) result = textSchema(xhr.responseText, contentType, false);
                }
                responseEvent(meta, path, status, 'completed', result);
            } catch (_) {}
        }
        proto.open = function () {
            const result = nativeOpen.apply(this, arguments);
            try {
                pending.delete(this);
                const raw = arguments[1];
                const path = pathOf(typeof raw === 'string' ? raw : raw instanceof URLClass ? raw.href : null);
                if (path !== null) pending.set(this, {path, method: methodOf(arguments[0])});
            } catch (_) {}
            return result;
        };
        proto.send = function () {
            const saved = pending.get(this);
            if (!saved || limited) return nativeSend.apply(this, arguments);
            const xhr = this;
            const meta = {id: ++requestId, transport: 'xhr', method: saved.method, path: saved.path};
            let returned = false, ended = false, aborted = false, listening = false;
            const markAborted = () => { aborted = true; };
            const finish = () => {
                ended = true;
                try { xhr.removeEventListener('abort', markAborted); } catch (_) {}
                if (returned) xhrResponse(xhr, meta, aborted);
            };
            try {
                xhr.addEventListener('abort', markAborted, {once: true});
                xhr.addEventListener('loadend', finish, {once: true});
                listening = true;
            } catch (_) {}
            let result;
            try { result = nativeSend.apply(xhr, arguments); }
            catch (error) {
                try {
                    xhr.removeEventListener('loadend', finish);
                    xhr.removeEventListener('abort', markAborted);
                } catch (_) {}
                throw error;
            }
            returned = true;
            try {
                emit('request', Object.assign(meta, {schema: requestSchema(arguments[0])}));
                if (listening && ended) xhrResponse(xhr, meta, aborted);
            } catch (_) {}
            return result;
        };
    }

    let snapshotTimer = null;
    function queueSnapshot() {
        if (snapshotTimer !== null) clearTimeout(snapshotTimer);
        snapshotTimer = setTimeout(() => { snapshotTimer = null; snapshot(true); }, 550);
    }
    function nav(source) { emit('navigation', {path: safePath(location.pathname), route: routeOf(), source}); if (source !== 'submit') queueSnapshot(); }
    try {
        for (const method of ['pushState', 'replaceState']) {
            const original = history[method];
            if (typeof original !== 'function') continue;
            history[method] = function () {
                const result = original.apply(this, arguments);
                try { nav(method); } catch (_) {}
                return result;
            };
        }
        window.addEventListener('popstate', () => nav('popstate'));
        window.addEventListener('hashchange', () => nav('hashchange'));
        document.addEventListener('submit', () => { nav('submit'); snapshot(); }, true);
    } catch (_) {}

    const TAGS = new Set(['input','select','textarea','form','button','label','a']);
    const TYPES = new Set(['button','checkbox','color','date','datetime-local','email','file','hidden','image',
        'month','number','password','radio','range','reset','search','submit','tel','text','time','url','week','select-one','select-multiple','textarea']);
    const ROLES = new Set(['button','checkbox','radio','switch','textbox','combobox','listbox','option','form']);
    function attr(el, name) {
        try { return el.getAttribute(name) || ''; } catch (_) { return ''; }
    }
    function boolAttr(el, name) {
        try { return el.hasAttribute(name); } catch (_) { return false; }
    }
    const observedAssets = new Set();
    function scanAssets() {
        try {
            const scripts = document.querySelectorAll('script[src]');
            for (const el of scripts) {
                if (el.localName !== 'script') continue;
                const u = new URLClass(attr(el, 'src'), location.href);
                if (u.origin !== origin || u.username || u.password) continue;
                if (!/^\/(?:www\/)?static\/js\/[a-zA-Z0-9._-]+\.js$/.test(u.pathname)) continue;
                if (observedAssets.has(u.pathname) || observedAssets.size >= 128) continue;
                observedAssets.add(u.pathname);
                const candidate = u.pathname.replace(/^\/www/, '');
                const staticName = /^\/static\/js\/(?:main|runtime-main|[0-9]{1,4})\.[a-f0-9]{8,32}(?:\.chunk)?\.js$/i.test(candidate);
                emit('asset', {kind:'script', path:staticName ? candidate : '/static/js/~.js'});
            }
        } catch (_) {}
    }
    let lastSnapshot = '';
    function snapshot(automatic = false) {
        if (limited) return false;
        const items = [];
        let truncated = false;
        try {
            const nodes = document.querySelectorAll('input,select,textarea,form,button,label,a[role="button"]');
            for (const element of nodes) {
                if (items.length >= DOM_LIMIT) { truncated = true; break; }
                const tag = String(element.localName || '').toLowerCase();
                if (!TAGS.has(tag)) continue;
                const role = attr(element, 'role').toLowerCase();
                const rawType = tag === 'textarea' ? 'textarea' : tag === 'select'
                    ? (boolAttr(element, 'multiple') ? 'select-multiple' : 'select-one')
                    : tag === 'input' ? (attr(element, 'type').toLowerCase() || 'text')
                    : tag === 'button' ? (attr(element, 'type').toLowerCase() || 'submit') : '';
                const formId = tag === 'form' ? '' : atom(attr(element, 'form') ||
                    (element.form ? attr(element.form, 'id') : ''));
                let action = '';
                if (tag === 'form') action = pathOf(attr(element, 'action') || location.href) || '';
                const labelFor = tag === 'label' ? atom(attr(element, 'for')) : '';
                const item = {
                    tag, id: atom(attr(element, 'id')), name: atom(attr(element, 'name')),
                    inputType: TYPES.has(rawType) ? rawType : '', role: ROLES.has(role) ? role : '',
                    form: formId, for: labelFor,
                    method: tag === 'form' ? methodOf(attr(element, 'method') || 'GET') : '',
                    action, required: boolAttr(element, 'required'), disabled: boolAttr(element, 'disabled'),
                    readOnly: boolAttr(element, 'readonly')
                };
                const known = item.name && item.name !== '~' ? item.name : item.id;
                if (known && known !== '~' && (['checkbox','radio'].includes(rawType) || ['checkbox','radio','switch'].includes(role))) {
                    try { const checked = element.checked; if (typeof checked === 'boolean') item.checked = checked; } catch (_) {}
                }
                if (tag === 'select' && known && known !== '~') {
                    try {
                        const options = [];
                        for (const op of Array.from(element.options || []).slice(0,32)) {
                            const value = op.value;
                            let h = hintOf(known, value);
                            if (h === undefined && /^\d{1,3}$/.test(value)) h = hintOf(known, Number(value));
                            if (h !== undefined && !options.includes(h)) options.push(h);
                        }
                        if (options.length) item.options = options;
                    } catch (_) {}
                }
                items.push(item);
                // Deliberately no .value, checked, selected, textContent, innerText, labels' text,
                // placeholders, titles, aria-label, autocomplete, dataset, class, option labels, etc.
            }
        } catch (_) { truncated = true; }
        const signature = stringify([safePath(location.pathname),routeOf(),items,truncated]);
        if (!automatic || signature !== lastSnapshot) {
            emit('snapshot', {path: safePath(location.pathname), route: routeOf(), items, truncated});
            lastSnapshot = signature;
        }
        scanAssets();
        return !limited;
    }

    try {
        Object.defineProperty(window, '__bifrostCollector', {
            value: Object.freeze({snapshot: () => snapshot(false)}), configurable: false, writable: false
        });
    } catch (_) { return; }
    emit('ready', {path: safePath(location.pathname), route: routeOf(),
        mode: window.__bifrostMode === 'document-start' || window.__BIFROST_DOCUMENT_START === true ? 'document-start' : 'late'});
    try {
        function initial() {
            snapshot();
            if (typeof MutationObserver === 'function' && document.documentElement) {
                const observer = new MutationObserver(queueSnapshot);
                observer.observe(document.documentElement, {childList:true, subtree:true, attributes:true, attributeFilter:['disabled','aria-checked','aria-expanded','type','role','name','id']});
            }
        }
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', initial, {once: true});
        else initial();
    } catch (_) {}
}());

