-- Separation equipe et clients (05/12/2026) : espace de la session, STAFF (connexion au back-office)
-- ou CLIENT (portail). Le rafraichissement garde l'espace ; une session plus ancienne vaut CLIENT.
ALTER TABLE user_session ADD COLUMN IF NOT EXISTS space VARCHAR(10);
