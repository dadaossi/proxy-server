package com.experimental.proxy.core.executor;

public class HttpResponseData {
    private int statusCode;
    private String body;

    public HttpResponseData() {}
    public HttpResponseData(int statusCode, String body) {
        this.statusCode = statusCode;
        this.body = body;
    }

    public int getStatusCode() { return statusCode; }
    public void setStatusCode(int statusCode) { this.statusCode = statusCode; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
}


