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
    private static final int MAX_EVENTS=2000, MAX_BYTES=1_200_000, MAX_EVENT_BYTES=24*1024;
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
    private static final Set<String> EVENT=new HashSet<>(Arrays.asList("ready","navigation","request","response","snapshot","limit","firmware"));
    private final ArrayList<JSONObject> stored=new ArrayList<>();
    private long bytes=0;
    private boolean full=false;
    private int session=0, index=0;
    synchronized int size(){return stored.size();}
    synchronized boolean isFull(){return full;}
    synchronized void newSession(){session++;}
    synchronized void clear(){stored.clear();bytes=0;full=false;index=0;}
    synchronized JSONArray snapshot(){JSONArray a=new JSONArray();for(JSONObject e:stored)a.put(e);return a;}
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
        StringBuilder out=new StringBuilder();String[] parts=s.split("/",-1);
        for(int i=1;i<parts.length&&i<=12;i++){
            out.append('/');
            if(!parts[i].isEmpty())out.append(atom(parts[i]));
        }
        if(parts.length>13)out.append("/~");
        return out.length()==0?"/":out.toString();
    }
    private static JSONObject schema(JSONObject raw) throws Exception{
        JSONObject x=new JSONObject();
        if(raw==null)raw=new JSONObject();
        x.put("kind",choice(str(raw,"kind"),"unsupported","none","json","form","unsupported"));
        JSONArray result=new JSONArray(), input=raw.optJSONArray("fields");
        if(input!=null)for(int n=0;n<Math.min(input.length(),80);n++){
            JSONObject f=input.optJSONObject(n);if(f==null)continue;
            JSONArray a=f.optJSONArray("path");if(a==null)continue;
            JSONArray p=new JSONArray();
            for(int i=0;i<Math.min(a.length(),5);i++){Object val=a.opt(i);p.put(val instanceof String?atom((String)val):"~");}
            JSONObject row=new JSONObject();row.put("path",p);
            row.put("type",choice(str(f,"type"),"unknown","object","array","string","number","boolean","null","file","unknown"));
            result.put(row);
        }
        x.put("fields",result);x.put("truncated",flag(raw,"truncated")||(input!=null&&input.length()>80));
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
                    out.put("path",path(str(in,"path")));out.put("route",path(str(in,"route")));out.put("source",choice(str(in,"source"),"","pushState","replaceState","popstate","hashchange"));break;
                case "request": case "response":
                    out.put("id",number(in,"id",1,1000000,0));
                    out.put("transport",choice(str(in,"transport"),"","fetch","xhr"));
                    out.put("method",choice(str(in,"method"),"","GET","HEAD","POST","PUT","PATCH","DELETE","OPTIONS"));
                    out.put("path",path(str(in,"path")));out.put("schema",schema(in.optJSONObject("schema")));
                    if("response".equals(type)){
                        out.put("status",number(in,"status",0,599,0));
                        out.put("outcome",choice(str(in,"outcome"),"","completed","error","aborted","opaque"));
                    }break;
                case "snapshot":
                    out.put("path",path(str(in,"path")));out.put("route",path(str(in,"route")));JSONArray list=new JSONArray(), source=in.optJSONArray("items");
                    if(source!=null)for(int i=0;i<Math.min(source.length(),120);i++){
                        JSONObject value=source.optJSONObject(i);if(value==null)continue;JSONObject safe=item(value);if(safe!=null)list.put(safe);
                    }
                    out.put("items",list);out.put("truncated",flag(in,"truncated")||(source!=null&&source.length()>120));break;
                case "firmware":
                    String fp=path(str(in,"path")); if(!fp.matches("(?i)^/(?:[^/]+/)*(?:device|system|status)(?:/.*)?$"))return null; out.put("path",fp);out.put("model","W6-1500".equals(str(in,"model"))?"W6-1500":"");
                    String version=str(in,"version");out.put("version",version.matches("^[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}$")?version:"");break;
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
