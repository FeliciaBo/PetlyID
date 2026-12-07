-- Tags and users are never deleted any more.
-- A retired tag keeps its row, so its printed QR code shows "no longer in use"
-- instead of 404, and the code can never be created again.
-- A disabled user keeps their row (and email) but can't log in.
alter table pet      add column status  varchar(20) not null default 'ACTIVE';
alter table app_user add column enabled boolean     not null default true;
