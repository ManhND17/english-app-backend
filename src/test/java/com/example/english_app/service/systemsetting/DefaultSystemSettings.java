package com.example.english_app.service.systemsetting;

import com.example.english_app.service.systemsetting.config.SettingValue;
import org.mockito.Mockito;

/** A {@link SystemSettingService} stand-in for tests of the consumers: every group is at its default unless overridden. */
public final class DefaultSystemSettings {

    private DefaultSystemSettings() {
    }

    public static SystemSettingService defaults() {
        SystemSettingService settings = Mockito.mock(SystemSettingService.class);
        stubDefaults(settings);
        return settings;
    }

    public static SystemSettingService with(SettingValue override) {
        SystemSettingService settings = defaults();
        stub(settings, override.getClass(), override);
        return settings;
    }

    /** For a {@code @Mock} created by the test framework; lenient so tests that never read a group do not fail. */
    public static void stubDefaults(SystemSettingService settings) {
        for (SettingGroup group : SettingGroup.values()) {
            stub(settings, group.type(), group.defaultValue());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void stub(SystemSettingService settings, Class<?> type, SettingValue value) {
        Mockito.lenient().doReturn(value).when(settings).get((Class) type);
    }
}
