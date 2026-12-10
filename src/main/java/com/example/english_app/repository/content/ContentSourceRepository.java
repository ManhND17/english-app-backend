package com.example.english_app.repository.content;

import com.example.english_app.entity.content.ContentSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContentSourceRepository extends JpaRepository<ContentSource, String> {

    List<ContentSource> findByIsActiveTrueOrderBySortOrderAscCodeAsc();
}
