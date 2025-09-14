package com.experimental.proxy.core.http;

import com.experimental.proxy.config.TaskProperties;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * WebFlux HTTP客户端配置
 * 提供高性能异步HTTP客户端，支持连接池和超时控制
 */
@Configuration
public class WebFluxHttpClientConfig {

    /**
     * 创建WebFlux HTTP客户端
     */
    @Bean
    public WebClient webFluxHttpClient(TaskProperties taskProperties) {
        // 配置连接池
        ConnectionProvider connectionProvider = ConnectionProvider.builder("webflux-http-pool")
                .maxConnections(taskProperties.getConcurrency().getConnectionPoolSize()) // 使用独立的连接池大小配置
                .maxIdleTime(Duration.ofSeconds(30))
                .maxLifeTime(Duration.ofMinutes(5))
                .pendingAcquireTimeout(Duration.ofSeconds(10))
                .evictInBackground(Duration.ofSeconds(120))
                .build();

        // 配置HTTP客户端
        HttpClient httpClient = HttpClient.create(connectionProvider)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 10000) // 连接超时10秒
                .responseTimeout(Duration.ofSeconds(30)) // 响应超时30秒
                .doOnConnected(conn -> 
                    conn.addHandlerLast(new ReadTimeoutHandler(30, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(30, TimeUnit.SECONDS))
                );

        // 创建WebClient
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .codecs(configurer -> {
                    // 配置编解码器缓冲区大小
                    configurer.defaultCodecs().maxInMemorySize(10 * 1024 * 1024); // 10MB
                })
                .build();
    }

}
