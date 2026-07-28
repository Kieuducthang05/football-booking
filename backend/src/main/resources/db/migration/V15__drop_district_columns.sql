DROP INDEX IF EXISTS idx_stadiums_city_district_status;

ALTER TABLE stadiums
    DROP CONSTRAINT IF EXISTS ck_stadiums_district,
    DROP COLUMN IF EXISTS district;

CREATE INDEX IF NOT EXISTS idx_stadiums_city_status ON stadiums (city, status);

ALTER TABLE owner_requests
    DROP COLUMN IF EXISTS district;
