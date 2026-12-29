package com.example.ems.gateway.web;

import com.example.ems.gateway.convert.IdlTypeConverter;
import com.example.ems.gateway.corba.CorbaDispatcher;
import com.example.ems.gateway.corba.SessionUnavailableException;
import com.example.ems.gateway.model.InvokeRequest;
import com.example.ems.gateway.model.InvokeResponse;
import com.example.ems.gateway.registry.MethodEntry;
import com.example.ems.gateway.registry.MethodManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping("/api/corba")
public class InvokeController {

    private final MethodManager methodManager;
    private final CorbaDispatcher dispatcher;

    @Autowired
    public InvokeController(MethodManager methodManager, CorbaDispatcher dispatcher) {
        this.methodManager = methodManager;
        this.dispatcher = dispatcher;
    }

    @PostMapping("/invoke")
    public ResponseEntity<InvokeResponse> invoke(@RequestBody InvokeRequest req) {
        // 1. 白名单检查
        Optional<MethodEntry> entry = methodManager.lookup(req.getMethod());
        if (entry.isEmpty()) {
            return ResponseEntity.status(405)
                    .body(InvokeResponse.fail("INVALID_METHOD",
                            "Method not allowed: " + req.getMethod(), null));
        }

        try {
            int maxIterations = req.getMaxIterations() != null ? req.getMaxIterations() : 1;
            InvokeResponse resp = dispatcher.dispatch(entry.get(), req.getParams(), maxIterations);
            return ResponseEntity.ok(resp);
        } catch (SessionUnavailableException e) {
            return ResponseEntity.status(503)
                    .body(InvokeResponse.fail("SESSION_UNAVAILABLE", e.getMessage(), null));
        } catch (IdlTypeConverter.TypeConvertException e) {
            return ResponseEntity.status(400)
                    .body(InvokeResponse.fail("TYPE_CONVERT_ERROR", e.getMessage(), e.toString()));
        }
    }

    /** 列出当前白名单中所有可调用方法名 */
    @GetMapping("/methods")
    public ResponseEntity<?> listMethods() {
        return ResponseEntity.ok(methodManager.listAll());
    }
}
