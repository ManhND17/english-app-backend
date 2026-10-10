-- Plan descriptions shown on the app mention the learner-created scenario limits (V72).
-- Only the seeded texts are replaced, so descriptions edited by an admin are kept.
UPDATE subscription_plans
SET description = 'Gói mặc định: 5 lượt dùng AI mỗi ngày, tự tạo tối đa 3 kịch bản luyện nói, 10 lượt nói mỗi phiên.'
WHERE name = 'BASIC' AND description = 'Gói mặc định, giới hạn 5 lượt dùng AI mỗi ngày.';

UPDATE subscription_plans
SET description = 'Gói cao cấp trong 1 tháng: không giới hạn lượt dùng AI, tự tạo tối đa 20 kịch bản luyện nói, 20 lượt nói mỗi phiên.'
WHERE name = 'PREMIUM' AND description = 'Gói cao cấp, không giới hạn dùng AI trong 1 tháng.';
