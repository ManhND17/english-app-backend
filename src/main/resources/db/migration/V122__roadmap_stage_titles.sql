-- Stored roadmaps named their stages "Tuần N: <topic>" with a generic description. The stage number is already
-- weekNumber, so the title keeps only the topic and the description names the skills the stage really holds.
-- Wording must match RoadmapMilestoneText.

CREATE FUNCTION public.tmp_stage_join(parts text[]) RETURNS text
    LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
    n integer := coalesce(array_length(parts, 1), 0);
BEGIN
    IF n = 1 THEN
        RETURN parts[1];
    END IF;
    RETURN array_to_string(parts[1:n - 1], ', ') || ' và ' || parts[n];
END
$$;

CREATE FUNCTION public.tmp_stage_upgrade(stage jsonb) RETURNS jsonb
    LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
    topic text;
    types text[];
    topic_skills text[] := '{}';
    support_skills text[] := '{}';
    description text;
BEGIN
    IF jsonb_typeof(stage) <> 'object' OR stage->>'title' IS NULL THEN
        RETURN stage;
    END IF;

    -- Pronunciation-only stage was named after an unrelated topic.
    IF stage->>'description' = 'Xây dựng nền tảng phát âm tiếng Anh' THEN
        RETURN jsonb_set(stage, '{title}', to_jsonb('Nền tảng phát âm'::text));
    END IF;

    topic := trim(regexp_replace(stage->>'title', '^\s*Tuần\s*\d+\s*[:·–-]\s*', '', 'i'));
    stage := jsonb_set(stage, '{title}', to_jsonb(topic));

    IF stage->>'description' NOT LIKE 'Hoàn thiện từ vựng và kỹ năng liên quan đến chủ đề %' THEN
        RETURN stage;
    END IF;

    SELECT coalesce(array_agg(DISTINCT module->>'type'), '{}')
    INTO types
    FROM jsonb_array_elements(
            CASE WHEN jsonb_typeof(stage->'modules') = 'array' THEN stage->'modules' ELSE '[]'::jsonb END) AS module;

    IF 'VOCABULARY' = ANY (types) THEN topic_skills := array_append(topic_skills, 'từ vựng'::text); END IF;
    IF 'LISTENING' = ANY (types) THEN topic_skills := array_append(topic_skills, 'nghe hiểu'::text); END IF;
    IF 'READING' = ANY (types) THEN topic_skills := array_append(topic_skills, 'đọc hiểu'::text); END IF;
    IF 'SPEAKING' = ANY (types) THEN topic_skills := array_append(topic_skills, 'giao tiếp'::text); END IF;
    IF 'GRAMMAR' = ANY (types) THEN support_skills := array_append(support_skills, 'ngữ pháp'::text); END IF;
    IF 'IPA_PRONUNCIATION' = ANY (types) THEN support_skills := array_append(support_skills, 'phát âm'::text); END IF;

    IF cardinality(topic_skills) = 0 AND cardinality(support_skills) = 0 THEN
        description := 'Học và luyện tập chủ đề ' || topic || '.';
    ELSIF cardinality(topic_skills) = 0 THEN
        description := 'Củng cố ' || public.tmp_stage_join(support_skills) || ' làm nền tảng cho các chặng tiếp theo.';
    ELSE
        description := 'Thành thạo ' || public.tmp_stage_join(topic_skills) || ' trong chủ đề ' || topic || '.';
        IF cardinality(support_skills) > 0 THEN
            description := description || ' Củng cố thêm ' || public.tmp_stage_join(support_skills) || '.';
        END IF;
    END IF;

    RETURN jsonb_set(stage, '{description}', to_jsonb(description));
END
$$;

-- An empty milestones array must be skipped: jsonb_agg over no rows is NULL and would null the whole roadmap.
UPDATE public.student_onboarding
SET roadmap_json = jsonb_set(
        roadmap_json,
        '{milestones}',
        (SELECT jsonb_agg(public.tmp_stage_upgrade(stage) ORDER BY position)
         FROM jsonb_array_elements(roadmap_json->'milestones') WITH ORDINALITY AS stages(stage, position)))
WHERE jsonb_typeof(roadmap_json->'milestones') = 'array'
  AND jsonb_array_length(roadmap_json->'milestones') > 0;

UPDATE public.roadmap_versions
SET roadmap_json = jsonb_set(
        roadmap_json,
        '{milestones}',
        (SELECT jsonb_agg(public.tmp_stage_upgrade(stage) ORDER BY position)
         FROM jsonb_array_elements(roadmap_json->'milestones') WITH ORDINALITY AS stages(stage, position)))
WHERE jsonb_typeof(roadmap_json->'milestones') = 'array'
  AND jsonb_array_length(roadmap_json->'milestones') > 0;

DROP FUNCTION public.tmp_stage_upgrade(jsonb);
DROP FUNCTION public.tmp_stage_join(text[]);
