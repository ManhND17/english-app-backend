package com.example.english_app.repository.tutor;

import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.entity.enums.TutorPageUnit;

public record RetrievedChunk(
        long id,
        KbSourceType sourceType,
        long sourceId,
        long refId,
        Long documentId,
        Long courseId,
        String title,
        Integer pageFrom,
        Integer pageTo,
        String cefr,
        String grammarCode,
        String content,
        TutorFileType fileType,
        double score) {

    public RetrievedChunk withScore(double newScore) {
        return new RetrievedChunk(id, sourceType, sourceId, refId, documentId, courseId, title, pageFrom, pageTo, cefr,
                grammarCode, content, fileType, newScore);
    }

    public TutorPageUnit unit() {
        return TutorPageUnit.of(fileType);
    }
}
