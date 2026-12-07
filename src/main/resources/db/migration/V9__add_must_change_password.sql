-- Set when an admin resets a user's password (there is no email reset).
-- The user logs in with the temporary password and must choose a new one
-- before they can use any other page. Cleared when they change it.
-- (V10 is taken by the Swedish language work: app_user.language.)
alter table app_user add column must_change_password boolean not null default false;
