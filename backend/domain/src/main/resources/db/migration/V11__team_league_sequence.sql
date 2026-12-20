-- Existing seasons retain points ordering until their next standings sync.
ALTER TABLE teams ADD COLUMN league_sequence INTEGER;
