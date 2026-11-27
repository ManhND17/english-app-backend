package com.example.english_app.service.course;

import com.example.english_app.entity.enums.FileType;
import com.example.english_app.service.tutor.port.MaterialContentPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TutorMaterialContentAdapter implements MaterialContentPort {

    private static final String SELECT = """
            SELECT id, course_id, title, file_type, teacher_id FROM teaching_materials
            WHERE course_id IS NOT NULL
            """;

    private final JdbcTemplate jdbc;
    private final TeachingMaterialService materials;

    @Override
    public Optional<MaterialInfo> find(long materialId) {
        return jdbc.query(SELECT + " AND id = ?", (row, n) -> info(row), materialId).stream().findFirst();
    }

    @Override
    public List<MaterialInfo> listReadable() {
        return jdbc.query(SELECT + " AND file_type IN ('PDF', 'DOCX', 'PPTX', 'XLSX')", (row, n) -> info(row));
    }

    @Override
    public byte[] content(long materialId) {
        return materials.contentForTutor(materialId);
    }

    private static MaterialInfo info(ResultSet row) throws SQLException {
        return new MaterialInfo(row.getLong("id"), row.getLong("course_id"), row.getString("title"),
                FileType.valueOf(row.getString("file_type")), (Long) row.getObject("teacher_id"));
    }
}
