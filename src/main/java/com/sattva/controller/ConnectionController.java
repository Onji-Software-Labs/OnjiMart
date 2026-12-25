package com.sattva.controller;

import com.sattva.model.Connection;
import com.sattva.exception.ForbiddenException;
import com.sattva.util.SecurityUtil;
import com.sattva.service.impl.ConnectionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
//Added newly
@CrossOrigin
@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    @Autowired
    private ConnectionService service;

    // Create a connection request and capture who initiated it
    @PostMapping("/connect")
    public Connection connect(@RequestParam String retailerId, @RequestParam String supplierId,@RequestParam String initiatedBy) {
        String side = side(retailerId, supplierId);
        if (!side.equalsIgnoreCase(initiatedBy)) throw new ForbiddenException("Request sender must match your account.");
        return service.connect(retailerId, supplierId, side);
    }

    @DeleteMapping("/cancel")
    public void cancel(@RequestParam String retailerId, @RequestParam String supplierId) {
        service.cancel(retailerId, supplierId, side(retailerId, supplierId));
    }

    @GetMapping("/status")
    public Optional<Connection> status(@RequestParam String retailerId, @RequestParam String supplierId) {
        side(retailerId, supplierId);
        return service.getStatus(retailerId, supplierId);
    }

    // Endpoint to accept a connection request (from supplier side)
    @PostMapping("/accept")
    public ResponseEntity<Connection> accept(@RequestParam String retailerId, @RequestParam String supplierId) {
        return service.accept(retailerId, supplierId, side(retailerId, supplierId))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // Endpoint to reject a connection request (from supplier side)
    @PostMapping("/reject")
    public ResponseEntity<Connection> rejectConnection(@RequestParam String retailerId, @RequestParam String supplierId){
       return service.rejectConnection(retailerId, supplierId, side(retailerId, supplierId))
               .map(ResponseEntity::ok)
               .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // Fetch all pending connection requests for a supplier (notifications)
    @GetMapping("/supplier/{supplierId}/requests")
        public ResponseEntity<List<Connection>> getPendingRequests(@PathVariable String supplierId) {
            SecurityUtil.requireOwner(supplierId);
            return ResponseEntity.ok(service.getPendingRequests(supplierId));
    }

    // Fetch all pending connection requests for a retailer (notifications)
    @GetMapping("/retailer/{retailerId}/requests")
    public ResponseEntity<List<Connection>> getPendingRequestsForRetailer(
            @PathVariable String retailerId) {

        SecurityUtil.requireOwner(retailerId);
        return ResponseEntity.ok(
                service.getPendingRequestsForRetailer(retailerId)
        );
    }

    // endpoint to view all connection records
    private static String side(String retailerId, String supplierId) {
        String id = SecurityUtil.requireUserId();
        if (id.equals(retailerId)) return "RETAILER";
        if (id.equals(supplierId)) return "SUPPLIER";
        throw new ForbiddenException("This connection belongs to another account.");
    }
}
