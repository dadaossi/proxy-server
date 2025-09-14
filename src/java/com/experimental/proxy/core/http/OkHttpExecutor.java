package com.experimental.proxy.core.http;

import com.experimental.proxy.core.executor.HttpExecutor;
import com.experimental.proxy.core.executor.HttpRequestData;
import com.experimental.proxy.core.executor.HttpResponseData;
import okhttp3.*;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class OkHttpExecutor implements HttpExecutor {
    private final OkHttpClient client;

    public OkHttpExecutor(OkHttpClient client) {
        this.client = client;
    }

    @Override
    public HttpResponseData execute(HttpRequestData r) throws IOException {
        HttpUrl base = HttpUrl.get(r.getUrl());
        HttpUrl.Builder urlBuilder = base.newBuilder();
        if (r.getQuery() != null) {
            r.getQuery().forEach(urlBuilder::addQueryParameter);
        }
        Request.Builder builder = new Request.Builder().url(urlBuilder.build());
        if (r.getHeaders() != null) {
            r.getHeaders().forEach(builder::addHeader);
        }
        RequestBody body = null;
        if (r.getBody() != null) {
            MediaType json = MediaType.get("application/json; charset=utf-8");
            body = RequestBody.create(json, r.getBody());
        }
        String method = r.getMethod().toUpperCase();
        switch (method) {
            case "GET": builder.get(); break;
            case "POST": builder.post(body != null ? body : RequestBody.create((MediaType) null, new byte[0])); break;
            case "PUT": builder.put(body != null ? body : RequestBody.create((MediaType) null, new byte[0])); break;
            case "DELETE": if (body != null) builder.delete(body); else builder.delete(); break;
            case "PATCH": builder.patch(body != null ? body : RequestBody.create((MediaType) null, new byte[0])); break;
            case "HEAD": builder.head(); break;
            default: builder.method(method, body); break;
        }
        OkHttpClient withTimeout = client.newBuilder()
                .callTimeout(r.getTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();
        try (Response response = withTimeout.newCall(builder.build()).execute()) {
            String respBody = response.body() != null ? response.body().string() : "";
            return new HttpResponseData(response.code(), respBody);
        }
    }
}


