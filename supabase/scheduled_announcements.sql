-- 定时公告统一服务端方案（2026-12-23）
-- 三端（网页/管理安卓/管理iOS）只写 scheduled_announcements 表：建 pending、列 pending、取消=cancelled。
-- 执行器：Supabase pg_cron 每分钟跑 publish_due_announcements()，到点写 site_config.announcement。
-- 部署：在 Supabase SQL Editor 整段执行一次（需先在 Database > Extensions 启用 pg_cron；免费版可用）。
-- 备选：若 pg_cron 不可用，改 Edge Function + Cron 触发同一 RPC：select public.publish_due_announcements();
-- 注意：RLS 策略默认 authenticated 可读写；上线前把 using/with check 换成现有管理员判定
--       （与 site_config 写策略同一谓词），避免普通登录用户建定时公告。

create table if not exists public.scheduled_announcements (
  id bigint generated always as identity primary key,
  text text not null default '',
  publish_at timestamptz not null,
  status text not null default 'pending'
    check (status in ('pending','published','cancelled','expired')),
  created_at timestamptz not null default now(),
  published_at timestamptz,
  created_by uuid default auth.uid()
);
-- 兼容 iOS 旧表（只有 text/publish_at）：补列
alter table public.scheduled_announcements add column if not exists status text not null default 'pending';
alter table public.scheduled_announcements add column if not exists created_at timestamptz not null default now();
alter table public.scheduled_announcements add column if not exists published_at timestamptz;
alter table public.scheduled_announcements add column if not exists created_by uuid default auth.uid();
create index if not exists scheduled_announcements_due_idx
  on public.scheduled_announcements (status, publish_at);

alter table public.scheduled_announcements enable row level security;
drop policy if exists scheduled_announcements_admin_all on public.scheduled_announcements;
create policy scheduled_announcements_admin_all
  on public.scheduled_announcements for all to authenticated
  using (true) with check (true);  -- TODO 部署时换管理员谓词，见文件头

create or replace function public.publish_due_announcements()
returns integer language plpgsql security definer set search_path = public as $$
declare r record; n integer := 0;
begin
  perform pg_advisory_xact_lock(20261223);  -- 防 cron 重叠双发
  -- 过期超 24 小时不补发（与旧安卓本地语义一致）
  update public.scheduled_announcements set status='expired'
   where status='pending' and publish_at < now() - interval '24 hours';
  -- 到点的按时间顺序逐条发布，后发覆盖先发；空 text = 撤下公告
  for r in select * from public.scheduled_announcements
            where status='pending' and publish_at <= now()
            order by publish_at asc, id asc for update skip locked loop
    insert into public.site_config(key, value) values ('announcement', r.text)
      on conflict (key) do update set value = excluded.value;
    update public.scheduled_announcements
       set status='published', published_at=now() where id=r.id;
    n := n + 1;
  end loop;
  return n;
end $$;

revoke execute on function public.publish_due_announcements() from public, anon, authenticated;

create extension if not exists pg_cron;
select cron.unschedule('publish-due-announcements')
  where exists (select 1 from cron.job where jobname='publish-due-announcements');
select cron.schedule('publish-due-announcements', '* * * * *',
  $$select public.publish_due_announcements()$$);
