-- SHL support. Every table is season scoped, so SHL rows use their own season key
-- ("SHL-20262027") instead of a league column on each table; see League.java.

-- Room for the prefixed key; the other season_id columns are already VARCHAR(255).
ALTER TABLE players ALTER COLUMN season_id TYPE VARCHAR(16);

-- One active season per league instead of one overall.
ALTER TABLE current_season ADD COLUMN league VARCHAR(8) NOT NULL DEFAULT 'NHL';

-- An SHL win is worth 3 points in regulation but 2 after overtime or a shootout,
-- so the team game log has to tell the two apart. Filled by the next sync.
ALTER TABLE team_games ADD COLUMN overtime BOOLEAN;
