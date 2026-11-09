ALTER TABLE day_schedule DROP CONSTRAINT unique_sports_center_id_and_day_of_week;

ALTER TABLE day_schedule ADD CONSTRAINT unique_sports_center_id_and_day_of_week
    UNIQUE(sports_center_id, day_of_week)
    DEFERRABLE INITIALLY IMMEDIATE;
