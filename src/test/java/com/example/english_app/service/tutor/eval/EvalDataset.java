package com.example.english_app.service.tutor.eval;

import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A versioned file of cases, with the learner fixtures they share. */
public record EvalDataset(String version, Map<String, LearnerSnapshot> learners, List<EvalCase> cases) {

    private static final ObjectMapper JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);

    public EvalDataset {
        learners = learners == null ? Map.of() : Map.copyOf(learners);
        List<EvalCase> resolved = new ArrayList<>();
        for (EvalCase evalCase : cases == null ? List.<EvalCase>of() : cases) {
            if (evalCase.learnerRef() != null) {
                LearnerSnapshot snapshot = learners.get(evalCase.learnerRef());
                if (snapshot == null) {
                    throw new IllegalArgumentException(evalCase.id() + " uses an unknown learner " + evalCase.learnerRef());
                }
                evalCase = evalCase.withLearner(snapshot);
            }
            resolved.add(evalCase);
        }
        cases = List.copyOf(resolved);
    }

    /** A typo in a field name fails here instead of silently becoming "no check". */
    public static EvalDataset load(Path file) {
        try {
            return JSON.readValue(Files.readString(file), EvalDataset.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the evaluation dataset " + file, e);
        }
    }

    public static List<EvalCase> loadAll(List<Path> files) {
        List<EvalCase> cases = new ArrayList<>();
        files.forEach(file -> cases.addAll(load(file).cases()));
        return cases;
    }
}
