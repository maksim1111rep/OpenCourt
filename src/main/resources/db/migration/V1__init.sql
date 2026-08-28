CREATE TABLE sports_center (
    id UUID PRIMARY KEY NOT NULL,
    name VARCHAR(256) NOT NULL
        CONSTRAINT name_format
        CHECK ( name ~ '^.*\S.*$' ),
    city VARCHAR(32) NOT NULL
        CONSTRAINT city_format
        CHECK ( city ~ '^.*\S.*$' ),
    address VARCHAR(256) NOT NULL
        CONSTRAINT address_format
        CHECK ( address ~ '^.*\S.*$' ),
    phone VARCHAR(12) NOT NULL
        CONSTRAINT phone_format
        CHECK ( phone ~ '^\+7\d{10}$' )
);

CREATE TABLE day_schedule (
    id UUID PRIMARY KEY NOT NULL,
    sports_center_id UUID NOT NULL REFERENCES sports_center(id) ON DELETE CASCADE,
    day_of_week VARCHAR(9) NOT NULL
        CONSTRAINT check_valid_day_of_week
        CHECK (day_of_week IN (
            'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    day_type VARCHAR(13) NOT NULL
        CONSTRAINT check_valid_day_type
        CHECK (day_type IN (
            'DAY_OFF', 'WORK_DAY', 'OPEN_24_HOURS')),
    CONSTRAINT unique_sports_center_id_and_day_of_week
    UNIQUE (sports_center_id, day_of_week)
);

CREATE TABLE time_ranges (
    id UUID PRIMARY KEY NOT NULL,
    work_day_id UUID NOT NULL REFERENCES day_schedule(id) ON DELETE CASCADE,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    CONSTRAINT check_valid_range
    CHECK (start_time < end_time)
);

CREATE TABLE courts (
    id UUID PRIMARY KEY NOT NULL,
    sports_center_id UUID NOT NULL REFERENCES sports_center(id) ON DELETE CASCADE,
    name VARCHAR(256) NOT NULL
        CONSTRAINT name_format
        CHECK ( name ~ '^.*\S.*$' ),
    position SMALLINT NOT NULL
        CONSTRAINT check_valid_court_position
        CHECK (position BETWEEN 1 AND 20),
    court_type VARCHAR(15)
        CONSTRAINT check_valid_type
        CHECK (court_type IN ('OUTDOOR', 'INDOOR', 'COVERED_OUTDOOR')),
    court_configuration VARCHAR(9)
        CONSTRAINT check_valid_configuration
        CHECK (court_configuration IN ('ONE_HOOP', 'TWO_HOOPS')),
    court_material VARCHAR(9)
        CONSTRAINT check_valid_material
        CHECK (court_material IN ('WOOD', 'SYNTHETIC', 'RUBBER', 'ASPHALT', 'CONCRETE', 'OTHER')),
    court_lighting BOOLEAN,
    court_hoop_height_cm SMALLINT
        CONSTRAINT check_valid_hoop_height
        CHECK (court_hoop_height_cm BETWEEN 100 AND 500),
    court_marking VARCHAR(15)
        CONSTRAINT check_valid_marking
        CHECK (court_marking IN ('BASKETBALL_ONLY', 'MULTI_SPORT', 'PARTIAL', 'NONE')),
    CONSTRAINT unique_sports_center_id_and_court_position
    UNIQUE (sports_center_id, position)
);

CREATE TABLE photos (
    id UUID PRIMARY KEY NOT NULL,
    court_id UUID NOT NULL REFERENCES courts(id) ON DELETE CASCADE,
    name VARCHAR(256) NOT NULL UNIQUE,
    mime_type VARCHAR(32) NOT NULL,
    size_bytes BIGINT NOT NULL
        CONSTRAINT check_valid_size_bytes
        CHECK ( size_bytes > 0),
    position SMALLINT NOT NULL
        CONSTRAINT check_valid_position
        CHECK ( position BETWEEN 1 AND 9 ),
    CONSTRAINT unique_court_id_and_position
    UNIQUE (court_id, position)
);

CREATE INDEX idx_time_ranges_work_day_id ON time_ranges(work_day_id);
