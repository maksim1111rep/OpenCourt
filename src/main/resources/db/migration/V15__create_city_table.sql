CREATE TABLE city (
    id UUID PRIMARY KEY,
    name VARCHAR(256) NOT NULL,
    region VARCHAR(256) NOT NULL,
    population INTEGER NOT NULL,

    CONSTRAINT city_name_format
        CHECK (name ~ '^.*\S.*$'),
    CONSTRAINT city_region_format
        CHECK (region ~ '^.*\S.*$'),
    CONSTRAINT city_population_positive
        CHECK (population > 0)
);
