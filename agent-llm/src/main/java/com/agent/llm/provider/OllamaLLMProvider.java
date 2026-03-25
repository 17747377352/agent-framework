package com.agent.llm.provider;

import com.agent.llm.LLMProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.*;

/**
 * Ollama LLM 提供者
 * 支持本地部署的开源模型（Llama2, Mistral, CodeLlama 等）
 * 
 * Ollama 文档: https://github.com/ollama/ollama/blob/main/docs/api.md
 */
@Slf4j
public class OllamaLLMProvider implements LLMProvider {

    private final WebClient webClient;
    private final String model;
    private final String baseUrl;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<Double> defaultOptions;

    @Builder
    public OllamaLLMProvider(String model, String baseUrl, Map<String, Object> options) {
        this.model = model != null ? model : "llama2";
        this.baseUrl = baseUrl != null ? baseUrl : "http://localhost:11434";
        this.defaultOptions = buildOptions(options);
        
        this.webClient = WebClient.builder()
                .baseUrl(this.baseUrl)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public String chat(String message) {
        return chat(List.of(ChatMessage.user(message)));
    }

    @Override
    public String chat(List<ChatMessage> messages) {
        try {
            Map<String, Object> requestBody = buildChatRequest(messages, false);
            
            String response = webClient.post()
                    .uri("/api/chat")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(120))
                    .block();

            return extractChatContent(response);
        } catch (Exception e) {
            log.error("Ollama chat error", e);
            throw new LLMException("Ollama API call failed: " + e.getMessage(), e);
        }
    }

    @Override
    public String chat(String message, ChatOptions options) {
        // Ollama 使用简单的 generate API 支持参数
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", model);
            requestBody.put("prompt", message);
            requestBody.put("stream", false);
            
            Map<String, Object> requestOptions = new HashMap<>();
            if (options.temperature() != null) {
                requestOptions.put("temperature", options.temperature());
            }
            if (options.maxTokens() != null) {
                requestOptions.put("num_predict", options.maxTokens());
            }
            requestBody.put("options", requestOptions);
            
            String response = webClient.post()
                    .uri("/api/generate")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(120))
                    .block();

            return extractGenerateContent(response);
        } catch (Exception e) {
            log.error("Ollama generate error", e);
            throw new LLMException("Ollama API call failed: " + e.getMessage(), e);
        }
    }

    @Override
    public Flux<String> chatStream(String message) {
        return chatStream(List.of(ChatMessage.user(message)));
    }

    @Override
    public Flux<String> chatStream(List<ChatMessage> messages) {
        try {
            Map<String, Object> requestBody = buildChatRequest(messages, true);
            
            return webClient.post()
                    .uri("/api/chat")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToFlux(String.class)
                    .timeout(Duration.ofSeconds(300))
                    .flatMap(line -> {
                        String content = extractStreamContent(line);
                        return content != null ? Flux.just(content) : Flux.empty();
                    });
        } catch (Exception e) {
            log.error("Ollama stream error", e);
            return Flux.error(new LLMException("Ollama stream failed: " + e.getMessage(), e));
        }
    }

    @Override
    public FunctionCallResponse callFunction(List<ChatMessage> messages, List<FunctionDefinition> functions) {
        // Ollama 原生不支持函数调用，使用提示词方式模拟
        StringBuilder prompt = new StringBuilder();
        prompt.append("You have access to the following tools:\n\n");
        for (FunctionDefinition fn : functions) {
            prompt.append("Tool: ").append(fn.name()).append("\n");
            prompt.append("Description: ").append(fn.description()).append("\n");
            prompt.append("Parameters: ").append(fn.parameters()).append("\n\n");
        }
        prompt.append("To use a tool, respond with: FUNCTION_CALL: {\"name\": \"tool_name\", \"arguments\": {...}}\n");
        prompt.append("If no tool is needed, respond normally.\n\n");
        
        for (ChatMessage msg : messages) {
            prompt.append(msg.role()).append(": ").append(msg.content()).append("\n");
        }
        
        String response = chat(prompt.toString());
        
        // 解析函数调用
        if (response.contains("FUNCTION_CALL:")) {
            try {
                String json = response.substring(response.indexOf("FUNCTION_CALL:") + 14).trim();
                JsonNode node = objectMapper.readTree(json);
                return new FunctionCallResponse(
                        node.path("name").asText(),
                        node.path("arguments").toString(),
                        null
                );
            } catch (Exception e) {
                log.warn("Failed to parse function call", e);
            }
        }
        
        return new FunctionCallResponse(null, null, response);
    }

    @Override
    public List<Double> embed(String text) {
        return embed(List.of(text)).get(0);
    }

    @Override
    public List<List<Double>> embed(List<String> texts) {
        List<List<Double>> embeddings = new ArrayList<>();
        
        for (String text : texts) {
            try {
                Map<String, Object> requestBody = new HashMap<>();
                requestBody.put("model", model);
                requestBody.put("prompt", text);

                String response = webClient.post()
                        .uri("/api/embeddings")
                        .bodyValue(requestBody)
                        .retrieve()
                        .bodyToMono(String.class)
                        .timeout(Duration.ofSeconds(60))
                        .block();

                embeddings.add(extractEmbedding(response));
            } catch (Exception e) {
                log.error("Ollama embed error", e);
                embeddings.add(Collections.emptyList());
            }
        }
        
        return embeddings;
    }

    @Override
    public String getModelName() {
        return model;
    }

    @Override
    public boolean isAvailable() {
        try {
            webClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(5))
                    .block();
            return true;
        } catch (Exception e) {
            log.warn("Ollama not available at {}: {}", baseUrl, e.getMessage());
            return false;
        }
    }

    /**
     * 列出本地可用的模型
     */
    public List<String> listModels() {
        try {
            String response = webClient.get()
                    .uri("/api/tags")
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(10))
                    .block();

            JsonNode root = objectMapper.readTree(response);
            JsonNode models = root.path("models");
            
            List<String> modelNames = new ArrayList<>();
            if (models.isArray()) {
                for (JsonNode model : models) {
                    modelNames.add(model.path("name").asText());
                }
            }
            return modelNames;
        } catch (Exception e) {
            log.error("List models error", e);
            return Collections.emptyList();
        }
    }

    /**
     * 拉取模型
     */
    public boolean pullModel(String modelName) {
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("name", modelName);

            webClient.post()
                    .uri("/api/pull")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToFlux(String.class)
                    .collectList()
                    .timeout(Duration.ofSeconds(300))
                    .block();

            return true;
        } catch (Exception e) {
            log.error("Pull model error", e);
            return false;
        }
    }

    // ============ 私有方法 ============

    private Map<String, Object> buildChatRequest(List<ChatMessage> messages, boolean stream) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("messages", messages.stream()
                .map(m -> Map.of("role", m.role(), "content", m.content()))
                .toList());
        body.put("stream", stream);
        
        if (defaultOptions != null) {
            body.put("options", defaultOptions);
        }
        
        return body;
    }

    private List<Double> buildOptions(Map<String, Object> options) {
        if (options == null) return null;
        
        List<Double> ollamaOptions = new ArrayList<>();
        // Ollama 的 options 格式较特殊，这里简化处理
        // 实际使用时可通过 additional 参数传递
        return ollamaOptions;
    }

    private String extractChatContent(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            return root.path("message").path("content").asText();
        } catch (Exception e) {
            log.error("Extract chat content error", e);
            return "";
        }
    }

    private String extractGenerateContent(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            return root.path("response").asText();
        } catch (Exception e) {
            log.error("Extract generate content error", e);
            return "";
        }
    }

    private String extractStreamContent(String line) {
        if (line == null || line.isEmpty()) return null;
        
        try {
            JsonNode root = objectMapper.readTree(line);
            
            // 检查是否是聊天响应
            if (root.has("message")) {
                String content = root.path("message").path("content").asText();
                boolean done = root.path("done").asBoolean();
                return done ? null : content;
            }
            
            // 检查是否是生成响应
            if (root.has("response")) {
                String content = root.path("response").asText();
                boolean done = root.path("done").asBoolean();
                return done ? null : content;
            }
        } catch (Exception e) {
            log.debug("Parse stream line error: {}", line);
        }
        return null;
    }

    private List<Double> extractEmbedding(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode embedding = root.path("embedding");
            
            List<Double> vector = new ArrayList<>();
            if (embedding.isArray()) {
                for (JsonNode node : embedding) {
                    vector.add(node.asDouble());
                }
            }
            return vector;
        } catch (Exception e) {
            log.error("Extract embedding error", e);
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
