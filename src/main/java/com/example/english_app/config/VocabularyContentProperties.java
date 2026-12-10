package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/** Limits of the vocabulary bulk import and the rules of the review that publishes imported words. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "vocabulary")
public class VocabularyContentProperties {

    private Import importing = new Import();
    private Review review = new Review();

    @Getter
    @Setter
    public static class Import {
        private DataSize maxFileSize = DataSize.ofMegabytes(10);
        private int maxRows = 5000;
        /** Pause between two words so a large batch stays under the Azure TTS request rate. */
        private Duration delayBetweenWords = Duration.ofMillis(200);
    }

    @Getter
    @Setter
    public static class Review {
        /** Maker-checker: whoever wrote or last edited a word cannot approve it. */
        private boolean requireDistinctApprover = true;
        /** Share of an import batch that must be reviewed one by one before bulk approval is allowed. */
        private int bulkSamplePercent = 5;
        private int bulkSampleMin = 20;
        /** When true, words carrying quality flags can also be bulk-approved; the flags stay on the record. */
        private boolean bulkApproveFlagged = false;
    }
}
