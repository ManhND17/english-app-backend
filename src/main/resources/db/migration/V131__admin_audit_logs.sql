-- Who did what in the admin console. No personal data is copied here: a user target is shown through its id, so a
-- deleted account leaves no name behind. target_label only holds names of non-personal things (course, plan).
CREATE TABLE IF NOT EXISTS admin_audit_logs (
    id           BIGSERIAL PRIMARY KEY,
    actor_id     BIGINT REFERENCES users (id) ON DELETE SET NULL,
    action       VARCHAR(40)  NOT NULL,
    target_type  VARCHAR(30)  NOT NULL,
    target_id    BIGINT,
    target_label VARCHAR(200),
    detail       VARCHAR(500),
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created ON admin_audit_logs (created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_actor ON admin_audit_logs (actor_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_target ON admin_audit_logs (target_type, target_id);
