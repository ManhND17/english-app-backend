package com.example.english_app.repository.tutor;

import java.util.Collection;
import java.util.List;

/**
 * Which chunks a search may return. The condition is applied inside the search query itself, so a chunk outside the
 * scope can never reach the prompt.
 *
 * @param courseIds course materials of these courses; {@code null} means every course (administrators)
 */
public record ChunkScope(boolean includeLibrary, boolean includeMaterials, Collection<Long> courseIds,
        Long documentId,
        Long conversationId) {

    public static ChunkScope library() {
        return new ChunkScope(true, false, List.of(), null, null);
    }

    public static ChunkScope libraryAndMaterials(Collection<Long> courseIds) {
        return new ChunkScope(true, true, courseIds, null, null);
    }

    public static ChunkScope document(long documentId) {
        return new ChunkScope(false, false, List.of(), documentId, null);
    }

    public static ChunkScope attachments(long conversationId) {
        return new ChunkScope(false, false, List.of(), null, conversationId);
    }

    /** A single document or conversation: few enough chunks to compare against all of them. */
    public boolean narrow() {
        return documentId != null || conversationId != null;
    }
}
