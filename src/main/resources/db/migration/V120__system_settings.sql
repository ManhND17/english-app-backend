-- Admin-tunable values of game formulas (XP, daily goals). A group with no row uses the defaults in code, so the
-- table holds only what an admin changed and a reset is a delete.
CREATE TABLE system_settings (
    setting_group VARCHAR(50) PRIMARY KEY,
    value         JSONB       NOT NULL,
    version       INTEGER     NOT NULL DEFAULT 1,
    updated_by    BIGINT      REFERENCES users (id) ON DELETE SET NULL,
    updated_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- old_value/new_value are the effective values (defaults when the group was never customized) so a reset reads like any change.
CREATE TABLE system_setting_audits (
    id            BIGSERIAL PRIMARY KEY,
    setting_group VARCHAR(50) NOT NULL,
    action        VARCHAR(10) NOT NULL,
    old_value     JSONB       NOT NULL,
    new_value     JSONB       NOT NULL,
    changed_by    BIGINT      REFERENCES users (id) ON DELETE SET NULL,
    changed_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_system_setting_audits_group_changed_at ON system_setting_audits (setting_group, changed_at DESC);
CREATE INDEX idx_system_setting_audits_changed_at ON system_setting_audits (changed_at DESC);
CREATE INDEX idx_system_setting_audits_changed_by ON system_setting_audits (changed_by) WHERE changed_by IS NOT NULL;
CREATE INDEX idx_system_settings_updated_by ON system_settings (updated_by) WHERE updated_by IS NOT NULL;
