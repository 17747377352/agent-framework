package com.agent.core.retry;

import com.agent.llm.LLMProvider;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

/**
 * 带重试机制的 LLM Provider 包装器
 * 
 * 为 LLM 调用自动添加重试能力，支持：
 * - 超时异常重试
 * - 网络异常重试
 * - 限流异常重试
 * - 自定义重试策略
 */
@Slf4j
public class RetryableLLMProvider implements LLMProvider {

    private final LLMProvider delegate;
    private final RetryPolicy retryPolicy;

    public RetryableLLMProvider(LLMProvider delegate) {
        this(delegate, RetryPolicy.exponentialBackoff());
    }

    public RetryableLLMProvider(LLMProvider delegate, RetryPolicy retryPolicy) {
        this.delegate = delegate;
        this.retryPolicy = retryPolicy;
    }

    /**
     * 创建针对网络/超时优化的重试策略
     */
    public static RetryPolicy createLLMRetryPolicy() {
        return RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofMillis(500))
                .backoffMultiplier(2.0)
                .maxDelay(Duration.ofSeconds(10))
                .useJitter(true)
                .retryableException(isRetryableException())
                .build();
    }

    /**
     * 创建严格的重试策略（仅针对超时）
     */
    public static RetryPolicy createStrictRetryPolicy() {
        return RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofSeconds(1))
                .backoffMultiplier(1.5)
                .maxDelay(Duration.ofSeconds(5))
                .useJitter(false)
                .retryableException(e -> isTimeoutException(e))
                .build();
    }

    @Override
    public String chat(String message) {
        return retryPolicy.execute(() -> delegate.chat(message));
    }

    @Override
    public String chat(List<ChatMessage> messages) {
        return retryPolicy.execute(() -> delegate.chat(messages));
    }

    @Override
    public String chat(String message, ChatOptions options) {
        return retryPolicy.execute(() -> delegate.chat(message, options));
    }

    @Override
    public Flux<String> chatStream(String message) {
        // 流式输出需要特殊处理，暂不支持重试
        return delegate.chatStream(message);
    }

    @Override
    public Flux<String> chatStream(List<ChatMessage> messages) {
        // 流式输出需要特殊处理，暂不支持重试
        return delegate.chatStream(messages);
    }

    @Override
    public FunctionCallResponse callFunction(List<ChatMessage> messages, List<FunctionDefinition> functions) {
        return retryPolicy.execute(() -> delegate.callFunction(messages, functions));
    }

    @Override
    public List<Double> embed(String text) {
        return retryPolicy.execute(() -> delegate.embed(text));
    }

    @Override
    public List<List<Double>> embed(List<String> texts) {
        return retryPolicy.execute(() -> delegate.embed(texts));
    }

    @Override
    public String getModelName() {
        return delegate.getModelName();
    }

    @Override
    public boolean isAvailable() {
        try {
            return retryPolicy.execute(() -> delegate.isAvailable());
        } catch (Exception e) {
            return false;
        }
    }

    // ============ 辅助方法 ============

    /**
     * 判断是否为可重试异常
     */
    private static Predicate<Throwable> isRetryableException() {
        return e -> {
            // 超时异常
            if (isTimeoutException(e)) return true;
            
            // 网络异常
            String message = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
            if (message.contains("connection") || 
                message.contains("network") ||
                message.contains("socket") ||
                message.contains("reset") ||
                message.contains("refused")) {
                return true;
            }
            
            // 服务端错误（5xx）
            if (message.contains("500") || 
                message.contains("502") || 
                message.contains("503") || 
                message.contains("504")) {
                return true;
            }
            
            // 限流
            if (message.contains("rate limit") || 
                message.contains("too many") ||
                message.contains("429")) {
                return true;
            }
            
            return false;
        };
    }

    private static boolean isTimeoutException(Throwable e) {
        return e instanceof TimeoutException ||
               e instanceof SocketTimeoutException ||
               e instanceof HttpTimeoutException ||
               (e.getMessage() != null && 
                e.getMessage().toLowerCase().contains("timeout"));
    }
}
