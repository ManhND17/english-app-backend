package com.example.english_app.repository.tutor;

/** One embedded piece of the tutor's knowledge base (table kb_chunk). */
public record KbChunk(
        KbSourceType sourceType,
        long sourceId,
        int chunkIndex,
        long refId,
        Long documentId,
        Long courseId,
        Long conversationId,
        String title,
        Integer pageFrom,
        Integer pageTo,
        String cefr,
        String grammarCode,
        String content,
        String contentHash,
        float[] embedding) {

    public KbChunk withEmbedding(float[] vector) {
        return new KbChunk(sourceType, sourceId, chunkIndex, refId, documentId, courseId, conversationId, title,
                pageFrom, pageTo, cefr, grammarCode, content, contentHash, vector);
    }
}
