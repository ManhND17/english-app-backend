package com.example.english_app.repository.tutor;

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
        double score) {

    public RetrievedChunk withScore(double newScore) {
        return new RetrievedChunk(id, sourceType, sourceId, refId, documentId, courseId, title, pageFrom, pageTo, cefr,
                grammarCode, content, newScore);
    }
}
