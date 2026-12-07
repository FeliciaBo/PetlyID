-- One photo per tag, shown on the public tag page. Stored in the database (not on disk)
-- because Render clears the disk on every deploy. The app always saves a re-encoded,
-- shrunk JPEG (about 80 KB) with no EXIF data, so the original upload is never kept.

create table pet_photo (
    pet_code    varchar(32) primary key references pet (code),
    content     bytea       not null,
    uploaded_at timestamp with time zone not null
);
