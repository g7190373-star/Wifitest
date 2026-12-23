package br.com.wificonfig.bifrost;
import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;
public class RecordStoreTest {
    private JSONObject base(String type) throws Exception {return new JSONObject().put("v",1).put("type",type).put("seq",1).put("ms",20);}
    @Test public void stripsUnknownFieldsAndSecretValues() throws Exception {
        RecordStore store=new RecordStore();store.newSession();
        String raw=base("request").put("id",3).put("method","POST").put("transport","fetch").put("path","/api/v1/session")
            .put("password","CanarySecret903").put("headers",new JSONObject().put("authorization","Bearer CanaryToken903"))
            .put("schema",new JSONObject("{\"kind\":\"json\",\"fields\":[{\"path\":[\"password\"],\"type\":\"string\",\"value\":\"CanarySecret903\"},{\"path\":[\"CanarySecret903\"],\"type\":\"string\"}]}")).toString();
        assertNotNull(store.accept(raw));String result=store.snapshot().toString();
        assertTrue(result.contains("password"));assertFalse(result.contains("Canary"));
        assertTrue(result.contains("/api/v1/session"));
    }
    @Test public void masksUrlIdentifiers() {assertEquals("/api/v1/~",RecordStore.path("/api/v1/sensitive-person-903"));assertEquals("/~",RecordStore.path("/api/v1/session?token=supersecret"));assertEquals("/~",RecordStore.path("/api/v1/%73ecret"));}
    @Test public void widgetDataStructuralOnly() throws Exception {
        RecordStore store=new RecordStore();String in=base("snapshot").put("items",new org.json.JSONArray("[{\"tag\":\"input\",\"id\":\"password\",\"value\":\"MySuperSecret123\",\"name\":\"MySuperSecret123\",\"inputType\":\"password\",\"label\":\"MySuperSecret123\"}]")).toString();
        assertNotNull(store.accept(in));String result=store.snapshot().toString();assertFalse(result.contains("MySuperSecret"));assertTrue(result.contains("password"));
    }
    @Test public void firmwareOnlyAdmitsExactPattern() throws Exception{
        RecordStore store=new RecordStore();
        JSONObject bad=base("firmware").put("path","/api/v1/device").put("model","SecretName").put("version","1.3.4-secret");
        assertNotNull(store.accept(bad.toString()));assertFalse(store.snapshot().toString().contains("SecretName"));
        JSONObject good=base("firmware").put("path","/api/v1/device").put("model","W6-1500").put("version","1.33.19");
        assertNotNull(store.accept(good.toString()));assertTrue(store.snapshot().toString().contains("1.33.19"));
    }
    @Test public void rejectsInvalidEventsAndCapsStorage() throws Exception{
        RecordStore store=new RecordStore();assertNull(store.accept(base("secret").toString()));
        assertNull(store.accept("{\"v\":1,\"type\":\"request\",\"seq\":\"123456\"}"));
        for(int i=0;i<6001;i++)store.accept(base("ready").put("seq",i+1).toString());
        assertTrue(store.isFull());assertEquals(6000,store.size());store.clear();assertFalse(store.isFull());assertEquals(0,store.size());
    }

    private JSONObject field(String key,String type,Object hint) throws Exception {
        return new JSONObject().put("path",new org.json.JSONArray().put(key)).put("type",type).put("hint",hint);
    }
    @Test public void acceptsTechnicalHintsButRejectsSecretsAndGenericIds() throws Exception {
        RecordStore store=new RecordStore();
        org.json.JSONArray input=new org.json.JSONArray().put(field("channel","number",6)).put(field("configuredChannel","number",999))
          .put(field("enabled","boolean",true)).put(field("password","string","NeverExportMe")).put(field("id","number",42))
          .put(field("radioID","number",1)).put(field("bandwidth","number",80)).put(field("security","string","wpa2-psk"))
          .put(field("mode","number",5)).put(field("actionid","number",250));
        JSONObject evt=base("response").put("path","/api/v1/radio/radio0").put("id",1)
          .put("schema",new JSONObject().put("kind","json").put("fields",input));
        org.json.JSONArray fields=store.accept(evt.toString()).getJSONObject("schema").getJSONArray("fields");
        assertEquals(6,fields.getJSONObject(0).getInt("hint"));
        assertFalse(fields.getJSONObject(1).has("hint"));
        assertTrue(fields.getJSONObject(2).getBoolean("hint"));
        assertFalse(fields.getJSONObject(3).has("hint"));
        assertFalse(fields.getJSONObject(4).has("hint"));
        assertEquals(1,fields.getJSONObject(5).getInt("hint"));
        assertEquals(80,fields.getJSONObject(6).getInt("hint"));
        assertEquals("wpa2-psk",fields.getJSONObject(7).getString("hint"));
        assertEquals(5,fields.getJSONObject(8).getInt("hint"));
        assertFalse(store.snapshot().toString().contains("NeverExportMe"));
        JSONObject action=base("request").put("path","/api/v1/action/update").put("schema",new JSONObject().put("kind","json")
          .put("fields",new org.json.JSONArray().put(field("actionid","number",42)).put(field("mode","number",7))));
        fields=store.accept(action.toString()).getJSONObject("schema").getJSONArray("fields");
        assertEquals(42,fields.getJSONObject(0).getInt("hint"));
        assertEquals(7,fields.getJSONObject(1).getInt("hint"));
        evt.put("path","/api/v1/session");
        fields=store.accept(evt.toString()).getJSONObject("schema").getJSONArray("fields");
        for(int i=0;i<fields.length();i++)assertFalse(fields.getJSONObject(i).has("hint"));
    }
    @Test public void safeOptionsAndChecked() throws Exception {
        RecordStore store=new RecordStore();
        org.json.JSONArray controls=new org.json.JSONArray()
          .put(new JSONObject().put("tag","select").put("id","channel").put("options",new org.json.JSONArray().put(1).put(6).put(11).put("Canary").put(222)))
          .put(new JSONObject().put("tag","input").put("id","enable").put("inputType","checkbox").put("checked",true))
          .put(new JSONObject().put("tag","input").put("id","password").put("inputType","checkbox").put("checked",true));
        org.json.JSONArray output=store.accept(base("snapshot").put("items",controls).toString()).getJSONArray("items");
        assertEquals(3,output.getJSONObject(0).getJSONArray("options").length());assertTrue(output.getJSONObject(1).getBoolean("checked"));
        assertFalse(output.getJSONObject(2).has("checked"));assertFalse(store.snapshot().toString().contains("Canary"));
    }
    @Test public void preservesOnlyDocumentedLiteralRoutesAndAssetPatterns() throws Exception {
        assertEquals("/api/v1/device/0",RecordStore.path("/api/v1/device/0"));assertEquals("/api/v1/system/0",RecordStore.path("/api/v1/system/0"));
        assertEquals("/api/v1/device/~",RecordStore.path("/api/v1/device/12345"));
        RecordStore store=new RecordStore();
        assertNotNull(store.accept(base("asset").put("kind","script").put("path","/static/js/main.abcdef01.js").toString()));
        assertNotNull(store.accept(base("asset").put("kind","script").put("path","/static/js/2.abcdef01.chunk.js").toString()));
        assertNull(store.accept(base("asset").put("kind","script").put("path","/static/js/Canary123.js").toString()));
        assertNotNull(store.accept(base("firmware").put("path","/api/v1/device/0").put("model","W6-1500").put("version","1.2.3.12345").toString()));
        assertTrue(store.snapshot().toString().contains("1.2.3.12345"));
    }
    @Test public void checkpointRestoresOnlySanitizedData() throws Exception {
        RecordStore a=new RecordStore();a.newSession();
        assertNotNull(a.accept(base("ready").put("path","/api/v1/device/0").put("password","CanarySecret").toString()));
        org.json.JSONArray report=a.snapshot();report.getJSONObject(0).put("secret","Canary");
        RecordStore b=new RecordStore();b.restore(report);assertEquals(1,b.size());
        assertFalse(b.snapshot().toString().contains("Canary"));
        b.newSession();assertEquals(2,b.accept(base("ready").toString()).getInt("session"));
    }
}
