create extension if not exists pgcrypto with schema extensions;
create schema if not exists wifi_access;
revoke all on schema wifi_access from public, anon, authenticated;
grant usage on schema wifi_access to service_role;
create table wifi_access.devices (
 id uuid primary key default gen_random_uuid(), token_hash text unique not null,
 name text not null check(char_length(name) between 2 and 80),
 device text not null check(char_length(device)<=100), version text not null check(char_length(version)<=30),
 status text not null default 'pending' check(status in ('pending','approved','blocked')),
 owner boolean not null default false,
 created_at timestamptz not null default now(), last_seen timestamptz not null default now(),
 opens bigint not null default 0 check(opens>=0)
);
create table wifi_access.admin (
 singleton boolean primary key default true check(singleton),
 salt text not null, digest text not null,
 attempts integer not null default 0, window_start timestamptz not null default now()
);
create table wifi_access.sessions (
 token_hash text primary key, expires_at timestamptz not null
);
create table wifi_access.registration_limit (
 singleton boolean primary key default true check(singleton), attempts integer not null default 0, window_start timestamptz not null default now()
);
insert into wifi_access.registration_limit(singleton) values(true);
alter table wifi_access.devices enable row level security;
alter table wifi_access.admin enable row level security;
alter table wifi_access.sessions enable row level security;
alter table wifi_access.registration_limit enable row level security;
grant select, insert, update, delete on all tables in schema wifi_access to service_role;

create or replace function public.wifi_access_request(p_action text,p_token text default '',p_name text default '',p_device text default '',p_version text default '',p_code text default '',p_session text default '',p_id text default '',p_status text default '')
returns jsonb language plpgsql security invoker set search_path='' as $$
declare h text; a wifi_access.admin%rowtype; d wifi_access.devices%rowtype; lim wifi_access.registration_limit%rowtype; t text; ts timestamptz:=clock_timestamp(); 
begin
 if p_action in ('register','check','open','admin_login') then
  if p_token is null or p_token !~ '^[a-f0-9]{64}$' then return jsonb_build_object('status','invalid'); end if;
  h:=encode(extensions.digest(p_token,'sha256'),'hex');
 end if;
 if p_action='admin_login' then
  if p_code is null or p_code !~ '^[23456789A-HJ-NP-Z]{12}$' then return jsonb_build_object('status','invalid'); end if;
  select * into a from wifi_access.admin where singleton for update;
  if not found then return jsonb_build_object('status','unavailable'); end if;
  if a.window_start<ts-interval '5 minutes' then a.attempts:=0; a.window_start:=ts; end if;
  if a.attempts>=6 then return jsonb_build_object('status','rate_limited'); end if;
  if encode(extensions.digest(a.salt||p_code,'sha256'),'hex')<>a.digest then
   update wifi_access.admin set attempts=a.attempts+1,window_start=a.window_start where singleton;
   return jsonb_build_object('status','denied');
  end if;
  update wifi_access.admin set attempts=0,window_start=ts where singleton;
  delete from wifi_access.sessions where expires_at<ts;
  t:=encode(extensions.gen_random_bytes(32),'hex');
  insert into wifi_access.sessions values(encode(extensions.digest(t,'sha256'),'hex'),ts+interval '15 minutes');
  insert into wifi_access.devices(token_hash,name,device,version,status,owner,last_seen) values(h,'Administrador',left(p_device,100),left(p_version,30),'approved',true,ts)
   on conflict(token_hash) do update set status='approved',owner=true,last_seen=ts,device=excluded.device,version=excluded.version;
  return jsonb_build_object('status','approved','lease_seconds',86400,'session',t);
 elsif p_action in ('list','set_status','logout') then
  if p_session is null or p_session !~ '^[a-f0-9]{64}$' then return jsonb_build_object('status','denied'); end if;
  if not exists(select 1 from wifi_access.sessions where token_hash=encode(extensions.digest(p_session,'sha256'),'hex') and expires_at>ts) then return jsonb_build_object('status','denied'); end if;
  if p_action='logout' then delete from wifi_access.sessions where token_hash=encode(extensions.digest(p_session,'sha256'),'hex'); return jsonb_build_object('status','ok'); end if;
  if p_action='set_status' then
   if p_id is null or p_id !~ '^[0-9a-f-]{36}$' or p_status not in ('approved','blocked') then return jsonb_build_object('status','invalid'); end if;
   update wifi_access.devices set status=p_status where id=p_id::uuid and not owner;
   if not found then return jsonb_build_object('status','invalid'); end if;
   return jsonb_build_object('status','ok');
  end if;
  return jsonb_build_object('status','ok','devices', coalesce((select jsonb_agg(to_jsonb(x) order by x.last_seen desc) from (select id,name,device,version,status,owner,created_at,last_seen,opens from wifi_access.devices order by last_seen desc limit 500)x),'[]'::jsonb));
 elsif p_action in ('register','check','open') then
  select * into d from wifi_access.devices where token_hash=h for update;
  if not found then
   if p_action<>'register' then return jsonb_build_object('status','unregistered'); end if;
   if char_length(trim(p_name)) not between 2 and 80 then return jsonb_build_object('status','invalid'); end if;
   select * into lim from wifi_access.registration_limit where singleton for update;
   if lim.window_start<ts-interval '10 minutes' then lim.attempts:=0; lim.window_start:=ts; end if;
   if lim.attempts>=40 then return jsonb_build_object('status','rate_limited'); end if;
   update wifi_access.registration_limit set attempts=lim.attempts+1,window_start=lim.window_start where singleton;
   insert into wifi_access.devices(token_hash,name,device,version) values(h,trim(p_name),left(p_device,100),left(p_version,30)) on conflict(token_hash) do nothing;
   select * into d from wifi_access.devices where token_hash=h;
  end if;
  update wifi_access.devices set last_seen=ts,device=left(p_device,100),version=left(p_version,30), opens=opens+case when p_action='open' and status='approved' then 1 else 0 end where id=d.id returning * into d;
  return jsonb_build_object('status',d.status,'name',d.name,'lease_seconds',case when d.status='approved' then 86400 else 0 end);
 end if;
 return jsonb_build_object('status','invalid');
end $$;
revoke all on function public.wifi_access_request(text,text,text,text,text,text,text,text,text) from public,anon,authenticated;
grant execute on function public.wifi_access_request(text,text,text,text,text,text,text,text,text) to service_role;
