ALTER TABLE sports_center
    ADD COLUMN owner_id BIGINT REFERENCES app_users(id);
