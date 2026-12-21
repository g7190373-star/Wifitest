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
        for(int i=0;i<2001;i++)store.accept(base("ready").put("seq",i+1).toString());
        assertTrue(store.isFull());assertEquals(2000,store.size());store.clear();assertFalse(store.isFull());assertEquals(0,store.size());
    }
}
