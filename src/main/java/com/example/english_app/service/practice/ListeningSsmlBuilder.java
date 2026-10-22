package com.example.english_app.service.practice;

import com.example.english_app.service.audio.AzureTtsService;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ListeningSsmlBuilder {

    private static final Pattern DIALOGUE_LINE = Pattern.compile("^([AB]):\\s*(.+)$");
    private static final int MAX_TRANSCRIPT_CHARS = 20_000;

    public String build(String transcript) {
        if (transcript == null || transcript.isBlank() || transcript.length() > MAX_TRANSCRIPT_CHARS) {
            throw new IllegalArgumentException("Listening transcript is empty or too long");
        }
        List<String> lines = lines(transcript);
        if (!isDialogueFormatValid(transcript)) {
            throw new IllegalArgumentException("Every dialogue line must start with A: or B:");
        }

        StringBuilder ssml = new StringBuilder(
                "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'>");
        boolean dialogue = lines.stream().anyMatch(ListeningSsmlBuilder::isDialogueLine);
        if (!dialogue) {
            appendVoice(ssml, AzureTtsService.VOICE_FEMALE_US, transcript.strip(), false);
        } else {
            for (int index = 0; index < lines.size(); index++) {
                Matcher matcher = DIALOGUE_LINE.matcher(lines.get(index));
                matcher.matches();
                String voice = "A".equals(matcher.group(1))
                        ? AzureTtsService.VOICE_MALE_US
                        : AzureTtsService.VOICE_FEMALE_US;
                boolean hasNext = index < lines.size() - 1;
                appendVoice(ssml, voice, matcher.group(2), hasNext);
            }
        }
        return ssml.append("</speak>").toString();
    }

    public static boolean isDialogueFormatValid(String transcript) {
        if (transcript == null || transcript.isBlank()) {
            return false;
        }
        List<String> lines = lines(transcript);
        boolean hasDialogueLine = lines.stream().anyMatch(ListeningSsmlBuilder::isDialogueLine);
        return !hasDialogueLine || lines.stream().allMatch(ListeningSsmlBuilder::isDialogueLine);
    }

    private static List<String> lines(String transcript) {
        return Arrays.stream(transcript.strip().split("\\R"))
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .toList();
    }

    private static boolean isDialogueLine(String line) {
        return DIALOGUE_LINE.matcher(line).matches();
    }

    private static void appendVoice(StringBuilder ssml, String voice, String text, boolean trailingBreak) {
        ssml.append("<voice name='").append(voice).append("'><prosody rate='-5%'>")
                .append(escapeXml(text));
        if (trailingBreak) {
            ssml.append("<break time='400ms'/>");
        }
        ssml.append("</prosody></voice>");
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
