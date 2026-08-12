package com.example.backed.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class AiAnalysisClient {

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String aiBackendUrl;

    public AiAnalysisClient(
            ObjectMapper objectMapper,
            @Value("${ai.backend.url:http://127.0.0.1:8091}") String aiBackendUrl
    ) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.aiBackendUrl = aiBackendUrl.replaceAll("/+$", "");
    }

    public AnalysisResult analyse(String scope, Map<String, Object> data) {
        try {
            String requestBody = objectMapper.writeValueAsString(Map.of("scope", scope, "data", data));
            HttpRequest request = HttpRequest.newBuilder(URI.create(aiBackendUrl + "/v1/analyse"))
                    .timeout(Duration.ofSeconds(55))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI analysis service is unavailable");
            }
            JsonNode result = objectMapper.readTree(response.body());
            String content = result.path("content").asText().trim();
            if (content.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI analysis service returned no content");
            }
            return new AnalysisResult(content, result.path("model").asText("deepseek-chat"));
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI analysis response format is invalid");
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not connect to AI analysis service");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "AI analysis request was interrupted");
        }
    }

    public record AnalysisResult(String content, String model) {}
}
