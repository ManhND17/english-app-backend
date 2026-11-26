package com.example.english_app.service.tutor.eval;

import java.util.ArrayList;
import java.util.List;

/**
 * What a person wrote in the grading sheet. Columns {@code correct}, {@code faithful} and {@code cefr_ok} hold 1, 0 or
 * nothing (not graded); the sheet may have been reordered or have extra columns, so they are found by name.
 */
final class EvalGrades {

    record Grade(String caseId, EvalVariant variant, Boolean correct, Boolean faithful, Boolean cefrOk) {
    }

    private EvalGrades() {
    }

    static List<Grade> parse(String csv) {
        List<List<String>> rows = EvalCsv.parse(csv);
        if (rows.isEmpty()) {
            return List.of();
        }
        List<String> header = rows.get(0).stream().map(name -> name.strip().toLowerCase()).toList();
        int id = column(header, "case_id");
        int variant = column(header, "variant");
        int correct = column(header, "correct");
        int faithful = column(header, "faithful");
        int cefr = column(header, "cefr_ok");
        List<Grade> grades = new ArrayList<>();
        for (List<String> row : rows.subList(1, rows.size())) {
            if (row.size() <= Math.max(Math.max(id, variant), Math.max(correct, Math.max(faithful, cefr)))) {
                continue;
            }
            grades.add(new Grade(row.get(id).strip(), EvalVariant.valueOf(row.get(variant).strip()),
                    flag(row.get(correct)), flag(row.get(faithful)), flag(row.get(cefr))));
        }
        return grades;
    }

    private static int column(List<String> header, String name) {
        int index = header.indexOf(name);
        if (index < 0) {
            throw new IllegalArgumentException("The grading sheet has no column " + name);
        }
        return index;
    }

    private static Boolean flag(String value) {
        return switch (value.strip()) {
            case "1" -> Boolean.TRUE;
            case "0" -> Boolean.FALSE;
            case "" -> null;
            default -> throw new IllegalArgumentException("Grades are 1, 0 or empty, not «" + value + "»");
        };
    }
}
