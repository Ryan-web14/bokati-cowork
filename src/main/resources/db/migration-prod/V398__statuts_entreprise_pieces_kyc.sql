-- Statuts d'une entreprise demandes au KYC (04/12/2026).
--
-- Les types BUSINESS_STATUTES et CUSTOMER_COMPANY_STATUTES etaient classes LEGAL alors que les
-- exigences KYC des entreprises les demandent : leur depot au KYC ne creait pas de piece et repondait
-- 404 « Piece KYC introuvable apres le depot ». Ils passent dans la categorie KYC, comme les autres
-- pieces du dossier (RCCM, NIU). Les documents deja deposes gardent leur categorie.
UPDATE document_type
SET category = 'KYC'
WHERE code IN ('BUSINESS_STATUTES', 'CUSTOMER_COMPANY_STATUTES')
  AND category = 'LEGAL';
