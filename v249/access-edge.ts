const url = Deno.env.get("SUPABASE_URL");
const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
const allowed = new Set(["register","check","open","request_unlock","request_access","admin_login","list","set_status","logout","unread","mark_read"]);
const reply = (x: unknown, status = 200) => new Response(JSON.stringify(x), {status,headers:{"content-type":"application/json","cache-control":"no-store"}});
Deno.serve(async (req) => {
  if (req.method !== "POST") return reply({status:"invalid"},405);
  try {
    if (!url || !key) return reply({status:"unavailable"},503);
    const raw = await req.text();
    if (raw.length > 4096) return reply({status:"invalid"},413);
    const b = JSON.parse(raw);
    if (!b || !allowed.has(b.action)) return reply({status:"invalid"},400);
    const field = (n: string, max: number) => typeof b[n]==="string" && b[n].length<=max ? b[n] : "";
    const p = {p_action:b.action,p_token:field("token",64),p_name:field("name",80),p_device:field("device",100),p_version:field("version",30),p_code:field("code",12),p_session:field("session",64),p_id:field("id",36),p_status:field("status",16)};
    const upstream = await fetch(url+"/rest/v1/rpc/wifi_access_request", {method:"POST",headers:{"apikey":key,"Authorization":"Bearer "+key,"Content-Type":"application/json"},body:JSON.stringify(p),signal:AbortSignal.timeout(6000)});
    if (!upstream.ok) return reply({status:"unavailable"},503);
    const result = await upstream.json();
    return reply(result);
  } catch { return reply({status:"unavailable"},503); }
});
