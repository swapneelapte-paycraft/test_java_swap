package com.paycraftsol.TA;

import tools.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api/ta")
public class TaApiController {
    private static final Logger log = LoggerFactory.getLogger(TaApiController.class);
    private final TaApiService service;

    public TaApiController(TaApiService service) {
        this.service = service;
    }

    @PostMapping("/token")
    public ResponseEntity<String> createToken() {
        TaApiService.UpstreamResponse response = service.createToken();
        return ResponseEntity.status(response.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response.body());
    }

    @PostMapping("/call/{endpoint}")
    public ResponseEntity<String> call(@PathVariable String endpoint,
                                      @RequestHeader("X-Token") String token,
                                      @RequestHeader(value = "X-SessionToken", required = false) String sessionToken,
                                      @RequestBody(required = false) JsonNode body) {
        String requestJson = body == null ? "{}" : body.toString();
        log.info("TA /call request: endpoint={}, json={}", endpoint, requestJson);

        if (!endpoint.matches("[A-Za-z0-9_.-]+")) {
            String errorJson = "{\"error\":\"Invalid TA endpoint\"}";
            log.info("TA /call response: endpoint={}, status=400, json={}", endpoint, errorJson);
            return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorJson);
        }
        TaApiService.UpstreamResponse response = service.call(endpoint, token, sessionToken, body);
        log.info("TA /call response: endpoint={}, status={}, json={}", endpoint, response.status(), response.body());
        return ResponseEntity.status(response.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(response.body());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":" + quote(exception.getMessage()) + "}");
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<String> handleConfiguration(IllegalStateException exception) {
        return ResponseEntity.status(503)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":" + quote(exception.getMessage()) + "}");
    }

    private String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
