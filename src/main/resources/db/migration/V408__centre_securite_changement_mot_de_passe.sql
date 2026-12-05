-- Centre de securite (05/12/2026) : mot de passe defini par un administrateur pour un membre de
-- l'equipe ; le titulaire doit le changer a sa connexion suivante avant toute autre action.
ALTER TABLE users ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
