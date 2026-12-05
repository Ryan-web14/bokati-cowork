-- Securite, lot S0-ter (05/12/2026) : rien de lisible en clair.
--
-- Codes a usage unique : la colonne token garde desormais une empreinte (HMAC), plus le code. Les
-- codes encore en clair sont invalides et effaces (ils duraient 15 minutes) ; attempts compte les
-- essais faux, cinq au plus par code.
ALTER TABLE one_time_token ADD COLUMN IF NOT EXISTS attempts INTEGER NOT NULL DEFAULT 0;
UPDATE one_time_token SET is_used = TRUE, token = md5(coalesce(token, '') || id::text);

-- Courriels deja envoyes portant un code, un lien de reinitialisation, de deverrouillage ou de
-- creation de compte : leur texte est efface. Les autres seront chiffres par l'application.
UPDATE email_delivery_log
SET body_content = NULL
WHERE body_content IS NOT NULL
  AND (subject ILIKE '%code%'
    OR subject ILIKE '%initialisation%'
    OR subject ILIKE '%mot de passe%'
    OR subject ILIKE '%password%'
    OR subject ILIKE '%verrouill%'
    OR subject ILIKE '%super-administrateur%'
    OR body_content ILIKE '%password-reset%'
    OR body_content ILIKE '%super-admin-setup%');

-- Affichage controle d'un code au support : code chiffre (AES-256-GCM, cle de l'application),
-- jamais en clair ; droit dedie, motif obligatoire, trace.
ALTER TABLE one_time_token ADD COLUMN IF NOT EXISTS code_encrypted TEXT;

WITH new_permission (name, display_name, module, action) AS (
    VALUES ('SECURITY_REVEAL_CODE', 'Afficher un code a usage unique encore valable (motif obligatoire, trace)', 'SECURITY', 'REVEAL_CODE')
), numbered AS (
    SELECT n.*, ROW_NUMBER() OVER (ORDER BY n.name) AS rank
    FROM new_permission n
    WHERE NOT EXISTS (SELECT 1 FROM permission p WHERE p.name = n.name)
)
INSERT INTO permission (id, name, display_name, module, action, is_system_permission, is_active)
SELECT COALESCE((SELECT MAX(id) FROM permission), 0) + rank, name, display_name, module, action, TRUE, TRUE
FROM numbered;

WITH grants (role_name, permission_name) AS (
    VALUES ('SUPER_ADMIN', 'SECURITY_REVEAL_CODE'), ('ADMIN', 'SECURITY_REVEAL_CODE')
)
INSERT INTO role_permission (role_id, permission_id, created_by, is_active)
SELECT r.id, p.id, 'SYSTEM', TRUE
FROM grants g
JOIN role r ON r.name = g.role_name
JOIN permission p ON p.name = g.permission_name
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
