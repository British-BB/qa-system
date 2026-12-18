package com.campus.qa.retrieval;

import com.campus.qa.config.QaProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optional OpenAI-compatible chat completion. Only used when qa.llm.enabled=true and
 * qa.answer.mode=llm. Any HTTP, timeout or parsing failure is thrown to the caller, which
 * logs it and falls back to the extractive answer.
 */
@Component
@RequiredArgsConstructor
public class LlmAnswerGenerator implements AnswerGenerator {

    private static final int MAX_PASSAGES = 5;
    private static final int MAX_CONTEXT_CHARS = 3000;
    private static final String SYSTEM_PROMPT = "You are a course assistant. Answer the student's question using ONLY "
            + "the provided course material passages. Cite the passages you use as [1], [2], etc. If the passages do "
            + "not contain the answer, reply exactly: Not found in the course materials.";

    private final QaProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public String generate(String question, List<Passage> passages) {
        QaProperties.Llm llm = properties.getLlm();
        if (!llm.isEnabled()) {
            throw new IllegalStateException("LLM answer generation is disabled");
        }
        String context = buildContext(passages);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llm.getModel());
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", "Question: " + question
                        + "\n\nCourse material passages:\n" + context)));
        try {
            String requestJson = objectMapper.writeValueAsString(body);
            String baseUrl = llm.getBaseUrl().endsWith("/")
                    ? llm.getBaseUrl().substring(0, llm.getBaseUrl().length() - 1)
                    : llm.getBaseUrl();
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(llm.getTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson));
            if (llm.getApiKey() != null && !llm.getApiKey().isBlank()) {
                request.header("Authorization", "Bearer " + llm.getApiKey());
            }
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(Math.min(5, llm.getTimeoutSeconds())))
                    .build();
            HttpResponse<String> response = client.send(request.build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("LLM provider returned HTTP " + response.statusCode());
            }
            JsonNode content = objectMapper.readTree(response.body())
                    .path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new IllegalStateException("LLM response did not contain an answer");
            }
            return content.asText().trim();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM request was interrupted", e);
        } catch (IOException e) {
            throw new IllegalStateException("LLM request failed: " + e.getMessage(), e);
        }
    }

    private String buildContext(List<Passage> passages) {
        StringBuilder context = new StringBuilder();
        int total = 0;
        int count = 0;
        for (Passage passage : passages) {
            if (count >= MAX_PASSAGES || total >= MAX_CONTEXT_CHARS) {
                break;
            }
            String header = "[" + (count + 1) + "] " + passage.getDocumentTitle()
                    + (passage.getPageNo() != null ? ", page " + passage.getPageNo() : "")
                    + (passage.getHeading() != null ? " — " + passage.getHeading() : "") + ":\n";
            String content = passage.getContent() == null ? ""
                    : passage.getContent().replaceAll("\\s+", " ").trim();
            int remaining = MAX_CONTEXT_CHARS - total - header.length();
            if (remaining <= 0) {
                break;
            }
            if (content.length() > remaining) {
                content = content.substring(0, remaining);
            }
            context.append(header).append(content).append("\n\n");
            total += header.length() + content.length() + 2;
            count++;
        }
        return context.toString();
    }
}
