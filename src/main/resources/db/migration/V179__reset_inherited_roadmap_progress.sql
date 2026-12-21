-- A roadmap now counts words, phonemes and scenarios only from the moment it was made. Progress rows of a current,
-- unfinished roadmap that follows an earlier one were filled from the earlier roadmap's practice and only ever grow,
-- so they are removed here and rebuilt from the new rule on the next progress update.
DELETE FROM roadmap_module_progress p
USING student_onboarding o, roadmap_versions v
WHERE o.student_id = p.student_id
  AND p.roadmap_version = o.roadmap_generation_version
  AND v.student_id = p.student_id
  AND v.version = p.roadmap_version
  AND p.module_type IN ('VOCABULARY', 'SPEAKING', 'IPA_PRONUNCIATION')
  AND EXISTS (SELECT 1 FROM roadmap_versions earlier
              WHERE earlier.student_id = p.student_id AND earlier.version < p.roadmap_version)
  AND NOT EXISTS (SELECT 1 FROM learning_events e
                  WHERE e.student_id = p.student_id
                    AND e.event_type = 'ROADMAP_COMPLETED'
                    AND e.source_reference = p.student_id || ':' || p.roadmap_version || ':ALL');
