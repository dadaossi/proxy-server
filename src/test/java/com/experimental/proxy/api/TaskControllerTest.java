package com.experimental.proxy.api;

import com.experimental.proxy.core.persistence.entity.TaskEntity;
import com.experimental.proxy.core.persistence.repository.TaskRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TaskRepository taskRepository;

    @Test
    void submit_returnsTaskId() throws Exception {
        Map<String, Object> req = new HashMap<>();
        req.put("method", "POST");
        req.put("url", "https://example.com/echo");
        req.put("headers", Map.of("Content-Type", "application/json"));
        req.put("body", Map.of("x", 1));

        MvcResult result = mockMvc.perform(post("/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        @SuppressWarnings("unchecked") Map<String, Object> resp = objectMapper.readValue(json, Map.class);
        assertThat(resp.get("taskId")).isInstanceOf(String.class);
        assertThat(((String) resp.get("taskId")).length()).isGreaterThan(10);
    }

    @Test
    void submit_withSameIdempotencyKey_returnsSameTaskId() throws Exception {
        String idemp = "it-123";
        Map<String, Object> req = new HashMap<>();
        req.put("idempotencyKey", idemp);
        req.put("method", "POST");
        req.put("url", "https://example.com/echo");

        MvcResult r1 = mockMvc.perform(post("/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        String id1 = objectMapper.readTree(r1.getResponse().getContentAsString()).get("taskId").asText();

        MvcResult r2 = mockMvc.perform(post("/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        String id2 = objectMapper.readTree(r2.getResponse().getContentAsString()).get("taskId").asText();

        assertThat(id2).isEqualTo(id1);
    }

    @Test
    void submit_missingRequiredFields_returnsBadRequest() throws Exception {
        Map<String, Object> req = new HashMap<>();
        // no method, no url
        mockMvc.perform(post("/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void get_returnsTaskData() throws Exception {
        Map<String, Object> req = new HashMap<>();
        req.put("method", "GET");
        req.put("url", "https://example.com/echo");
        Map<String, Object> rb = new HashMap<>();
        rb.put("strategy", "fixed");
        rb.put("baseIntervalMs", 1000);
        rb.put("maxIntervalMs", 5000);
        rb.put("jitterFactor", 0.1);
        rb.put("maxRetryCount", 3);
        req.put("retryBackoff", rb);
        String taskId = objectMapper.readTree(
                mockMvc.perform(post("/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()
        ).get("taskId").asText();

        mockMvc.perform(get("/tasks/" + taskId))
                .andExpect(status().isOk());
    }

    @Test
    void cancel_pendingTask_returnsOk_and_nonPendingReturns409() throws Exception {
        Map<String, Object> req = new HashMap<>();
        req.put("method", "GET");
        req.put("url", "https://example.com/echo");
        String taskId = objectMapper.readTree(
                mockMvc.perform(post("/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()
        ).get("taskId").asText();

        // 立即取消，仍为 PENDING
        mockMvc.perform(post("/tasks/" + taskId + "/cancel"))
                .andExpect(status().isOk());

        // 再次取消，状态已 CANCELLED，返回 409
        mockMvc.perform(post("/tasks/" + taskId + "/cancel"))
                .andExpect(status().isConflict());
    }

    @Test
    void get_nonexistent_returns404() throws Exception {
        mockMvc.perform(get("/tasks/" + "nonexist-" + System.currentTimeMillis()))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancel_waitingRetry_returnsOk() throws Exception {
        TaskEntity t = new TaskEntity();
        String taskId = "t_test_waiting_" + System.currentTimeMillis();
        t.setTaskId(taskId);
        t.setTenantId("default");
        t.setStatus("WAITING_RETRY");
        t.setAttemptCount(1);
        t.setMaxRetryCount(5);
        t.setNextRunAt(OffsetDateTime.now().plusDays(1)); // 避免被调度器拾取
        t.setCreatedAt(OffsetDateTime.now());
        t.setUpdatedAt(OffsetDateTime.now());
        t.setRequestData("{}");
        taskRepository.save(t);

        mockMvc.perform(post("/tasks/" + taskId + "/cancel"))
                .andExpect(status().isOk());
    }
}


