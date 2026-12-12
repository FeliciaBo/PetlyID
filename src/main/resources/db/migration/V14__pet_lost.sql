-- Named V14 because V11 to V13 are kept free for other changes waiting to be merged
-- (user public id, data retention, contact address).
-- When the owner reports the pet as lost. Null means it is not reported lost.
-- The public tag page then shows a clear "reported lost" banner.
alter table pet add column lost_since timestamp with time zone;
