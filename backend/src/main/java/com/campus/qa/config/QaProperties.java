package com.campus.qa.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** All tunables of the Q&A pipeline, bound from the qa.* section of application.yml. */
@Data
@ConfigurationProperties(prefix = "qa")
public class QaProperties {

    private Answer answer = new Answer();
    private Llm llm = new Llm();
    private Retrieval retrieval = new Retrieval();
    private Chunking chunking = new Chunking();

    @Data
    public static class Answer {
        /** extractive | llm */
        private String mode = "extractive";
    }

    @Data
    public static class Llm {
        private boolean enabled = false;
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String model = "gpt-4o-mini";
        private int timeoutSeconds = 20;
    }

    @Data
    public static class Retrieval {
        private int candidateLimit = 50;
        private int likeLimit = 20;
        private int topK = 5;
        private double minScore = 0.15;
        private int proximityWindow = 200;
    }

    @Data
    public static class Chunking {
        private int target = 600;
        private int max = 900;
        private int overlap = 120;
        private int min = 40;
        private int maxChunks = 3000;
    }
}
