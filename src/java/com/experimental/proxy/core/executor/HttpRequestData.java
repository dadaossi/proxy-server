package com.experimental.proxy.core.executor;

import java.util.Map;

public class HttpRequestData {
    private String method;
    private String url;
    private Map<String, String> headers;
    private Map<String, String> query;
    private String body; // JSON string
    private long timeoutMs;

    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public Map<String, String> getHeaders() { return headers; }
    public void setHeaders(Map<String, String> headers) { this.headers = headers; }
    public Map<String, String> getQuery() { return query; }
    public void setQuery(Map<String, String> query) { this.query = query; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public long getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(long timeoutMs) { this.timeoutMs = timeoutMs; }
}


