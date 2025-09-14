package com.experimental.proxy.config;

import com.experimental.proxy.core.executor.AsyncHttpExecutor;
import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.http.ApacheHttpExecutor;
import com.experimental.proxy.core.http.OkHttpExecutor;
import com.experimental.proxy.core.http.WebClientExecutor;
import com.experimental.proxy.core.http.WebFluxHttpExecutor;
import com.experimental.proxy.core.http.HttpRequestLimiter;
import okhttp3.OkHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class HttpExecutorConfig {

    @Bean
    public WebClient webClient() {
        return WebClient.builder()
                .build();
    }

    @Bean
    public OkHttpClient okHttpClient() {
        return new OkHttpClient.Builder()
                .build();
    }

    @Bean
    public CloseableHttpClient apacheClient() {
        return HttpClients.custom().build();
    }

    @Bean
    public HttpExecutor httpExecutor(@Value("${http.executor:webflux}") String kind,
                                     WebClient webClient,
                                     OkHttpClient okHttpClient,
                                     CloseableHttpClient apacheClient,
                                     WebFluxHttpExecutor webFluxHttpExecutor) {
        switch (kind.toLowerCase()) {
            case "okhttp":
                return new OkHttpExecutor(okHttpClient);
            case "apache":
                return new ApacheHttpExecutor(apacheClient);
            case "webclient":
                return new WebClientExecutor(webClient);
            case "webflux":
            default:
                return webFluxHttpExecutor;
        }
    }
    
    @Bean
    public AsyncHttpExecutor asyncHttpExecutor(@Value("${http.executor:webflux}") String kind,
                                              WebFluxHttpExecutor webFluxHttpExecutor) {
        switch (kind.toLowerCase()) {
            case "webflux":
                return webFluxHttpExecutor;
            default:
                // 其他执行器不支持异步，返回一个不支持异步的实现
                return new AsyncHttpExecutor() {
                    @Override
                    public java.util.concurrent.CompletableFuture<com.experimental.proxy.core.executor.HttpResponseData> executeAsync(com.experimental.proxy.core.executor.HttpRequestData request) {
                        throw new UnsupportedOperationException("Async execution not supported for " + kind + " executor");
                    }
                    
                    @Override
                    public String getExecutorType() {
                        return kind.toUpperCase();
                    }
                    
                    @Override
                    public ExecutorStats getStats() {
                        return new ExecutorStats() {
                            @Override
                            public int getActiveRequests() { return 0; }
                            @Override
                            public int getTotalRequests() { return 0; }
                            @Override
                            public int getRejectedRequests() { return 0; }
                            @Override
                            public int getAvailablePermits() { return 0; }
                            @Override
                            public int getMaxConcurrentRequests() { return 0; }
                            @Override
                            public double getUtilizationRate() { return 0.0; }
                        };
                    }
                };
        }
    }
}


