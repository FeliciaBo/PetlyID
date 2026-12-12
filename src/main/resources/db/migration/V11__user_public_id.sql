-- A random id for each user, used in admin links (/admin/users/{public_id}/...) instead of
-- the row number. The row number counts up (1, 2, 3...), so it shows how many accounts
-- there are and is easy to guess; the public id says nothing about the user.
-- Existing users get one here; new users get one from the app when they are created.
alter table app_user add column public_id uuid not null default gen_random_uuid();
alter table app_user add constraint app_user_public_id_key unique (public_id);
