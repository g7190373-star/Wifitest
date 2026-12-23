package br.com.wificonfig.bifrost;

import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Rebuilds a strictly bounded, structural report; never persists untrusted JSON directly. */
final class RecordStore {
    private static final int MAX_EVENTS=6000, MAX_BYTES=5_000_000, MAX_EVENT_BYTES=24*1024;
    // Deliberately static vocabulary. No user-created values or arbitrary path segments.
    private static final Set<String> WORDS=new HashSet<>(Arrays.asList((
        "2.4g 2.4ghz 2g 2ghz 5g 5ghz 6g 6ghz access access_token account acl acl_capability acl_config acs action actions active add " +
        "address addresses admin administration administrator adminpassword advanced ajax alert api apis app apply array arrays asp aspx " +
        "assets auth authenticate authentication authenticationmode authmode authorization authresult authstatus available back band " +
        "band_steering bandsteering bandwidth basic bifrost bin body bridge bridged btn button bytes cancel cancelbtn capability cgi " +
        "cgi-bin channel channels channelwidth checkbox client close cmd code command commands config configdata configuration " +
        "configurationdata configure configured confirm confirmbtn confirmpassword confirmpwd connect connected connected_device connection " +
        "connections connectionstatus connectiontype connexion container content continue control count counter counters country credential " +
        "credentials csrf csrfparam csrftoken ctrl currentpassword cwmp dashboard data date default defaultgateway defaultinterface delete " +
        "destination detail details device deviceinfo devicemodel devicename devices dhcp dhcpv4 dhcpv6 dialog disable disabled disconnect " +
        "disconnected dmz dns dnsconfig dnsserver dnsservers domain download downloadspeed dst easymesh edit editbtn enable enablebtn " +
        "enablecheckbox enabled enablesmartconnoff enablesmartconnon encryption enterprise epon equipment err errcode error errorcode eth " +
        "ethernet expert failure field fields firewall firmware firmwareversion flag flags form formdata forms forward forwarding frequency " +
        "frequencyband fw fwversion gateway get global global_routing goform gpon group groups guest guestnetwork guide hardware " +
        "hardwareversion hidden home host hostname htm html http https id ids iface inactive index info inmesh input inputpassword " +
        "inputtext install installation interface interface_statistics interfaces internet internetconfig internetstatus internetwizard ip " +
        "ipaddress iptype ipv4 ipv6 item items js json key keys label lan lanconfig language lanip lanstatus lease leasetime length link " +
        "links linkspeed list listdata load login login_route_form loginbtn loginbutton loginform loginname loginpassword loginstep " +
        "logintype loginuser logo logout mac macaddress main management mask max menu mesh message messages method mimo min mlo modal mode " +
        "model modelname modem module modules mru mruvalue mtu mtuauto mtuvalue name names nat nav navigation net netmask network " +
        "network_status networkconfig networks networkstatus newpassword next ntwk object objects offline ok oldpassword online ont onu " +
        "open operation operations optical opticalpower optics option options overview packets page pages panel parameter parameters params " +
        "pass passwd password passwordfield passwordinput path payload pbit pc pc-login-btn pc-login-password personal php pon popup port " +
        "portforwarding portmapping ports power ppp pppoa pppoe pppoepassword pppoeuser pppoeusername ppppassword pppuser pppusername " +
        "prefix prefixlength previous primary priority product productmodel productname profile profiles protocol psk public pwd " +
        "pwdpppoepon qos quick radio radio0 radio1 radios rate read readonly reboot refresh refresh_token refreshdata region remote " +
        "remote_web_access remoteaccess remotemanagement remove request requestid required reset resetbtn response rest restart result " +
        "resultcode results ret return retval role route routed routeid router routermode routers routes routing row rpc rssi rx rxbytes " +
        "rxpackets save savebtn savebtnpon savebutton secondary secret section security securitysettings select selectbox selected serial " +
        "serialnumber server service servicelist services session sessionid sessionkey sessiontoken set setpassword setpwd setting settings " +
        "settingsbtn setup signal smart smartconn smartconnect sn software softwareversion source speed src ssid ssidindex ssidname ssids " +
        "ssidsettings start state static statistics stats status statusbtn statusdata statusinfo steering step stop strength submit " +
        "submitbutton subnet subnetmask success switch system systeminfo tab table tabs target tbody tcp td temperature text time timezone " +
        "title token total tr tr069 traffic tx txbytes txpackets txpower type types udp ui unavailable update upload uploadspeed upnp " +
        "uptime uri url user userfield username usernameinput userpassword_ctrl userpasswordctrl users usr usrpppoepon v1 v2 v3 v4 " +
        "validation value values verification verified verify version vid view views visibility visible vlan vlanen vlanenable vlanid " +
        "voltage w6 wan wan_internet_account_ctrl wan_internet_password_ctrl wan_lan_list wan_service_type wanconfig wanconnection " +
        "wanconnectionstatus wanip wanremoteaccess wanstatus wantype web wifi wifi0 wifi1 wifi_config wificfg wificonfig wifiinfo wifiqos " +
        "wireless wirelessbasic wirelesssecurity wirelesssettings wizard wlan wlan0 wlan1 wlanbasic wlancfg wlandbho wlanguidebasic " +
        "wlanintelligent wlanradio wlansecurity wlansettings wlantouch wpa wpa2 wpa2personal wpa2personalpwd wpa3 wpa3personal wps write " +
        "www").split(" ")));
    private static final Set<String> EVENT=new HashSet<>(Arrays.asList("ready","navigation","request","response","snapshot","limit","firmware","asset"));
    static {
        // Exact technical keys drawn from the manufacturer's Bifrost OpenAPI.
        WORDS.addAll(Arrays.asList(("action address_mode_v6 admin admin_password alias backhaul backhaul_mac backhaul_rssi backup_restore band_steering bandwidth beamforming broadcast bssid channel cipher client_mode_rssi clonedmac config configuredchannel connected_device controllerip crypto custom_default_config cypher device dmz dns_v4 dns_v6 easymesh enable enable_ip_range enabled extension firmware_update frequency fw_version gateway gateway_v6 has_internet http_request id ieee_std interface interface_id interfaceid ip4 ip6_count ip6_list ipv6 ipv6enabled is_manageable isroot key lan leds limited_user_enabled login_enable mac mode model mtu mu_mimo multicast_vlanid napt_enable neighbors netmask ofdma operationmode opmode password pingwan port power pppoe prefix_enable protocol radio radio0 radioid rangeend rangestart remote_web_access remotize_connected running server service show_wizard sip_alg ssid status syncing system token twt type update upgrade_by_file upnp upnp_wan_if uptime user username vlan_enable vlanid wan wan_cable wireless wps wps_status").split(" ")));
    }
    static { WORDS.addAll(Arrays.asList("actionid aes auto sytem tkip wpa-psk wpa2-psk wpa3-sae".split(" "))); }
    private final ArrayList<JSONObject> stored=new ArrayList<>();
    private long bytes=0;
    private boolean full=false;
    private int session=0, index=0;
    synchronized int size(){return stored.size();}
    synchronized boolean isFull(){return full;}
    synchronized void newSession(){session++;}
    synchronized void clear(){stored.clear();bytes=0;full=false;index=0;}
    synchronized JSONArray snapshot(){JSONArray a=new JSONArray();for(JSONObject e:stored)a.put(e);return a;}
    synchronized void restore(JSONArray snapshot){
        if(snapshot==null)return;
        clear();session=0;
        for(int i=0;i<Math.min(snapshot.length(),MAX_EVENTS);i++){
            JSONObject saved=snapshot.optJSONObject(i);if(saved==null)continue;
            int savedSession=number(saved,"session",0,1000000,session);
            session=Math.max(session,savedSession);
            accept(saved.toString());if(full)break;
        }
    }
    private static String str(JSONObject obj,String key){Object value=obj.opt(key);return value instanceof String?(String)value:"";}
    private static int number(JSONObject obj,String key,int min,int max,int fallback){
        Object value=obj.opt(key);if(!(value instanceof Number))return fallback;
        double d=((Number)value).doubleValue();
        return Double.isFinite(d)&&d==Math.floor(d)&&d>=min&&d<=max?(int)d:fallback;
    }
    private static boolean flag(JSONObject obj,String k){return Boolean.TRUE.equals(obj.opt(k));}
    private static String choice(String s,String fallback,String... choices){for(String v:choices)if(v.equals(s))return v;return fallback;}
    static String atom(String s){
        if(s.isEmpty())return "";
        if("~".equals(s)||"[]".equals(s))return s;
        String l=s.toLowerCase(Locale.ROOT);
        if(WORDS.contains(l)&&l.length()<=64)return s;
        if(!s.matches("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$"))return "~";
        String[] pieces=l.split("[-_.]",-1);if(pieces.length>12)return "~";
        for(String piece:pieces)if(!WORDS.contains(piece))return "~";
        return s;
    }
    static String path(String s){
        if(s.isEmpty())return "";
        if(s.length()>512||!s.startsWith("/")||s.contains("?")||s.contains("#")||s.contains("\\")||s.contains("%"))return "/~";
        // A literal zero is documented for these singleton routes only; never export arbitrary identifiers.
        if(s.matches("^/(?:api/v1/)?(?:device|system)/0/?$"))return s;
        StringBuilder out=new StringBuilder();String[] parts=s.split("/",-1);
        for(int i=1;i<parts.length&&i<=12;i++){
            out.append('/');
            if(!parts[i].isEmpty())out.append(atom(parts[i]));
        }
        if(parts.length>13)out.append("/~");
        return out.length()==0?"/":out.toString();
    }
    private static String normalized(String value){return value.toLowerCase(Locale.ROOT).replaceAll("[-_.]","");}
    private static final Set<String> BOOL_KEYS=new HashSet<>(Arrays.asList(
        "enable","enabled","disable","disabled","active","inactive","success","ok","connected","showwizard","loginenable","hasinternet","wancable","remotizeconnected","firmwareupdate","wpsstatus","limiteduserenabled","sipalg","upnp","naptenable","vlanenable","prefixenable","broadcast","wps","isroot","mumimo","beamforming","ofdma","twt","enableiprange","ipv6enabled","pingwan","running","syncing","bandsteering","remoteaccess","remotemanagement","smartconnect","smartconn"));
    private static final Set<String> ENUM_KEYS=new HashSet<>(Arrays.asList(
        "mode","operationmode","addressmodev6","protocol","connectiontype","wantype","authmode","authenticationmode","security","encryption","opmode","ieeestd","frequency","frequencyband","band","cypher","cipher","crypto","extension","radioid","channel","configuredchannel","channelwidth","bandwidth","type","backhaul"));
    private static final Set<String> ENUM_VALUES=new HashSet<>(Arrays.asList(
        "pppoe","dhcp","static","bridge","bridged","routed","ipoe","auto","automatic","dynamic","manual","ipv4","ipv6","ipv4v6","dual","dualstack","router","ap","accesspoint","access_point","repeater","mesh","inmesh","easymesh","off","on","enabled","disabled","none","open","wpa","wpa2","wpa3","wpa2-psk","wpa3-sae","wpa2/wpa3","wpa2-wpa3","wpa-psk","wpa/wpa2","wpa2personal","wpa3personal","aes","tkip","ccmp","tkip+aes","sae","psk","radio0","radio1","2.4g","2.4ghz","2g","5g","5ghz","802.11b","802.11g","802.11n","802.11a","802.11ac","802.11ax","b","g","n","a","ac","ax","b/g/n","a/n/ac/ax","mixed","upper","lower","above","below","ethernet","wireless"));
    private static boolean statusKey(String k){return BOOL_KEYS.contains(k)||k.equals("status")||k.equals("result");}
    private static boolean safePathForHint(String path) {
        // No metadata values whatsoever from authentication, credentials, or unrecognized endpoints.
        return path.matches("(?i)^/(?:api/v1/)?(?:device(?:/0)?|system(?:/0)?|status|wan|pppoe|wireless|radio(?:/radio[01])?|remote_web_access|lan|interface|easymesh|band_steering|action/update)/?$");
    }
    private static Object safeScalar(String key,Object raw){
        if(raw==null||raw==JSONObject.NULL)return null;
        String k=normalized(key);
        if(raw instanceof Boolean)return statusKey(k)?raw:null;
        if(raw instanceof Number){
            double d=((Number)raw).doubleValue(); if(!Double.isFinite(d))return null;
            if(k.equals("frequency")||k.equals("radioid"))return (d==0||d==1)?(int)d:null;
            if(d!=Math.floor(d))return null;
            if((k.equals("channel")||k.equals("configuredchannel"))&&(d>=0&&d<=196))return (int)d;
            if((k.equals("channelwidth")||k.equals("bandwidth"))&&(d==20||d==40||d==80||d==160))return (int)d;
            if(k.equals("port")&&(d==80||d==443||d==8080||d==8443))return (int)d;
            if(k.equals("mtu")&&(d==1280||d==1480||d==1492||d==1500))return (int)d;
            if(k.equals("actionid")&&d>=0&&d<=255)return (int)d;
            if(Arrays.asList("mode","operationmode","opmode","protocol","crypto","cipher","cypher").contains(k)&&d>=0&&d<=32)return (int)d;
            if((statusKey(k)||ENUM_KEYS.contains(k))&&(d==0||d==1))return (int)d;
            if((k.equals("code")||k.equals("resultcode")||k.equals("errorcode")||k.equals("status"))&&(d==0||d==1||d==2||d==200||d==400||d==401||d==403||d==500))return (int)d;
            return null;
        }
        if(raw instanceof String){
            String value=((String)raw).toLowerCase(Locale.ROOT);
            if(ENUM_KEYS.contains(k)&&ENUM_VALUES.contains(value))return value;
            // Numeric option strings, but only after validation against the exact numeric field.
            if(value.length()<=5&&value.matches("[0-9]+(?:\\.[0-9]+)?")){
                try {Object safe=safeScalar(key,Double.valueOf(value));return safe==null?null:value;}catch(NumberFormatException ignored){}
            }
            if(statusKey(k)&&("true".equals(value)||"false".equals(value)))return value;
        }
        return null;
    }
    private static String controlKey(JSONObject raw){
        for(String field:new String[]{"id","name"}){
            String safe=atom(str(raw,field));String key=normalized(safe);
            if(!safe.isEmpty()&&!safe.equals("~")&&(statusKey(key)||ENUM_KEYS.contains(key)||key.equals("configuredchannel")||key.equals("mtu")||key.equals("port")))return safe;
        }
        return "";
    }
    private static String assetPath(String value){
        if(value.matches("^/(?:static/js|js|assets)/~\\.js$"))return value;
        if(value.matches("^/(?:www/)?static/js/(?:main|runtime-main)\\.[a-fA-F0-9]{8,32}(?:\\.chunk)?\\.js$")||
            value.matches("^/(?:www/)?static/js/[0-9]{1,6}\\.[a-fA-F0-9]{8,32}\\.chunk\\.js$"))return value;
        return "";
    }
    private static JSONObject schema(JSONObject raw,String apiPath) throws Exception{
        JSONObject x=new JSONObject();
        if(raw==null)raw=new JSONObject();
        x.put("kind",choice(str(raw,"kind"),"unsupported","none","json","form","unsupported"));
        JSONArray result=new JSONArray(), input=raw.optJSONArray("fields");
        if(input!=null)for(int n=0;n<Math.min(input.length(),160);n++){
            JSONObject f=input.optJSONObject(n);if(f==null)continue;
            JSONArray a=f.optJSONArray("path");if(a==null)continue;
            JSONArray p=new JSONArray();
            for(int i=0;i<Math.min(a.length(),8);i++){Object val=a.opt(i);p.put(val instanceof String?atom((String)val):"~");}
            JSONObject row=new JSONObject();row.put("path",p);
            row.put("type",choice(str(f,"type"),"unknown","object","array","string","number","boolean","null","file","unknown"));
            if(safePathForHint(apiPath)&&p.length()>0){
                Object hint=f.opt("hint");String t=row.optString("type");
                boolean typeMatches=(hint instanceof Boolean&&"boolean".equals(t))||(hint instanceof Number&&"number".equals(t))||(hint instanceof String&&"string".equals(t));
                if(typeMatches){
                    String leaf=p.optString(p.length()-1);
                    boolean action=apiPath.matches("^/(?:api/v1/)?action/update/?$");
                    if(!"actionid".equals(normalized(leaf))||action){
                        Object safe=safeScalar(leaf,hint);if(safe!=null)row.put("hint",safe);
                    }
                }
            }
            result.put(row);
        }
        x.put("fields",result);x.put("truncated",flag(raw,"truncated")||(input!=null&&input.length()>160));
        return x;
    }
    private static JSONObject item(JSONObject raw) throws Exception{
        JSONObject out=new JSONObject();
        String tag=choice(str(raw,"tag"),"","input","select","textarea","form","button","label","a");
        if(tag.isEmpty())return null;
        out.put("tag",tag);
        for(String k:new String[]{"id","name","form","for"})out.put(k,atom(str(raw,k)));
        out.put("inputType",choice(str(raw,"inputType"),"","text","password","checkbox","radio","submit","button","reset","hidden","number","email","tel","url","search","file","date","time","range","color","select-one","select-multiple","textarea"));
        out.put("role",choice(str(raw,"role"),"","button","checkbox","radio","switch","combobox","textbox","listbox","option","tab","menuitem","link","form","slider","spinbutton"));
        out.put("method",choice(str(raw,"method"),"","GET","POST","PUT","PATCH","DELETE","HEAD","OPTIONS","get","post","put","patch","delete","head","options"));
        out.put("action",path(str(raw,"action")));
        for(String k:new String[]{"required","disabled","readOnly"})out.put(k,flag(raw,k));
        String key=controlKey(raw),kind=out.optString("inputType"),role=out.optString("role");
        if(!key.isEmpty()&&raw.opt("checked") instanceof Boolean&&("checkbox".equals(kind)||"radio".equals(kind)||"switch".equals(role)||"checkbox".equals(role)||"radio".equals(role)))
            out.put("checked",raw.opt("checked"));
        if(!key.isEmpty()&&("select".equals(tag)||"combobox".equals(role)||"listbox".equals(role))){
            JSONArray options=raw.optJSONArray("options"),sanitized=new JSONArray();
            if(options!=null){for(int i=0;i<Math.min(32,options.length());i++){
                Object value=safeScalar(key,options.opt(i));if(value!=null)sanitized.put(value);
            }}
            if(sanitized.length()>0)out.put("options",sanitized);
        }
        return out;
    }
    synchronized JSONObject accept(String json){
        if(full||json==null||json.length()>MAX_EVENT_BYTES||json.getBytes(StandardCharsets.UTF_8).length>MAX_EVENT_BYTES)return null;
        try{
            JSONObject in=new JSONObject(json);
            if(number(in,"v",1,1,0)!=1)return null;
            String type=str(in,"type");if(!EVENT.contains(type))return null;
            int seq=number(in,"seq",1,1000000,-1);if(seq<0)return null;
            JSONObject out=new JSONObject();
            out.put("v",1);out.put("type",type);out.put("seq",seq);
            out.put("ms",number(in,"ms",0,86400000,0));out.put("session",session);out.put("index",index+1);
            switch(type){
                case "ready":
                    out.put("path",path(str(in,"path")));out.put("route",path(str(in,"route")));out.put("mode",choice(str(in,"mode"),"late","document-start","late"));break;
                case "navigation":
                    out.put("path",path(str(in,"path")));out.put("route",path(str(in,"route")));out.put("source",choice(str(in,"source"),"","pushState","replaceState","popstate","hashchange","submit"));break;
                case "request": case "response":
                    out.put("id",number(in,"id",1,1000000,0));
                    out.put("transport",choice(str(in,"transport"),"","fetch","xhr"));
                    out.put("method",choice(str(in,"method"),"","GET","HEAD","POST","PUT","PATCH","DELETE","OPTIONS"));
                    out.put("path",path(str(in,"path")));out.put("schema",schema(in.optJSONObject("schema"),out.optString("path")));
                    if("response".equals(type)){
                        out.put("status",number(in,"status",0,599,0));
                        out.put("outcome",choice(str(in,"outcome"),"","completed","error","aborted","opaque"));
                    }break;
                case "snapshot":
                    out.put("path",path(str(in,"path")));out.put("route",path(str(in,"route")));JSONArray list=new JSONArray(), source=in.optJSONArray("items");
                    if(source!=null)for(int i=0;i<Math.min(source.length(),240);i++){
                        JSONObject value=source.optJSONObject(i);if(value==null)continue;JSONObject safe=item(value);if(safe!=null)list.put(safe);
                    }
                    out.put("items",list);out.put("truncated",flag(in,"truncated")||(source!=null&&source.length()>240));break;
                case "firmware":
                    String fp=path(str(in,"path")); if(!fp.matches("(?i)^/(?:[^/]+/)*(?:device|system|status)(?:/.*)?$"))return null; out.put("path",fp);out.put("model","W6-1500".equals(str(in,"model"))?"W6-1500":"");
                    String version=str(in,"version");out.put("version",version.matches("^[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}(?:\\.[0-9]{1,8})?$")?version:"");break;
                case "asset":
                    String asset=assetPath(str(in,"path")); if(asset.isEmpty()||!"script".equals(str(in,"kind")))return null;
                    out.put("path",asset);out.put("kind","script");break;
                case "limit":out.put("reason",choice(str(in,"reason"),"","event_limit","byte_limit"));break;
            }
            int amount=out.toString().getBytes(StandardCharsets.UTF_8).length;
            if(stored.size()>=MAX_EVENTS||bytes+amount>MAX_BYTES){full=true;return null;}
            stored.add(out);index++;bytes+=amount;
            if(stored.size()>=MAX_EVENTS||bytes>=MAX_BYTES)full=true;
            return out;
        }catch(Exception e){return null;}
    }
}

