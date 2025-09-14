package com.experimental.proxy.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import javax.validation.Valid;
import javax.validation.constraints.*;
import java.util.Map;

public class SubmitTaskRequest {
    private String idempotencyKey;
    @NotBlank
    private String method;
    @NotBlank
    private String url;
    private Map<String, String> headers;
    private Map<String, String> queryParams;
    private Object body;
    @Min(1)
    @Max(120000)
    private Long timeoutMs;
    private String callbackUrl;
    @Valid
    private RetryBackoff retryBackoff;

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public Map<String, String> getHeaders() { return headers; }
    public void setHeaders(Map<String, String> headers) { this.headers = headers; }
    public Map<String, String> getQueryParams() { return queryParams; }
    public void setQueryParams(Map<String, String> queryParams) { this.queryParams = queryParams; }
    public Object getBody() { return body; }
    public void setBody(Object body) { this.body = body; }
    public Long getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(Long timeoutMs) { this.timeoutMs = timeoutMs; }
    public String getCallbackUrl() { return callbackUrl; }
    public void setCallbackUrl(String callbackUrl) { this.callbackUrl = callbackUrl; }
    public RetryBackoff getRetryBackoff() { return retryBackoff; }
    public void setRetryBackoff(RetryBackoff retryBackoff) { this.retryBackoff = retryBackoff; }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RetryBackoff {
    @Pattern(regexp = "fixed|linear|exponential|randomJitter")
    private String strategy; // fixed|linear|exponential|randomJitter
    @NotNull @Min(1)
    private Long baseIntervalMs;
    @NotNull @Min(1)
    private Long maxIntervalMs;
    @DecimalMin("0.0") @DecimalMax("1.0")
    private Double jitterFactor; // 0..1
    @NotNull @Min(0)
    private Integer maxRetryCount;

    public String getStrategy() { return strategy; }
    public void setStrategy(String strategy) { this.strategy = strategy; }
    public Long getBaseIntervalMs() { return baseIntervalMs; }
    public void setBaseIntervalMs(Long baseIntervalMs) { this.baseIntervalMs = baseIntervalMs; }
    public Long getMaxIntervalMs() { return maxIntervalMs; }
    public void setMaxIntervalMs(Long maxIntervalMs) { this.maxIntervalMs = maxIntervalMs; }
    public Double getJitterFactor() { return jitterFactor; }
    public void setJitterFactor(Double jitterFactor) { this.jitterFactor = jitterFactor; }
    public Integer getMaxRetryCount() { return maxRetryCount; }
    public void setMaxRetryCount(Integer maxRetryCount) { this.maxRetryCount = maxRetryCount; }
    @AssertTrue(message = "maxIntervalMs must be >= baseIntervalMs")
    public boolean isRangeValid() {
        if (baseIntervalMs == null || maxIntervalMs == null) return true;
        return maxIntervalMs >= baseIntervalMs;
    }
}


}
