CREATE TABLE sports_center_admin (
    id BIGINT NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sports_center_id UUID NOT NULL REFERENCES sports_center(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,

    CONSTRAINT unique_sports_center_id_and_user_id
        UNIQUE (sports_center_id, user_id)
);
