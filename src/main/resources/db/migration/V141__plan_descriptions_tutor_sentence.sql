-- The AI tutor's daily questions are a limit of each plan (subscription_plans.tutor_daily_limit), but the plan
-- descriptions never mentioned it. The number is a variable, filled in from the plan's own limit when the
-- description is shown, so it follows the limit if an admin changes it. Appending instead of rewriting keeps the
-- text admins already edited; a description that already mentions the tutor is left alone.
UPDATE subscription_plans
SET description = rtrim(description)
        || CASE WHEN rtrim(description) ~ '[.!?]$' THEN '' ELSE '.' END
        || ' Bạn có thể hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.',
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE description IS NOT NULL
  AND btrim(description) <> ''
  AND description NOT LIKE '%gia sư AI%';
