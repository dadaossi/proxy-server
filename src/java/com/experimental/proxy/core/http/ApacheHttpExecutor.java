package com.experimental.proxy.core.http;

import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.executor.HttpResponseData;
import com.experimental.proxy.core.executor.HttpRequestData;
import org.apache.hc.client5.http.classic.methods.*;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

public class ApacheHttpExecutor implements HttpExecutor {
    private final CloseableHttpClient client;

    public ApacheHttpExecutor(CloseableHttpClient client) {
        this.client = client;
    }

    @Override
    public HttpResponseData execute(HttpRequestData r) throws IOException {
        String url = r.getUrl();
        if (r.getQuery() != null && !r.getQuery().isEmpty()) {
            StringBuilder sb = new StringBuilder(url);
            sb.append(url.contains("?") ? "&" : "?");
            boolean first = true;
            for (Map.Entry<String, String> e : r.getQuery().entrySet()) {
                if (!first) sb.append('&');
                sb.append(e.getKey()).append('=').append(e.getValue());
                first = false;
            }
            url = sb.toString();
        }

        HttpUriRequestBase request;
        switch (r.getMethod().toUpperCase()) {
            case "GET": request = new HttpGet(url); break;
            case "POST": request = new HttpPost(url); break;
            case "PUT": request = new HttpPut(url); break;
            case "DELETE": request = new HttpDelete(url); break;
            default: request = new HttpUriRequestBase(r.getMethod().toUpperCase(), URI.create(url)); break;
        }

        if (r.getHeaders() != null) {
            r.getHeaders().forEach(request::addHeader);
        }
        if (r.getBody() != null) {
            if (request instanceof HttpPost) {
                ((HttpPost) request).setEntity(new StringEntity(r.getBody(), ContentType.APPLICATION_JSON));
            } else if (request instanceof HttpPut) {
                ((HttpPut) request).setEntity(new StringEntity(r.getBody(), ContentType.APPLICATION_JSON));
            }
        }

        RequestConfig config = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofMilliseconds(r.getTimeoutMs()))
                .setConnectTimeout(Timeout.ofMilliseconds(r.getTimeoutMs()))
                .setResponseTimeout(Timeout.ofMilliseconds(r.getTimeoutMs()))
                .build();
        request.setConfig(config);

        return client.execute(request, response -> new HttpResponseData(response.getCode(),
                response.getEntity() == null ? "" : new String(response.getEntity().getContent().readAllBytes())));
    }
}


