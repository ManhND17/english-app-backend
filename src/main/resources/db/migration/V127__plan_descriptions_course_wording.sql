-- The app now calls classes "khóa học". replace() instead of a full SET keeps any edits admins made to the text.
UPDATE subscription_plans
SET description = replace(replace(replace(replace(description,
        'lớp học', 'khóa học'),
        'Lớp học', 'Khóa học'),
        'lớp', 'khóa học'),
        'Lớp', 'Khóa học'),
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE description LIKE '%lớp%' OR description LIKE '%Lớp%';

-- Courses only require PREMIUM or PRO_MAX (legacy BASIC courses count as PREMIUM), so Basic users cannot join any.
UPDATE subscription_plans
SET description = replace(description,
        ', và tham gia các khóa học loại Basic.',
        '. Gói Basic chưa bao gồm khóa học cùng giáo viên, cần nâng cấp lên Premium trở lên để tham gia.'),
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE name = 'BASIC' AND description LIKE '%các khóa học loại Basic%';

UPDATE subscription_plans
SET description = replace(description,
        'các khóa học loại Basic và Premium',
        'các khóa học loại Premium'),
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE name = 'PREMIUM' AND description LIKE '%các khóa học loại Basic và Premium%';
