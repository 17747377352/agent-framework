package com.agent.core.retry;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 重试策略
 * 
 * 支持：
 * - 固定间隔重试
 * - 指数退避
 * - 随机抖动
 * - 条件重试
 */
@Data
@Builder
@Slf4j
public class RetryPolicy {

    @Builder.Default
    private int maxAttempts = 3;

    @Builder.Default
    private Duration initialDelay = Duration.ofMillis(1000);

    @Builder.Default
    private double backoffMultiplier = 2.0;

    @Builder.Default
    private Duration maxDelay = Duration.ofSeconds(60);

    @Builder.Default
    private boolean useJitter = true;

    @Builder.Default
    private double jitterFactor = 0.1;

    private Predicate<Throwable> retryableException;

    private final Random random = new Random();

    /**
     * 默认重试策略
     */
    public static RetryPolicy defaults() {
        return RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofMillis(1000))
                .backoffMultiplier(2.0)
                .maxDelay(Duration.ofSeconds(30))
                .useJitter(true)
                .retryableException(e -> true)
                .build();
    }

    /**
     * 指数退避策略
     */
    public static RetryPolicy exponentialBackoff() {
        return RetryPolicy.builder()
                .maxAttempts(5)
                .initialDelay(Duration.ofMillis(1000))
                .backoffMultiplier(2.0)
                .maxDelay(Duration.ofSeconds(60))
                .useJitter(true)
                .build();
    }

    /**
     * 固定间隔策略
     */
    public static RetryPolicy fixedDelay() {
        return RetryPolicy.builder()
                .maxAttempts(3)
                .initialDelay(Duration.ofSeconds(2))
                .backoffMultiplier(1.0)
                .useJitter(false)
                .build();
    }

    /**
     * 执行带重试的操作
     */
    public <T> T execute(Supplier<T> operation) throws RetryExhaustedException {
        return execute(operation, null);
    }

    /**
     * 执行带重试的操作（带监听）
     */
    public <T> T execute(Supplier<T> operation, RetryListener<T> listener) throws RetryExhaustedException {
        List<Throwable> exceptions = new ArrayList<>();
        Duration currentDelay = initialDelay;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                log.debug("Executing attempt {}/{}", attempt, maxAttempts);
                
                T result = operation.get();
                
                if (listener != null) {
                    listener.onSuccess(attempt, result);
                }
                
                return result;
                
            } catch (Exception e) {
                Throwable cause = e instanceof RuntimeException ? e.getCause() : e;
                if (cause == null) cause = e;
                
                exceptions.add(cause);
                
                // 检查是否应该重试
                if (attempt == maxAttempts || !shouldRetry(cause)) {
                    log.error("Operation failed after {} attempts", attempt);
                    if (listener != null) {
                        listener.onExhausted(attempt, exceptions);
                    }
                    throw new RetryExhaustedException(
                            "Operation failed after " + attempt + " attempts", 
                            exceptions
                    );
                }
                
                log.warn("Attempt {}/{} failed: {}, retrying in {} ms", 
                        attempt, maxAttempts, cause.getMessage(), currentDelay.toMillis());
                
                if (listener != null) {
                    listener.onRetry(attempt, cause, currentDelay);
                }
                
                // 等待后重试
                try {
                    Thread.sleep(currentDelay.toMillis());
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RetryExhaustedException("Retry interrupted", exceptions);
                }
                
                // 计算下一次延迟
                currentDelay = calculateNextDelay(currentDelay);
            }
        }
        
        throw new RetryExhaustedException("Unexpected end of retry loop", exceptions);
    }

    /**
     * 异步执行带重试的操作
     */
    public <T> RetryFuture<T> executeAsync(Supplier<T> operation) {
        return executeAsync(operation, null);
    }

    /**
     * 异步执行带重试的操作（带监听）
     */
    public <T> RetryFuture<T> executeAsync(Supplier<T> operation, RetryListener<T> listener) {
        RetryFuture<T> future = new RetryFuture<>();
        
        Thread retryThread = new Thread(() -> {
            try {
                T result = execute(operation, listener);
                future.complete(result);
            } catch (RetryExhaustedException e) {
                future.completeExceptionally(e);
            }
        });
        
        retryThread.setDaemon(true);
        retryThread.setName("retry-thread-" + System.currentTimeMillis());
        retryThread.start();
        
        return future;
    }

    /**
     * 检查是否应该重试
     */
    private boolean shouldRetry(Throwable exception) {
        if (retryableException == null) {
            return true;
        }
        return retryableException.test(exception);
    }

    /**
     * 计算下一次延迟
     */
    private Duration calculateNextDelay(Duration currentDelay) {
        long nextMillis = (long) (currentDelay.toMillis() * backoffMultiplier);
        
        // 添加抖动
        if (useJitter) {
            double jitter = 1.0 + (random.nextDouble() - 0.5) * 2 * jitterFactor;
            nextMillis = (long) (nextMillis * jitter);
        }
        
        // 限制最大延迟
        nextMillis = Math.min(nextMillis, maxDelay.toMillis());
        
        return Duration.ofMillis(nextMillis);
    }

    // ============ 监听器接口 ============

    public interface RetryListener<T> {
        void onRetry(int attempt, Throwable exception, Duration nextDelay);
        void onSuccess(int attempt, T result);
        void onExhausted(int attempts, List<Throwable> exceptions);
    }

    // ============ 异常类 ============

    public static class RetryExhaustedException extends RuntimeException {
        private final List<Throwable> exceptions;

        public RetryExhaustedException(String message, List<Throwable> exceptions) {
            super(message, exceptions.isEmpty() ? null : exceptions.get(exceptions.size() - 1));
            this.exceptions = exceptions;
        }

        public List<Throwable> getExceptions() {
            return exceptions;
        }
    }

    // ============ Future 类 ============

    public static class RetryFuture<T> {
        private volatile T result;
        private volatile Throwable exception;
        private volatile boolean done;
        private final Object lock = new Object();
        private final List<SuccessCallback<T>> successCallbacks = new ArrayList<>();
        private final List<ErrorCallback> errorCallbacks = new ArrayList<>();

        public void complete(T result) {
            synchronized (lock) {
                if (done) return;
                this.result = result;
                this.done = true;
                lock.notifyAll();
                
                for (SuccessCallback<T> callback : successCallbacks) {
                    try {
                        callback.onSuccess(result);
                    } catch (Exception e) {
                        log.error("Success callback error", e);
                    }
                }
            }
        }

        public void completeExceptionally(Throwable exception) {
            synchronized (lock) {
                if (done) return;
                this.exception = exception;
                this.done = true;
                lock.notifyAll();
                
                for (ErrorCallback callback : errorCallbacks) {
                    try {
                        callback.onError(exception);
                    } catch (Exception e) {
                        log.error("Error callback error", e);
                    }
                }
            }
        }

        public T get() throws RetryExhaustedException {
            synchronized (lock) {
                while (!done) {
                    try {
                        lock.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RetryExhaustedException("Wait interrupted", List.of(e));
                    }
                }
                
                if (exception != null) {
                    if (exception instanceof RetryExhaustedException) {
                        throw (RetryExhaustedException) exception;
                    }
                    throw new RetryExhaustedException(exception.getMessage(), List.of(exception));
                }
                
                return result;
            }
        }

        public T get(Duration timeout) throws RetryExhaustedException {
            synchronized (lock) {
                if (!done) {
                    try {
                        lock.wait(timeout.toMillis());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RetryExhaustedException("Wait interrupted", List.of(e));
                    }
                }
                
                if (!done) {
                    throw new RetryExhaustedException("Timeout waiting for result", List.of());
                }
                
                if (exception != null) {
                    if (exception instanceof RetryExhaustedException) {
                        throw (RetryExhaustedException) exception;
                    }
                    throw new RetryExhaustedException(exception.getMessage(), List.of(exception));
                }
                
                return result;
            }
        }

        public boolean isDone() {
            return done;
        }

        public void onSuccess(SuccessCallback<T> callback) {
            synchronized (lock) {
                if (done && exception == null) {
                    callback.onSuccess(result);
                } else {
                    successCallbacks.add(callback);
                }
            }
        }

        public void onError(ErrorCallback callback) {
            synchronized (lock) {
                if (done && exception != null) {
                    callback.onError(exception);
                } else {
                    errorCallbacks.add(callback);
                }
            }
        }
    }

    @FunctionalInterface
    public interface SuccessCallback<T> {
        void onSuccess(T result);
    }

    @FunctionalInterface
    public interface ErrorCallback {
        void onError(Throwable error);
    }
}
