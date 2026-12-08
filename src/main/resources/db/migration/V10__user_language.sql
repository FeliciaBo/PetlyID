-- Named V10 because V9 is taken by "must change password" (admin password reset).
-- The language a user picked with the SV | EN switch.
-- Null until they pick one; the site is then in Swedish.
alter table app_user add column language varchar(2);
alter table app_user add constraint app_user_language_check
    check (language in ('sv', 'en'));
