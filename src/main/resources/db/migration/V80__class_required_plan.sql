-- Lowest subscription plan a student needs to be enrolled in a class (BASIC < PREMIUM < PRO_MAX).
-- Existing classes stay open to everyone.
ALTER TABLE classes
    ADD COLUMN required_plan VARCHAR(20) NOT NULL DEFAULT 'BASIC';

ALTER TABLE classes
    ADD CONSTRAINT chk_classes_required_plan CHECK (required_plan IN ('BASIC', 'PREMIUM', 'PRO_MAX'));
