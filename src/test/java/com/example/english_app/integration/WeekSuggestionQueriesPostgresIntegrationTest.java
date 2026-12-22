package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.PhonemeType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class WeekSuggestionQueriesPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private IpaExampleWordRepository words;
    @Autowired private SpeakingScenarioRepository scenarios;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;

    @BeforeEach
    void hideSeededContent() {
        jdbc.update("UPDATE ipa_example_words SET content_scope = 'COURSE'");
        jdbc.update("UPDATE speaking_scenarios SET is_active = false");
    }

    @Test
    void nextWordComesFromAPhonemeNotYetPractised() {
        IpaPhoneme first = phoneme("t1");
        IpaPhoneme second = phoneme("t2");
        Long used = word(first, ContentScope.SYSTEM);
        Long samePhoneme = word(first, ContentScope.SYSTEM);
        Long otherPhoneme = word(second, ContentScope.SYSTEM);
        word(second, ContentScope.COURSE);

        assertThat(words.findUnusedSystemWords(List.of(-1L, used), PageRequest.of(0, 10)))
                .extracting(IpaExampleWord::getId).containsExactly(otherPhoneme, samePhoneme);
    }

    @Test
    void scenarioOnThePreferredTopicComesFirstThenTheOthers() {
        Topic preferredTopic = topic("Suggest A");
        Integer withoutTopic = scenario("No topic", null);
        Integer other = scenario("Other topic", topic("Suggest B"));
        Integer preferred = scenario("Preferred topic", preferredTopic);

        assertThat(scenarios.findUnusedSystemScenarios(
                CefrLevel.A2, preferredTopic.getId(), List.of(-1), PageRequest.of(0, 10)))
                .extracting(SpeakingScenario::getId).containsExactly(preferred, withoutTopic, other);
        assertThat(scenarios.findUnusedSystemScenarios(
                CefrLevel.A2, preferredTopic.getId(), List.of(preferred), PageRequest.of(0, 1)))
                .extracting(SpeakingScenario::getId).containsExactly(withoutTopic);
    }

    private IpaPhoneme phoneme(String symbol) {
        IpaPhoneme phoneme = IpaPhoneme.builder().symbol(symbol).phonemeType(PhonemeType.values()[0]).nameVi(symbol)
                .audioMaleUrl("m").audioFemaleUrl("f").cefrIntroLevel(CefrLevel.A1).build();
        entityManager.persist(phoneme);
        return phoneme;
    }

    private Long word(IpaPhoneme phoneme, ContentScope scope) {
        return words.saveAndFlush(IpaExampleWord.builder().phoneme(phoneme).word("bed").ipaTranscription("/bed/")
                .audioUrl("a").contentScope(scope).build()).getId();
    }

    private Topic topic(String name) {
        Topic topic = Topic.builder().nameEn(name).nameVi(name).build();
        entityManager.persist(topic);
        return topic;
    }

    private Integer scenario(String title, Topic topic) {
        return scenarios.saveAndFlush(SpeakingScenario.builder()
                .titleEn(title).titleVi(title)
                .contextDescription("A busy restaurant.")
                .aiRoleName("Marco")
                .aiSystemPrompt("")
                .goalDescription("Order a main dish")
                .hintPhrasesJson("[]")
                .cefrLevel(CefrLevel.A2)
                .topic(topic)
                .build()).getId();
    }
}
