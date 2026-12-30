-- The public map asks for a flat latitude and longitude box. The existing index is on geography, whose
-- box edges are curves on the globe, so it gives wrong edges for wide boxes.
CREATE INDEX ix_issue_location_flat ON civic_issue USING gist ((location::geometry));
