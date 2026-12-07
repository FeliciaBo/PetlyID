-- Owners choose which contact details the public tag page (and the static archive) shows.
-- Name and phone stay shown as before. Email is hidden by default, existing tags included,
-- since public pages (above all the static archive) are easy to scrape for addresses.
-- The owner ticks "Show on the tag page" to make a detail public again.
alter table pet add column show_contact_name  boolean not null default true;
alter table pet add column show_contact_phone boolean not null default true;
alter table pet add column show_contact_email boolean not null default false;
