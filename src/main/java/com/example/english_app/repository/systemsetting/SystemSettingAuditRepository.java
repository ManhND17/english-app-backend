package com.example.english_app.repository.systemsetting;

import com.example.english_app.entity.systemsetting.SystemSettingAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemSettingAuditRepository extends JpaRepository<SystemSettingAudit, Long> {

    Page<SystemSettingAudit> findBySettingGroup(String settingGroup, Pageable pageable);
}
