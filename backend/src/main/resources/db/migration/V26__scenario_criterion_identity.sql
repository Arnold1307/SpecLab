-- Welle 7: Stabile Identität und Kriterien-Nummern für Akzeptanzkriterien

ALTER TABLE scenario ADD COLUMN scenario_key uuid DEFAULT gen_random_uuid();
UPDATE scenario SET scenario_key = gen_random_uuid() WHERE scenario_key IS NULL;
ALTER TABLE scenario ALTER COLUMN scenario_key SET NOT NULL;

ALTER TABLE scenario ADD COLUMN criterion_number int;
