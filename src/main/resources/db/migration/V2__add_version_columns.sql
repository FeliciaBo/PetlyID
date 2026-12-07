-- Optimistic locking: every update raises the version by 1, and an update based on an
-- older version is refused, so two people editing at once can't silently overwrite each other.
alter table pet      add column version bigint not null default 0;
alter table app_user add column version bigint not null default 0;
