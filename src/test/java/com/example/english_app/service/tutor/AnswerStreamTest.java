package com.example.english_app.service.tutor;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AnswerStreamTest {

    private static final TutorEvents.Target TARGET = new TutorEvents.Target(5, 40, 99);

    private final TutorEvents events = mock(TutorEvents.class);
    private final TutorMessageWriter writer = mock(TutorMessageWriter.class);

    @Test
    void textIsSentInNumberedBatchesWithoutActionMarkup() {
        AnswerStream stream = new AnswerStream(TARGET, System.nanoTime(), events, writer, id -> false,
                Duration.ofHours(1), 10, Duration.ofHours(1));

        stream.accept("Present ");
        stream.accept("perfect [1].");
        stream.accept("\n<action type=\"OPEN_GRAMMAR\" id=\"12\">Xem</action>");
        stream.flush();

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Integer> seq = ArgumentCaptor.forClass(Integer.class);
        verify(events, times(1)).delta(eq(TARGET), seq.capture(), text.capture());
        assertThat(text.getAllValues()).containsExactly("Present perfect [1].");
        assertThat(seq.getAllValues()).containsExactly(1);
        assertThat(stream.visible()).isEqualTo("Present perfect [1].");
    }

    @Test
    void aCancelRequestStopsTheAnswer() {
        AnswerStream stream = new AnswerStream(TARGET, System.nanoTime(), events, writer, id -> true,
                Duration.ofHours(1), 1000, Duration.ofHours(1));

        boolean keepGoing = true;
        long until = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        while (keepGoing && System.nanoTime() < until) {
            keepGoing = stream.accept("x");
        }

        assertThat(keepGoing).isFalse();
    }
}
