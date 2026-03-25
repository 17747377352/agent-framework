package com.agent.llm.provider;

import com.agent.llm.LLMProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.*;

/**
 * OpenAI API 提供者
 * 支持 OpenAI、Azure OpenAI 及兼容 OpenAI API 格式的服务
 */
@Slf4j
public class OpenAiLLMProvider implements LLMProvider {

    private final WebClient webClient;
    private final String model;
    private final String baseUrl;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Builder
    public OpenAiLLMProvider(String apiKey, String model, String baseUrl) {
        this.model = model != null ? model : "gpt-3.5-turbo";
        this.baseUrl = baseUrl != null ? baseUrl : "https://api.openai.com/v1";
        
        this.webClient = WebClient.builder()
                .baseUrl(this.baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public String chat(String message) {
        return chat(List.of(ChatMessage.user(message)), ChatOptions.defaults());
    }

    @Override
    public String chat(List<ChatMessage> messages) {
        return chat(messages, ChatOptions.defaults());
    }

    @Override
    public String chat(String message, ChatOptions options) {
        return chat(List.of(ChatMessage.user(message)), options);
    }

    private String chat(List<ChatMessage> messages, ChatOptions options) {
        try {
            Map<String, Object> requestBody = buildRequestBody(messages, options, false);
            
            String response = webClient.post()
                    .uri("/chat/completions")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            return extractContent(response);
        } catch (Exception e) {
            log.error("OpenAI chat error", e);
            throw new LLMException("OpenAI API call failed: " + e.getMessage(), e);
        }
    }

    @Override
    public Flux<String> chatStream(String message) {
        return chatStream(List.of(ChatMessage.user(message)));
    }

    @Override
    public Flux<String> chatStream(List<ChatMessage> messages) {
        try {
            Map<String, Object> requestBody = buildRequestBody(messages, ChatOptions.defaults(), true);
            
            return webClient.post()
                    .uri("/chat/completions")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToFlux(String.class)
                    .timeout(Duration.ofSeconds(120))
                    .map(this::extractStreamContent)
                    .filter(Objects::nonNull);
        } catch (Exception e) {
            log.error("OpenAI stream error", e);
            return Flux.error(new LLMException("OpenAI stream failed: " + e.getMessage(), e));
        }
    }

    @Override
    public FunctionCallResponse callFunction(List<ChatMessage> messages, List<FunctionDefinition> functions) {
        try {
            Map<String, Object> requestBody = buildFunctionCallRequest(messages, functions);
            
            String response = webClient.post()
                    .uri("/chat/completions")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            return extractFunctionCall(response);
        } catch (Exception e) {
            log.error("OpenAI function call error", e);
            throw new LLMException("OpenAI function call failed: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Double> embed(String text) {
        return embed(List.of(text)).get(0);
    }

    @Override
    public List<List<Double>> embed(List<String> texts) {
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", "text-embedding-3-small");
            requestBody.put("input", texts);

            String response = webClient.post()
                    .uri("/embeddings")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            return extractEmbeddings(response);
        } catch (Exception e) {
            log.error("OpenAI embed error", e);
            throw new LLMException("OpenAI embedding failed: " + e.getMessage(), e);
        }
    }

    @Override
    public String getModelName() {
        return model;
    }

    @Override
    public boolean isAvailable() {
        try {
            webClient.get()
                    .uri("/models")
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(5))
                    .block();
            return true;
        } catch (Exception e) {
            log.warn("OpenAI API not available: {}", e.getMessage());
            return false;
        }
    }

    // ============ 私有方法 ============

    private Map<String, Object> buildRequestBody(List<ChatMessage> messages, ChatOptions options, boolean stream) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("messages", messages.stream()
                .map(m -> Map.of("role", m.role(), "content", m.content()))
                .toList());
        body.put("temperature", options.temperature());
        body.put("max_tokens", options.maxTokens());
        body.put("top_p", options.topP());
        body.put("stream", stream);
        
        if (options.additional() != null) {
            body.putAll(options.additional());
        }
        
        return body;
    }

    private Map<String, Object> buildFunctionCallRequest(List<ChatMessage> messages, List<FunctionDefinition> functions) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("messages", messages.stream()
                .map(m -> Map.of("role", m.role(), "content", m.content()))
                .toList());
        body.put("tools", functions.stream()
                .map(f -> Map.of(
                        "type", "function",
                        "function", Map.of(
                                "name", f.name(),
                                "description", f.description(),
                                "parameters", f.parameters()
                        )
                ))
                .toList());
        body.put("tool_choice", "auto");
        return body;
    }

    private String extractContent(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode choices = root.path("choices");
            if (choices.isArray() && choices.size() > 0) {
                return choices.get(0).path("message").path("content").asText();
            }
            return "";
        } catch (Exception e) {
            log.error("Extract content error", e);
            return "";
        }
    }

    private String extractStreamContent(String line) {
        if (line == null || line.isEmpty()) return null;
        if (line.startsWith("data: ")) {
            String data = line.substring(6);
            if ("[DONE]".equals(data)) return null;
            
            try {
                JsonNode root = objectMapper.readTree(data);
                JsonNode choices = root.path("choices");
                if (choices.isArray() && choices.size() > 0) {
                    JsonNode delta = choices.get(0).path("delta");
                    if (delta.has("content")) {
                        return delta.path("content").asText();
                    }
                }
            } catch (Exception e) {
                log.debug("Parse stream data error: {}", line);
            }
        }
        return null;
    }

    private FunctionCallResponse extractFunctionCall(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode choices = root.path("choices");
            if (choices.isArray() && choices.size() > 0) {
                JsonNode message = choices.get(0).path("message");
                JsonNode toolCalls = message.path("tool_calls");
                
                if (toolCalls.isArray() && toolCalls.size() > 0) {
                    JsonNode toolCall = toolCalls.get(0);
                    JsonNode function = toolCall.path("function");
                    return new FunctionCallResponse(
                            function.path("name").asText(),
                            function.path("arguments").asText(),
                            null
                    );
                }
                
                return new FunctionCallResponse(
                        null,
                        null,
                        message.path("content").asText()
                );
            }
            return new FunctionCallResponse(null, null, "");
        } catch (Exception e) {
            log.error("Extract function call error", e);
            return new FunctionCallResponse(null, null, "");
        }
    }

    private List<List<Double>> extractEmbeddings(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.path("data");
            
            List<List<Double>> embeddings = new ArrayList<>();
            if (data.isArray()) {
                for (JsonNode item : data) {
                    JsonNode embedding = item.path("embedding");
                    List<Double> vector = new ArrayList<>();
                    for (JsonNode node : embedding) {
                        vector.add(node.asDouble());
                    }
                    embeddings.add(vector);
                }
            }
            return embeddings;
        } catch (Exception e) {
            log.error("Extract embeddings error", e);
            return Collections.emptyList();
        }
    }

    /**
     * LLM 异常
     */
    public static class LLMException extends RuntimeException {
        public LLMException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
