package com.experimental.proxy.core.http;

import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.executor.HttpRequestData;
import com.experimental.proxy.core.executor.HttpResponseData;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

public class WebClientExecutor implements HttpExecutor {
    private final WebClient webClient;

    public WebClientExecutor(WebClient webClient) {
        this.webClient = webClient;
    }

    @Override
    public HttpResponseData execute(HttpRequestData r) {
        WebClient.RequestBodySpec spec = webClient
                .method(org.springframework.http.HttpMethod.valueOf(r.getMethod()))
                .uri(uriBuilder -> {
                    uriBuilder = uriBuilder.path(r.getUrl());
                    if (r.getQuery() != null) {
                        r.getQuery().forEach(uriBuilder::queryParam);
                    }
                    return uriBuilder.build();
                })
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);

        if (r.getHeaders() != null) {
            r.getHeaders().forEach(spec::header);
        }

        if (r.getBody() != null) {
            spec = spec.contentType(MediaType.APPLICATION_JSON);
        }

        String body = (r.getBody() == null ? "" : r.getBody());

        String resp = spec
                .body(r.getBody() == null ? BodyInserters.empty() : BodyInserters.fromValue(body))
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofMillis(Math.max(1, r.getTimeoutMs())))
                .block();

        return new HttpResponseData(200, resp);
    }
}


