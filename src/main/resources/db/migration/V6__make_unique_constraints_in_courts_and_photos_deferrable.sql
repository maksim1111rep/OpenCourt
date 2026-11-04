ALTER TABLE courts DROP CONSTRAINT unique_sports_center_id_and_court_position;
ALTER TABLE photos DROP CONSTRAINT unique_court_id_and_position;

ALTER TABLE courts ADD CONSTRAINT unique_sports_center_id_and_court_position
    UNIQUE(sports_center_id, position)
    DEFERRABLE INITIALLY IMMEDIATE;
ALTER TABLE photos ADD CONSTRAINT unique_court_id_and_position
    UNIQUE(court_id, position)
    DEFERRABLE INITIALLY IMMEDIATE;
