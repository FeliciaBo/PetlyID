-- Named V12 because V11 is taken by the user public id (PR 39).
-- Limits on how long personal data is kept (GDPR, "storage limitation").
--
-- 1. When an admin removes a user, the time is saved. RetentionJobs deletes the user row
--    (email and password hash) once it is older than app.retention.removed-user-days.
--    Users removed before this migration count from now.
alter table app_user add column disabled_at timestamp with time zone;
update app_user set disabled_at = now() where enabled = false;

-- 2. A retired tag no longer shows anything, so it keeps nothing of its last owner.
--    From now on Pet.retire() clears it; this clears tags retired before.
--    (Their photos were already deleted when they were retired.)
update pet
   set owner_id = null, pet_name = null, species = null, breed = null, description = null,
       background = null, contact_name = null, contact_phone = null, contact_email = null,
       show_contact_name = true, show_contact_phone = true, show_contact_email = false
 where status = 'RETIRED';
delete from pet_photo where pet_code in (select code from pet where status = 'RETIRED');
