package com.experimental.proxy.api;

import com.experimental.proxy.api.dto.SubmitTaskRequest;
import com.experimental.proxy.core.service.TaskService;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/tasks")
public class TaskController {
    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> submit(@Validated @RequestBody SubmitTaskRequest req) {
        String taskId = taskService.submit(req);
        return ResponseEntity.ok(Map.of("taskId", taskId));
    }

    @GetMapping("/{taskId}")
    public ResponseEntity<?> get(@PathVariable String taskId) {
        var data = taskService.get(taskId);
        if (data == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(data);
    }

    @PostMapping("/{taskId}/cancel")
    public ResponseEntity<Map<String, Object>> cancel(@PathVariable String taskId) {
        var result = new HashMap<String, Object>();
        boolean ok = taskService.cancel(taskId);
        result.put("cancelled", ok);
        if (ok) {
            return ResponseEntity.ok(result);
        } else {
            return ResponseEntity.status(409).body(result);
        }
    }
}


