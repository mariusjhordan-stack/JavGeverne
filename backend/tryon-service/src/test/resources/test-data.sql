-- Out of order on purpose: the API must sort by product id as text (0f... before a1...).
INSERT INTO watch_designs (product_id, traits, updated_at) VALUES
('a1b2c3d4-0002-4000-8000-000000000002', '{"bezel":"tachymeter","markers":"baton","subdials":[3,6,9],"subRing":"#0b0c0f","pushers":true,"accent":"#b3202c"}', CURRENT_TIMESTAMP),
('a1b2c3d4-0001-4000-8000-000000000001', '{"glb":"/models/submariner.glb"}', CURRENT_TIMESTAMP),
('0f000000-0000-4000-8000-000000000000', '{"shape":"rect","width":0.74,"seconds":false}', CURRENT_TIMESTAMP);
