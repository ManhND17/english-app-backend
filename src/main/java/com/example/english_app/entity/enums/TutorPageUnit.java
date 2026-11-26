package com.example.english_app.entity.enums;

/** What a "page" of a document is, by file type: DOCX and TXT have no pages, so they are split into sections. */
public enum TutorPageUnit {
    PAGE("trang"),
    SLIDE("slide"),
    SHEET("sheet"),
    SECTION("đoạn");

    private final String word;

    TutorPageUnit(String word) {
        this.word = word;
    }

    /** The Vietnamese word used in prompts and answers. */
    public String word() {
        return word;
    }

    public static TutorPageUnit of(TutorFileType type) {
        if (type == null) {
            return PAGE;
        }
        return switch (type) {
            case PPTX -> SLIDE;
            case XLSX -> SHEET;
            case DOCX, TXT -> SECTION;
            case PDF -> PAGE;
        };
    }
}
