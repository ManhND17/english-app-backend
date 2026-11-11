package com.example.english_app.service.systemsetting;

/** Runs inside the transaction that saves or resets a group, before anything is written. */
public interface SettingChangeHook {

    void beforeChange(SettingGroup group);
}
