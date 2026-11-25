package com.example.english_app.service.tutor.port;

import com.example.english_app.entity.enums.FileType;
import java.util.List;
import java.util.Optional;

/** Course materials as the tutor reads them, without the viewer checks of the material endpoints. */
public interface MaterialContentPort {

    record MaterialInfo(long materialId, long courseId, String title, FileType fileType, Long uploaderId) {
    }

    /** Empty when the material no longer exists or belongs to no course. */
    Optional<MaterialInfo> find(long materialId);

    /** Materials attached to a course with a type the tutor can read. */
    List<MaterialInfo> listReadable();

    byte[] content(long materialId);
}
