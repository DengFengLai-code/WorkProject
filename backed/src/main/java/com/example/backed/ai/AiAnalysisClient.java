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
    private final String deepSeekApiKey;
    private final String deepSeekModel;
    private final String deepSeekBaseUrl;

    public AiAnalysisClient(
            ObjectMapper objectMapper,
            @Value("${ai.deepseek.api-key:}") String deepSeekApiKey,
            @Value("${ai.deepseek.model:deepseek-chat}") String deepSeekModel,
            @Value("${ai.deepseek.base-url:https://api.deepseek.com}") String deepSeekBaseUrl
    ) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.deepSeekApiKey = deepSeekApiKey == null ? "" : deepSeekApiKey.trim();
        this.deepSeekModel = deepSeekModel == null || deepSeekModel.isBlank() ? "deepseek-chat" : deepSeekModel.trim();
        this.deepSeekBaseUrl = (deepSeekBaseUrl == null || deepSeekBaseUrl.isBlank()
                ? "https://api.deepseek.com" : deepSeekBaseUrl.trim()).replaceAll("/+$", "");
    }

    public AnalysisResult analyse(String scope, Map<String, Object> data) {
        if (deepSeekApiKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "DEEPSEEK_API_KEY is not configured");
        }
        try {
            String requestBody = objectMapper.writeValueAsString(Map.of(
                    "model", deepSeekModel,
                    "temperature", 0.35,
                    "max_tokens", 700,
                    "messages", java.util.List.of(
                            Map.of("role", "system", "content", systemPrompt(scope)),
                            Map.of("role", "user", "content", "Daily report data:\n"
                                    + objectMapper.writeValueAsString(data))
                    )
            ));
            HttpRequest request = HttpRequest.newBuilder(URI.create(deepSeekBaseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(55))
                    .header("Authorization", "Bearer " + deepSeekApiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "DeepSeek request failed: HTTP " + response.statusCode());
            }
            JsonNode result = objectMapper.readTree(response.body());
            String content = result.path("choices").path(0).path("message").path("content").asText().trim();
            if (content.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "DeepSeek returned no content");
            }
            return new AnalysisResult(content, result.path("model").asText(deepSeekModel));
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI analysis response format is invalid");
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not connect to DeepSeek");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "AI analysis request was interrupted");
        }
    }

    private String systemPrompt(String scope) {
        if ("overall".equals(scope)) {
            return """
                    You are a sales-team performance analyst. Use only the supplied daily-report data.
                    Write a 180-260 Chinese-character overall evaluation in Simplified Chinese.
                    Use exactly these three short section titles: 整体表现, 杰出表现, 推荐.
                    Cover submitted reports and work volume; name one or two strong performers only when supported by their data,
                    and say why with concrete figures. Give one or two practical recommendations. Never invent data, do not exaggerate,
                    and do not output a Markdown table.
                    """;
        }
        return """
                You are a sales-team performance analyst. Use only the supplied selected-date-range report data for one employee.
                Write a 150-220 Chinese-character individual evaluation in Simplified Chinese.
                Use exactly these three short section titles: 近日报趋势, 优点, 下一步建议.
                Describe submission/work-volume changes, explain data-supported strengths, and give one or two practical recommendations.
                Never invent data, do not exaggerate, and do not output a Markdown table.
                """;
    }

    public record AnalysisResult(String content, String model) {}
}
