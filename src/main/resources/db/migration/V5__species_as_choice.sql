-- Species becomes a fixed choice (dropdown): DOG, CAT, RABBIT, HORSE or OTHER.
-- Existing free text is mapped, in English or Swedish. Anything else becomes OTHER,
-- and its text is moved to breed (when breed is empty) so nothing the owner typed is lost.

update pet set breed = trim(species)
 where species is not null and trim(species) <> ''
   and lower(trim(species)) not in ('dog', 'dogs', 'hund', 'hundar', 'valp',
                                    'cat', 'cats', 'katt', 'katter', 'kitten', 'kattunge',
                                    'rabbit', 'rabbits', 'bunny', 'kanin', 'kaniner',
                                    'horse', 'horses', 'pony', 'häst', 'hästar', 'ponny')
   and (breed is null or trim(breed) = '');

update pet set species = case
    when species is null or trim(species) = '' then null
    when lower(trim(species)) in ('dog', 'dogs', 'hund', 'hundar', 'valp') then 'DOG'
    when lower(trim(species)) in ('cat', 'cats', 'katt', 'katter', 'kitten', 'kattunge') then 'CAT'
    when lower(trim(species)) in ('rabbit', 'rabbits', 'bunny', 'kanin', 'kaniner') then 'RABBIT'
    when lower(trim(species)) in ('horse', 'horses', 'pony', 'häst', 'hästar', 'ponny') then 'HORSE'
    else 'OTHER'
end;

alter table pet alter column species type varchar(20);
alter table pet add constraint pet_species_check
    check (species in ('DOG', 'CAT', 'RABBIT', 'HORSE', 'OTHER'));
