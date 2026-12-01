ALTER TABLE user_addresses
    ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;

ALTER TABLE user_addresses
    DROP CONSTRAINT IF EXISTS ck_user_addresses_latitude_range,
    DROP CONSTRAINT IF EXISTS ck_user_addresses_longitude_range;

ALTER TABLE user_addresses
    ADD CONSTRAINT ck_user_addresses_latitude_range
        CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90),
    ADD CONSTRAINT ck_user_addresses_longitude_range
        CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180);
