ALTER TABLE app_users
    ADD CONSTRAINT username_characters_check
        CHECK (username COLLATE "C" ~ '^[!-~]+$');
