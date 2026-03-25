package com.agent.llm.provider;

import com.agent.llm.LLMProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;

import java.util.Map;

/**
 * LLM Provider 工厂
 * 根据配置创建不同的 LLM Provider 实例
 */
@Slf4j
public class LLMProviderFactory {

    /**
     * Provider 类型
     */
    public enum ProviderType {
        DASHSCOPE,  // 阿里云 DashScope
        OPENAI,     // OpenAI
        AZURE,      // Azure OpenAI
        OLLAMA,     // 本地 Ollama
        CUSTOM      // 自定义
    }

    /**
     * 创建 Provider
     * 
     * @param type Provider 类型
     * @param config 配置参数
     * @return LLMProvider 实例
     */
    public static LLMProvider create(ProviderType type, Map<String, String> config) {
        return switch (type) {
            case DASHSCOPE -> createDashScopeProvider(config);
            case OPENAI -> createOpenAIProvider(config);
            case AZURE -> createAzureProvider(config);
            case OLLAMA -> createOllamaProvider(config);
            case CUSTOM -> createCustomProvider(config);
        };
    }

    /**
     * 从字符串创建 Provider
     */
    public static LLMProvider create(String type, Map<String, String> config) {
        try {
            ProviderType providerType = ProviderType.valueOf(type.toUpperCase());
            return create(providerType, config);
        } catch (IllegalArgumentException e) {
            log.error("Unknown provider type: {}", type);
            throw new IllegalArgumentException("Unknown provider type: " + type);
        }
    }

    /**
     * 创建 DashScope Provider（使用 Spring AI）
     */
    private static LLMProvider createDashScopeProvider(Map<String, String> config) {
        // DashScope 通过 Spring AI Alibaba 自动配置
        // 这里返回 SpringAiLLMProvider
        String model = config.getOrDefault("model", "qwen-turbo");
        // 注意：需要 ChatClient.Builder，这通常在 Spring 环境中注入
        // 这里简化处理，实际使用时需要传入 ChatClient
        throw new UnsupportedOperationException(
                "DashScope provider should be created via SpringAiLLMProvider with ChatClient.Builder"
        );
    }

    /**
     * 创建 OpenAI Provider
     */
    private static LLMProvider createOpenAIProvider(Map<String, String> config) {
        String apiKey = config.get("apiKey");
        if (apiKey == null || apiKey.isEmpty()) {
            throw new IllegalArgumentException("OpenAI API key is required");
        }

        String model = config.getOrDefault("model", "gpt-3.5-turbo");
        String baseUrl = config.getOrDefault("baseUrl", "https://api.openai.com/v1");

        return OpenAiLLMProvider.builder()
                .apiKey(apiKey)
                .model(model)
                .baseUrl(baseUrl)
                .build();
    }

    /**
     * 创建 Azure OpenAI Provider
     */
    private static LLMProvider createAzureProvider(Map<String, String> config) {
        String apiKey = config.get("apiKey");
        String endpoint = config.get("endpoint");
        String deployment = config.get("deployment");

        if (apiKey == null || endpoint == null) {
            throw new IllegalArgumentException("Azure OpenAI requires apiKey and endpoint");
        }

        // Azure 使用类似 OpenAI 的 API 格式，但 base URL 不同
        String baseUrl = endpoint + "/openai/deployments/" + deployment;

        return OpenAiLLMProvider.builder()
                .apiKey(apiKey)
                .model(deployment)
                .baseUrl(baseUrl)
                .build();
    }

    /**
     * 创建 Ollama Provider
     */
    private static LLMProvider createOllamaProvider(Map<String, String> config) {
        String model = config.getOrDefault("model", "llama2");
        String baseUrl = config.getOrDefault("baseUrl", "http://localhost:11434");

        log.info("Creating Ollama provider with model: {}, baseUrl: {}", model, baseUrl);

        return OllamaLLMProvider.builder()
                .model(model)
                .baseUrl(baseUrl)
                .build();
    }

    /**
     * 创建自定义 Provider
     */
    private static LLMProvider createCustomProvider(Map<String, String> config) {
        String className = config.get("class");
        if (className == null) {
            throw new IllegalArgumentException("Custom provider requires 'class' parameter");
        }

        try {
            Class<?> clazz = Class.forName(className);
            return (LLMProvider) clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            log.error("Failed to create custom provider: {}", className, e);
            throw new RuntimeException("Failed to create custom provider: " + className, e);
        }
    }

    /**
     * 检查 Provider 是否可用
     */
    public static boolean isAvailable(ProviderType type, Map<String, String> config) {
        try {
            LLMProvider provider = create(type, config);
            return provider.isAvailable();
        } catch (Exception e) {
            log.warn("Provider {} is not available: {}", type, e.getMessage());
            return false;
        }
    }

    /**
     * 获取推荐的 Provider
     * 按优先级检查：OpenAI -> Azure -> Ollama -> DashScope
     */
    public static LLMProvider createRecommended(Map<String, String> config) {
        // 检查 OpenAI
        if (config.containsKey("openai.apiKey")) {
            Map<String, String> openaiConfig = Map.of(
                    "apiKey", config.get("openai.apiKey"),
                    "model", config.getOrDefault("openai.model", "gpt-3.5-turbo")
            );
            if (isAvailable(ProviderType.OPENAI, openaiConfig)) {
                return createOpenAIProvider(openaiConfig);
            }
        }

        // 检查 Ollama
        Map<String, String> ollamaConfig = Map.of(
                "model", config.getOrDefault("ollama.model", "llama2"),
                "baseUrl", config.getOrDefault("ollama.baseUrl", "http://localhost:11434")
        );
        if (isAvailable(ProviderType.OLLAMA, ollamaConfig)) {
            return createOllamaProvider(ollamaConfig);
        }

        throw new IllegalStateException("No available LLM provider found");
    }
}
