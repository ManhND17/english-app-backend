package com.example.english_app.service.tutor.eval;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.config.TutorProperties.Provider;
import java.util.Locale;
import java.util.Map;

/**
 * Tutor settings from the same environment variables the application reads (application.yaml), so an evaluation runs
 * with the provider, models and keys of the environment it is pointed at. Keys are never written to the results.
 */
final class EvalEnvironment {

    private EvalEnvironment() {
    }

    static TutorProperties properties(Map<String, String> env) {
        TutorProperties properties = new TutorProperties();
        properties.setAnswerProvider(provider(env.get("TUTOR_ANSWER_PROVIDER")));
        properties.setEmbeddingProvider(provider(env.get("TUTOR_EMBEDDING_PROVIDER")));
        TutorProperties.OpenAi openAi = properties.getOpenai();
        set(env, "TUTOR_OPENAI_BASE_URL", "SPEAKING_OPENAI_BASE_URL", openAi::setBaseUrl);
        set(env, "TUTOR_OPENAI_API_KEY", "SPEAKING_OPENAI_API_KEY", openAi::setApiKey);
        set(env, "TUTOR_OPENAI_MODEL", null, openAi::setModel);
        set(env, "TUTOR_OPENAI_EMBEDDING_MODEL", null, openAi::setEmbeddingModel);
        TutorProperties.Gemini gemini = properties.getGemini();
        set(env, "TUTOR_GEMINI_API_KEY", "GEMINI_API_KEY", gemini::setApiKey);
        set(env, "TUTOR_GEMINI_MODEL", null, gemini::setModel);
        set(env, "TUTOR_GEMINI_EMBEDDING_MODEL", null, gemini::setEmbeddingModel);
        return properties;
    }

    private static Provider provider(String name) {
        return name == null || name.isBlank() ? Provider.OPENAI : Provider.valueOf(name.strip().toUpperCase(Locale.ROOT));
    }

    private static void set(Map<String, String> env, String name, String fallback,
            java.util.function.Consumer<String> setter) {
        String value = env.get(name);
        if ((value == null || value.isBlank()) && fallback != null) {
            value = env.get(fallback);
        }
        if (value != null && !value.isBlank()) {
            setter.accept(value.strip());
        }
    }
}
