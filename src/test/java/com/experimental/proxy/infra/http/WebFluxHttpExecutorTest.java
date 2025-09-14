package com.experimental.proxy.core.http;

import com.experimental.proxy.core.executor.HttpRequestData;
import com.experimental.proxy.core.executor.HttpResponseData;
import com.experimental.proxy.config.TaskProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;

/**
 * WebFlux HTTP执行器测试
 */
@SpringBootTest
@TestPropertySource(properties = {
    "http.executor=webflux",
    "task.concurrency.httpWorkers=10"
})
public class WebFluxHttpExecutorTest {
    
    @Autowired
    private WebFluxHttpExecutor webFluxHttpExecutor;
    
    @Autowired
    private HttpRequestLimiter requestLimiter;
    
    @Test
    public void testHttpRequestLimiter() {
        // 测试请求限流器
        assertNotNull(requestLimiter);
        assertTrue(requestLimiter.getMaxConcurrentRequests() > 0);
        assertEquals(10, requestLimiter.getMaxConcurrentRequests());
    }
    
    @Test
    public void testWebFluxHttpExecutor() {
        // 测试WebFlux执行器
        assertNotNull(webFluxHttpExecutor);
        
        // 测试统计信息
        WebFluxHttpExecutor.ExecutorStats stats = webFluxHttpExecutor.getStats();
        assertNotNull(stats);
        assertTrue(stats.getMaxConcurrentRequests() > 0);
    }
    
    @Test
    public void testHttpRequestExecution() throws Exception {
        // 创建测试请求
        HttpRequestData request = new HttpRequestData();
        request.setMethod("GET");
        request.setUrl("https://httpbin.org/get");
        request.setTimeoutMs(10000);
        
        // 执行请求
        HttpResponseData response = webFluxHttpExecutor.execute(request);
        
        // 验证响应
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("httpbin.org"));
    }
    
    @Test
    public void testRequestLimiterAcquisition() {
        // 测试请求许可获取
        int initialActive = requestLimiter.getActiveRequests();
        int initialTotal = requestLimiter.getTotalRequests();
        
        // 尝试获取许可
        boolean acquired = requestLimiter.tryAcquire();
        assertTrue(acquired);
        
        // 验证统计信息更新
        assertEquals(initialActive + 1, requestLimiter.getActiveRequests());
        assertEquals(initialTotal + 1, requestLimiter.getTotalRequests());
        
        // 释放许可
        requestLimiter.release();
        assertEquals(initialActive, requestLimiter.getActiveRequests());
    }
}
