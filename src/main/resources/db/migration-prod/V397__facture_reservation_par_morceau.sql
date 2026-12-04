-- Facture d'une reservation morceau par morceau (04/12/2026).
--
-- invoice_lines_json : lignes de facture d'un element facturable, une par morceau du prix (heures,
-- forfaits, creneaux), en JSON. Vide : une seule ligne au montant de l'element, comme avant.
ALTER TABLE billable_item ADD COLUMN IF NOT EXISTS invoice_lines_json TEXT;
