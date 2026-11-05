package org.example.notify;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
@RequestMapping("/notifications")
public class NotificationServer {
    private final NotificationService service;
    private final int batchSize;
    private final int visibility;

    public NotificationServer(NotificationService service,
            @Value("${notifications.batch-size}") int batchSize,
            @Value("${notifications.visibility-seconds}") int visibility) {
        this.service = service; this.batchSize = batchSize; this.visibility = visibility;
    }

    public static void main(String[] args) { SpringApplication.run(NotificationServer.class, args); }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody NotificationService.Notice notice) throws Exception {
        return ResponseEntity.accepted().body(service.enqueue(notice));
    }

    @PostMapping("/dispatch")
    public Map<String, Integer> dispatch() throws Exception {
        return Map.of("published", service.drain(batchSize, visibility));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> badInput(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
    }

    @ExceptionHandler(InfraiClient.ApiError.class)
    public ResponseEntity<?> rejected(InfraiClient.ApiError error) {
        int status = error.status >= 400 && error.status < 500 ? error.status : 502;
        return ResponseEntity.status(status).body(Map.of("code", error.code, "error", error.getMessage()));
    }
}
