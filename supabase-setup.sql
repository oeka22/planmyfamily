-- FamilyHub: einmal im Supabase SQL Editor ausführen
create table if not exists public.fh_items (
  owner uuid not null default auth.uid(),
  coll text not null,
  id text not null,
  data jsonb not null,
  updated_at timestamptz not null default now(),
  primary key (owner, coll, id)
);
alter table public.fh_items enable row level security;
create policy "eigene Familie lesen"   on public.fh_items for select using (owner = auth.uid());
create policy "eigene Familie anlegen" on public.fh_items for insert with check (owner = auth.uid());
create policy "eigene Familie ändern"  on public.fh_items for update using (owner = auth.uid());
create policy "eigene Familie löschen" on public.fh_items for delete using (owner = auth.uid());
alter table public.fh_items replica identity full;
alter publication supabase_realtime add table public.fh_items;
