-- The owner's home address, optional. Hidden by default like email: public pages (above all
-- the static archive) are easy to scrape, and an address says where someone lives.
alter table pet add column contact_address varchar(300);
alter table pet add column show_contact_address boolean not null default false;
