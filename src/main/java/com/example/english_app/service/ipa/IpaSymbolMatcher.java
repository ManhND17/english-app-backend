package com.example.english_app.service.ipa;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

public final class IpaSymbolMatcher {

    private static final Map<String, Set<String>> EQUIVALENT_AZURE_SYMBOLS = Map.ofEntries(
            Map.entry("iː", Set.of("iː", "i")),
            Map.entry("ɪ", Set.of("ɪ")),
            Map.entry("ʊ", Set.of("ʊ")),
            Map.entry("uː", Set.of("uː", "u")),
            Map.entry("e", Set.of("e", "ɛ")),
            Map.entry("ə", Set.of("ə", "ɚ")),
            Map.entry("ɜː", Set.of("ɜː", "ɜ", "ɝ", "ɚ")),
            Map.entry("ɔː", Set.of("ɔː", "ɔ")),
            Map.entry("æ", Set.of("æ")),
            Map.entry("ʌ", Set.of("ʌ")),
            Map.entry("ɑː", Set.of("ɑː", "ɑ")),
            Map.entry("ɒ", Set.of("ɒ", "ɑ", "ɔ")),
            Map.entry("ɪə", Set.of("ɪə", "ɪɹ", "ɪr")),
            Map.entry("eɪ", Set.of("eɪ")),
            Map.entry("ʊə", Set.of("ʊə", "ʊɹ", "ʊr")),
            Map.entry("ɔɪ", Set.of("ɔɪ")),
            Map.entry("əʊ", Set.of("əʊ", "oʊ")),
            Map.entry("eə", Set.of("eə", "ɛɹ", "ɛr", "eɹ", "er")),
            Map.entry("aɪ", Set.of("aɪ")),
            Map.entry("aʊ", Set.of("aʊ")),
            Map.entry("tʃ", Set.of("tʃ", "ʧ")),
            Map.entry("dʒ", Set.of("dʒ", "ʤ")),
            Map.entry("g", Set.of("g", "ɡ")),
            Map.entry("ɡ", Set.of("g", "ɡ")),
            Map.entry("r", Set.of("r", "ɹ")),
            Map.entry("t", Set.of("t", "ɾ")),
            Map.entry("d", Set.of("d", "ɾ"))
    );

    private static final Map<String, String> AZURE_TO_CANONICAL_DB = Map.ofEntries(
            Map.entry("i", "iː"),
            Map.entry("u", "uː"),
            Map.entry("ɛ", "e"),
            Map.entry("ɚ", "ə"),
            Map.entry("ɝ", "ɜː"),
            Map.entry("ɜ", "ɜː"),
            Map.entry("ɔ", "ɔː"),
            Map.entry("ɑ", "ɑː"),
            Map.entry("oʊ", "əʊ"),
            Map.entry("ɪɹ", "ɪə"),
            Map.entry("ɛɹ", "eə"),
            Map.entry("ʊɹ", "ʊə"),
            Map.entry("ʧ", "tʃ"),
            Map.entry("ʤ", "dʒ"),
            Map.entry("ɡ", "g"),
            Map.entry("ɹ", "r"),
            Map.entry("ɾ", "t")
    );

    private static final Map<String, String> DEFAULT_TIPS_VI = Map.ofEntries(
            Map.entry("iː", "Miệng mở nhẹ sang hai bên như đang cười mỉm, nâng cao phần trước lưỡi, ngân dài âm i."),
            Map.entry("ɪ", "Miệng mở hơi hẹp hơn âm /iː/, môi thả lỏng tự nhiên, phát âm ngắn và dứt khoát."),
            Map.entry("ʊ", "Môi tròn nhẹ nhưng thả lỏng, cuống lưỡi nâng lên cao hướng về ngạc mềm, âm phát dứt khoát."),
            Map.entry("uː", "Môi chu tròn nhỏ về phía trước, cuống lưỡi nâng cao, phát âm u ngân dài."),
            Map.entry("e", "Miệng mở rộng vừa phải, khóe miệng hơi căng sang hai bên, phát âm dứt khoát."),
            Map.entry("ə", "Thả lỏng tự nhiên toàn bộ môi, hàm và lưỡi, phát âm nhẹ và lướt nhanh."),
            Map.entry("ɜː", "Môi mở vừa phải, thân lưỡi hơi nâng nhẹ ở giữa khoang miệng, phát âm ơ ngân dài."),
            Map.entry("ɔː", "Hàm hạ thấp, môi tròn và nhô ra phía trước, phát âm o sâu trong cổ họng."),
            Map.entry("æ", "Miệng mở rộng theo cả chiều dọc và ngang, cuống lưỡi hạ thấp, khóe miệng căng."),
            Map.entry("ʌ", "Miệng mở vừa phải, hàm dưới hạ nhẹ, phát âm ngắn và dứt khoát."),
            Map.entry("ɑː", "Miệng mở rộng, hạ quai hàm sâu, lưỡi hạ thấp phẳng, phát âm sâu trong cổ."),
            Map.entry("ɒ", "Miệng mở hơi tròn, môi hơi dẩu nhẹ về trước, phát âm ngắn dứt khoát."),
            Map.entry("ɪə", "Chuyển từ âm /ɪ/ ngắn rồi lướt nhẹ sang âm /ə/."),
            Map.entry("eɪ", "Bắt đầu từ âm /e/ rồi khép dần khóe miệng lướt sang âm /ɪ/."),
            Map.entry("ʊə", "Bắt đầu từ âm /ʊ/ môi hơi tròn rồi mở nhẹ miệng sang âm /ə/."),
            Map.entry("ɔɪ", "Môi tròn ở âm /ɔː/ sau đó dẹt dần khóe miệng lướt sang âm /ɪ/."),
            Map.entry("əʊ", "Môi mở tự nhiên ở âm /ə/ rồi khép dần và tròn môi lướt sang âm /ʊ/."),
            Map.entry("eə", "Mở miệng ở âm /e/ rồi thả lỏng lướt nhẹ sang âm /ə/."),
            Map.entry("aɪ", "Miệng mở rộng thoải mái ở âm /a/ sau đó khép dần khóe miệng lướt sang /ɪ/."),
            Map.entry("aʊ", "Miệng mở rộng ở âm /a/ rồi thu nhỏ tròn môi lướt sang âm /ʊ/."),
            Map.entry("p", "Khép chặt hai môi chặn luồng khí rồi bật mạnh ra ngoài, dây thanh không rung."),
            Map.entry("b", "Khép hai môi chặn luồng khí rồi bật ra ngoài đồng thời làm rung dây thanh quản."),
            Map.entry("t", "Đầu lưỡi chạm chân răng hàm trên, bật mạnh luồng khí dứt khoát."),
            Map.entry("d", "Đầu lưỡi chạm chân răng trên, bật luồng hơi kết hợp rung dây thanh quản."),
            Map.entry("tʃ", "Môi hơi chu tròn, đầu lưỡi chạm ngạc cứng rồi bật xát nhẹ, không rung dây thanh."),
            Map.entry("dʒ", "Khẩu hình chu môi giống âm /tʃ/ nhưng rung mạnh dây thanh quản."),
            Map.entry("k", "Cuống lưỡi nâng lên chạm ngạc mềm chặn hơi rồi bật dứt khoát ra ngoài."),
            Map.entry("g", "Cuống lưỡi chạm ngạc mềm bật hơi có rung dây thanh quản rõ rệt."),
            Map.entry("f", "Răng trên chạm nhẹ môi dưới, đẩy luồng hơi xát qua kẽ răng."),
            Map.entry("v", "Răng trên chạm môi dưới, luồng hơi thoát ra kèm rung cổ họng."),
            Map.entry("θ", "Đặt đầu lưỡi nhẹ giữa hai hàm răng, đẩy hơi qua kẽ răng, không rung cổ."),
            Map.entry("ð", "Đầu lưỡi giữa hai hàm răng, đẩy luồng hơi kèm rung dây thanh quản."),
            Map.entry("s", "Khép nhẹ hai hàm răng, đầu lưỡi gần chân răng trên, đẩy luồng hơi xì nhẹ."),
            Map.entry("z", "Vị trí môi răng tương tự âm /s/ nhưng rung rõ rệt dây thanh quản."),
            Map.entry("ʃ", "Môi hơi chu tròn về trước, thân lưỡi nâng lên ngạc cứng, đẩy luồng hơi xì mạnh."),
            Map.entry("ʒ", "Khẩu hình chu môi giống âm /ʃ/ nhưng phát ra âm rung dây thanh quản."),
            Map.entry("m", "Khép chặt hai môi, để luồng âm thanh thoát ra qua khoang mũi."),
            Map.entry("n", "Đầu lưỡi chạm chân răng trên chặn miệng, đẩy luồng âm thanh rung lên mũi."),
            Map.entry("ŋ", "Cuống lưỡi nâng lên chạm ngạc mềm, luồng âm thanh rung thoát ra qua đường mũi."),
            Map.entry("h", "Mở nhẹ miệng, thở ra luồng hơi ấm dứt khoát từ sâu trong lồng ngực."),
            Map.entry("l", "Đầu lưỡi đặt chắc vào chân răng hàm trên, luồng hơi thoát ra hai bên cạnh lưỡi."),
            Map.entry("r", "Đầu lưỡi uốn cong nhẹ về phía sau vòm miệng (không chạm), môi hơi tròn."),
            Map.entry("w", "Tròn môi như âm /uː/ rồi nhanh chóng mở miệng chuyển sang nguyên âm tiếp theo."),
            Map.entry("j", "Thân lưỡi nâng cao như âm /iː/ rồi lướt nhanh sang nguyên âm kế tiếp.")
    );

    private IpaSymbolMatcher() {
    }

    public static boolean matches(String targetSymbol, String candidateSymbol) {
        if (targetSymbol == null || candidateSymbol == null) {
            return false;
        }
        String cleanTarget = stripDelimiters(targetSymbol);
        String cleanCandidate = stripDelimiters(candidateSymbol);
        if (cleanTarget.equals(cleanCandidate)) {
            return true;
        }
        Set<String> equivalents = EQUIVALENT_AZURE_SYMBOLS.get(cleanTarget);
        if (equivalents != null && equivalents.contains(cleanCandidate)) {
            return true;
        }
        return canonicalSymbol(cleanTarget).equals(canonicalSymbol(cleanCandidate));
    }

    public static String canonicalSymbol(String symbol) {
        if (symbol == null) {
            return "";
        }
        String clean = stripDelimiters(symbol);
        return AZURE_TO_CANONICAL_DB.getOrDefault(clean, clean);
    }

    public static OptionalInt findTargetPhonemeScore(
            String targetSymbol,
            List<String> phonemeSymbols,
            List<Short> phonemeScores
    ) {
        if (targetSymbol == null || targetSymbol.isBlank() || phonemeSymbols == null || phonemeSymbols.isEmpty()) {
            return OptionalInt.empty();
        }
        String cleanTarget = stripDelimiters(targetSymbol);
        int sum = 0;
        int count = 0;

        for (int i = 0; i < phonemeSymbols.size(); i++) {
            Short score = phonemeScores.get(i);
            if (score == null) {
                continue;
            }
            if (matches(cleanTarget, phonemeSymbols.get(i))) {
                sum += score;
                count++;
                continue;
            }
            // Rhotic US English splits UK centering diphthongs (ɪə, eə, ʊə) into vowel + r/ɹ.
            if (i + 1 < phonemeSymbols.size() && phonemeScores.get(i + 1) != null
                    && isRhoticDiphthongSplit(cleanTarget, phonemeSymbols.get(i), phonemeSymbols.get(i + 1))) {
                int vowelScore = score;
                int rhoticScore = phonemeScores.get(i + 1);
                int combined = rhoticScore >= vowelScore
                        ? Math.round((vowelScore + rhoticScore) / 2.0f)
                        : Math.round(vowelScore * 0.80f + rhoticScore * 0.20f);
                sum += combined;
                count++;
                i++;
            }
        }

        return count > 0 ? OptionalInt.of(Math.round((float) sum / count)) : OptionalInt.empty();
    }

    public static String buildCorrectionHint(
            String expectedPhoneme,
            String recognizedPhoneme,
            Short accuracyScore,
            String errorType,
            String customTargetTipVi
    ) {
        if (accuracyScore == null || accuracyScore >= 75) {
            return null;
        }
        String baseTip = (customTargetTipVi != null && !customTargetTipVi.isBlank())
                ? customTargetTipVi.trim()
                : DEFAULT_TIPS_VI.getOrDefault(
                        canonicalSymbol(expectedPhoneme),
                        "Chú ý phát âm rõ và đúng khẩu hình của âm /" + stripDelimiters(expectedPhoneme) + "/.");

        if ("OMISSION".equalsIgnoreCase(errorType)) {
            return "Bạn đang bỏ sót âm /" + stripDelimiters(expectedPhoneme) + "/ — " + baseTip;
        }
        if (recognizedPhoneme != null
                && !recognizedPhoneme.isBlank()
                && !matches(expectedPhoneme, recognizedPhoneme)
                && accuracyScore < 65) {
            return "Nghe giống âm /" + stripDelimiters(recognizedPhoneme) + "/ — " + baseTip;
        }
        return baseTip;
    }

    private static boolean isRhoticDiphthongSplit(String cleanTarget, String first, String second) {
        if (!matches("r", second)) {
            return false;
        }
        return switch (cleanTarget) {
            case "ɪə" -> matches("ɪ", first);
            case "eə" -> matches("e", first);
            case "ʊə" -> matches("ʊ", first);
            default -> false;
        };
    }

    private static String stripDelimiters(String raw) {
        return raw.replace("/", "").replace("[", "").replace("]", "").replace("ˈ", "").replace("ˌ", "").trim();
    }
}

