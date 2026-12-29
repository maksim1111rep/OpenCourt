ALTER TABLE sports_center
    ADD COLUMN city_id UUID NOT NULL REFERENCES city(id),
    DROP COLUMN city;
