package com.example.english_app.controller.tutor;

import com.example.english_app.config.OpenApiConfig;
import com.example.english_app.controller.admin.AdminTutorController;
import com.example.english_app.controller.speaking.MySpeakingScenarioController;
import com.example.english_app.service.speaking.CustomScenarioService;
import com.example.english_app.service.tutor.TutorAccess;
import com.example.english_app.service.tutor.TutorChatService;
import com.example.english_app.service.tutor.TutorDocumentService;
import com.example.english_app.service.tutor.TutorGuard;
import com.example.english_app.service.tutor.TutorJobs;
import com.example.english_app.service.tutor.TutorUsageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * docs/ai_tutor/openapi-tutor.json is the tutor contract the mobile docs are written from; it must match what the code
 * generates. After changing a tutor endpoint or DTO, regenerate it with
 * {@code ./mvnw test -Dtest=TutorOpenApiContractTest -Dtutor.openapi.write=true} and commit the file.
 */
@SpringBootTest(classes = TutorOpenApiContractTest.Api.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class TutorOpenApiContractTest {

    static final Path CONTRACT = Path.of("docs", "ai_tutor", "openapi-tutor.json");
    private static final List<String> PATH_PREFIXES =
            List.of("/api/v1/tutor/", "/api/v1/admin/tutor/", "/api/v1/me/ai-usage");
    private static final List<String> ERROR_SCHEMAS = List.of("ErrorResponse", "LimitDetails", "RetryDetails");

    @Configuration
    @ImportAutoConfiguration({JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
            WebMvcAutoConfiguration.class, SpringDocConfiguration.class, SpringDocConfigProperties.class,
            SpringDocWebMvcConfiguration.class})
    @Import({TutorController.class, AdminTutorController.class, MySpeakingScenarioController.class,
            OpenApiConfig.class})
    static class Api {
    }

    @MockitoBean TutorChatService chat;
    @MockitoBean TutorDocumentService documents;
    @MockitoBean TutorAccess access;
    @MockitoBean TutorGuard guard;
    @MockitoBean TutorUsageService usage;
    @MockitoBean TutorJobs jobs;
    @MockitoBean CustomScenarioService scenarios;

    @Autowired WebApplicationContext context;

    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    @Test
    void theCommittedTutorContractMatchesTheCode() throws Exception {
        JsonNode generated = generated();

        if (Boolean.getBoolean("tutor.openapi.write")) {
            Files.createDirectories(CONTRACT.getParent());
            Files.writeString(CONTRACT, mapper.writeValueAsString(generated).replace("\r\n", "\n") + "\n");
        }

        assertThat(Files.exists(CONTRACT)).as("missing " + CONTRACT + ", run with -Dtutor.openapi.write=true").isTrue();
        assertThat(mapper.readTree(Files.readString(CONTRACT)))
                .as(CONTRACT + " is out of date; run ./mvnw test -Dtest=TutorOpenApiContractTest "
                        + "-Dtutor.openapi.write=true and commit it")
                .isEqualTo(generated);
    }

    @Test
    void theContractShowsTheRealStatusesAndTypedItems() throws Exception {
        JsonNode contract = generated();
        JsonNode paths = contract.path("paths");

        assertThat(paths.path("/api/v1/tutor/conversations").path("post").path("responses").has("201")).isTrue();
        assertThat(paths.path("/api/v1/tutor/conversations/{conversationId}/messages").path("post")
                .path("responses").has("202")).isTrue();
        assertThat(paths.has("/api/v1/tutor/config")).isTrue();
        assertThat(paths.has("/api/v1/tutor/messages/{messageId}")).isTrue();
        JsonNode message = contract.path("components").path("schemas").path("TutorMessageResponse").path("properties");
        assertThat(message.path("citations").path("items").path("$ref").asText()).endsWith("/TutorCitationResponse");
        assertThat(message.path("actions").path("items").path("$ref").asText()).endsWith("/TutorActionResponse");
    }

    private JsonNode generated() throws Exception {
        String body = MockMvcBuilders.webAppContextSetup(context).build()
                .perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return tutorPart(mapper.readTree(body));
    }

    /** The tutor paths and every schema they reach, keys sorted so the file diffs cleanly. */
    private JsonNode tutorPart(JsonNode full) {
        ObjectNode part = mapper.createObjectNode();
        part.put("openapi", full.path("openapi").asText());
        ObjectNode info = part.putObject("info");
        info.put("title", "NexLingo API: AI tutor and plan limits");
        info.put("version", full.path("info").path("version").asText());
        part.set("security", full.path("security"));

        ObjectNode paths = part.putObject("paths");
        full.path("paths").fieldNames().forEachRemaining(path -> {
            if (PATH_PREFIXES.stream().anyMatch(path::startsWith)) {
                paths.set(path, full.path("paths").path(path));
            }
        });

        JsonNode allSchemas = full.path("components").path("schemas");
        Set<String> reached = new TreeSet<>(ERROR_SCHEMAS);
        Deque<JsonNode> pending = new ArrayDeque<>();
        pending.add(paths);
        ERROR_SCHEMAS.forEach(name -> pending.add(allSchemas.path(name)));
        while (!pending.isEmpty()) {
            JsonNode node = pending.pop();
            if (node.isObject() && node.has("$ref")) {
                String name = node.get("$ref").asText().replace("#/components/schemas/", "");
                if (reached.add(name)) {
                    pending.add(allSchemas.path(name));
                }
            }
            node.elements().forEachRemaining(pending::add);
        }
        ObjectNode components = part.putObject("components");
        ObjectNode schemas = components.putObject("schemas");
        reached.forEach(name -> schemas.set(name, allSchemas.path(name)));
        components.set("securitySchemes", full.path("components").path("securitySchemes"));
        return sorted(part);
    }

    private JsonNode sorted(JsonNode node) {
        if (node.isObject()) {
            Map<String, JsonNode> fields = new TreeMap<>();
            for (Iterator<Map.Entry<String, JsonNode>> it = node.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> field = it.next();
                fields.put(field.getKey(), sorted(field.getValue()));
            }
            ObjectNode result = mapper.createObjectNode();
            fields.forEach(result::set);
            return result;
        }
        if (node.isArray()) {
            var result = mapper.createArrayNode();
            node.forEach(element -> result.add(sorted(element)));
            return result;
        }
        return node;
    }
}
