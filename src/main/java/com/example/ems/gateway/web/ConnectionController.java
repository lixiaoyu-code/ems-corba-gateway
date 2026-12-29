package com.example.ems.gateway.web;

import com.example.ems.gateway.corba.ConnectionManager;
import com.example.ems.gateway.model.ConnectionRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/corba/connection")
public class ConnectionController {

    private final ConnectionManager connectionManager;

    @Autowired
    public ConnectionController(ConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    @PostMapping
    public ResponseEntity<?> connect(@RequestBody ConnectionRequest req) {
        try {
            connectionManager.connect(req);
            return ResponseEntity.ok(connectionManager.getStatus());
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<?> status() {
        return ResponseEntity.ok(connectionManager.getStatus());
    }

    @DeleteMapping
    public ResponseEntity<?> disconnect() {
        connectionManager.disconnect();
        return ResponseEntity.ok(connectionManager.getStatus());
    }
}
