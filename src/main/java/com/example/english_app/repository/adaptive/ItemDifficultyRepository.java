package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.ItemDifficulty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ItemDifficultyRepository extends JpaRepository<ItemDifficulty, Long> {
}
