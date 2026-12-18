ALTER TABLE app_users
DROP COLUMN role;

CREATE TABLE app_users_role (
    id BIGINT NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL,

    CONSTRAINT unique_user_id_and_role
    UNIQUE (user_id, role)
);