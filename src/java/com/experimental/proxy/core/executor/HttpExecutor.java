package com.experimental.proxy.core.executor;

public interface HttpExecutor {
    HttpResponseData execute(HttpRequestData request) throws Exception;
}


