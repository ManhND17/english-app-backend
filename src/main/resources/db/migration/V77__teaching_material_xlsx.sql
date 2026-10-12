-- Teaching materials accept Excel workbooks (.xlsx).
ALTER TABLE teaching_materials DROP CONSTRAINT IF EXISTS teaching_materials_file_type_check;
ALTER TABLE teaching_materials ADD CONSTRAINT teaching_materials_file_type_check
    CHECK (file_type IN ('PDF', 'DOCX', 'PPTX', 'XLSX', 'MP4', 'MP3', 'OTHER'));
