-- Securite, lot S4a (05/12/2026) : detection d'attaque et blocage des adresses IP.
--
-- security_ip_block : liste noire. Une adresse IP ou une plage (CIDR), bloquee automatiquement
-- (AUTO, score d'attaque) ou a la main (MANUAL), jusqu'a expires_at (vide : jusqu'a levee). Une
-- ligne levee (lifted_at) ne bloque plus et reste comme historique ; offense_rank donne la duree
-- croissante des recidives.
--
-- security_ip_allow : liste blanche. Jamais bloquee automatiquement, evenements toujours traces.
CREATE TABLE IF NOT EXISTS security_ip_block
(
    id            BIGINT PRIMARY KEY,
    address       VARCHAR(64)  NOT NULL,
    source        VARCHAR(10)  NOT NULL,
    reason        VARCHAR(500),
    score         INTEGER,
    offense_rank  INTEGER      NOT NULL DEFAULT 1,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by    VARCHAR(250),
    expires_at    TIMESTAMPTZ,
    lifted_at     TIMESTAMPTZ,
    lifted_by     VARCHAR(250),
    lift_reason   VARCHAR(500),
    hit_count     BIGINT       NOT NULL DEFAULT 0,
    last_hit_at   TIMESTAMPTZ,
    CONSTRAINT ck_security_ip_block_source CHECK (source IN ('AUTO', 'MANUAL'))
);
CREATE INDEX IF NOT EXISTS ix_security_ip_block_address ON security_ip_block (address, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_security_ip_block_active ON security_ip_block (lifted_at, expires_at);

CREATE TABLE IF NOT EXISTS security_ip_allow
(
    id          BIGINT PRIMARY KEY,
    address     VARCHAR(64)  NOT NULL,
    label       VARCHAR(250),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  VARCHAR(250)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_security_ip_allow_address ON security_ip_allow (address);

-- Droits : consulter la securite des adresses IP, bloquer et lever, gerer la liste blanche.
WITH new_permission (name, display_name, module, action) AS (
    VALUES ('SECURITY_READ', 'Consulter les adresses IP suspectes et bloquees', 'SECURITY', 'READ'),
           ('SECURITY_MANAGE', 'Bloquer ou debloquer une adresse IP, gerer la liste blanche', 'SECURITY', 'MANAGE')
), numbered AS (
    SELECT n.*, ROW_NUMBER() OVER (ORDER BY n.name) AS rank
    FROM new_permission n
    WHERE NOT EXISTS (SELECT 1 FROM permission p WHERE p.name = n.name)
)
INSERT INTO permission (id, name, display_name, module, action, is_system_permission, is_active)
SELECT COALESCE((SELECT MAX(id) FROM permission), 0) + rank, name, display_name, module, action, TRUE, TRUE
FROM numbered;

WITH grants (role_name, permission_name) AS (
    VALUES ('SUPER_ADMIN', 'SECURITY_READ'), ('SUPER_ADMIN', 'SECURITY_MANAGE'),
           ('ADMIN', 'SECURITY_READ'), ('ADMIN', 'SECURITY_MANAGE')
)
INSERT INTO role_permission (role_id, permission_id, created_by, is_active)
SELECT r.id, p.id, 'SYSTEM', TRUE
FROM grants g
JOIN role r ON r.name = g.role_name
JOIN permission p ON p.name = g.permission_name
WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
