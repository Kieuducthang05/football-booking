ALTER TABLE stadiums
    ALTER COLUMN district DROP NOT NULL,
    DROP CONSTRAINT ck_stadiums_district;
