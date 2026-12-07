-- The background behind the pet's picture, chosen by the owner from a few set ones.
-- Null means the default (PINK). Named V8 because V7 is taken by "show publicly" (PR 16).
alter table pet add column background varchar(20);
alter table pet add constraint pet_background_check
    check (background in ('PINK', 'ROSE', 'PLUM', 'GREY'));
