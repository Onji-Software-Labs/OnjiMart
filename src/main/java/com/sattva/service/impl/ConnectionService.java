package com.sattva.service.impl;

import com.sattva.enums.ConnectionStatus;
import com.sattva.exception.ConflictException;
import com.sattva.exception.ForbiddenException;
import com.sattva.exception.ResourceNotFoundException;
import com.sattva.model.Connection;
import com.sattva.repository.ConnectionRepository;
import com.sattva.repository.RetailerRepository;
import com.sattva.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class ConnectionService {
    private final ConnectionRepository repo;
    private final RetailerRepository retailers;
    private final SupplierRepository suppliers;

    public ConnectionService(ConnectionRepository repo, RetailerRepository retailers, SupplierRepository suppliers) {
        this.repo = repo;
        this.retailers = retailers;
        this.suppliers = suppliers;
    }

    private void lockPair(String retailerId, String supplierId) {
        // Serializes requests even before a connection row exists.
        retailers.findForUpdate(retailerId).orElseThrow(() -> new ResourceNotFoundException("Retailer not found."));
        if (!suppliers.existsById(supplierId)) throw new ResourceNotFoundException("Supplier not found.");
    }

    @Transactional
    public Connection connect(String retailerId, String supplierId, String initiatedBy) {
        lockPair(retailerId, supplierId);
        Connection conn = getStatus(retailerId, supplierId).orElseGet(Connection::new);
        if (conn.getStatus() == ConnectionStatus.ACCEPTED) return conn;
        if (conn.getStatus() == ConnectionStatus.PENDING) {
            if (!initiatedBy.equals(conn.getInitiatedBy())) {
                throw new ConflictException("A request is already waiting. Accept it instead.");
            }
            return conn;
        }
        conn.setRetailerId(retailerId);
        conn.setSupplierId(supplierId);
        conn.setInitiatedBy(initiatedBy);
        conn.setCreatedAt(LocalDateTime.now());
        conn.setStatus(ConnectionStatus.PENDING);
        return repo.save(conn);
    }

    @Transactional
    public void cancel(String retailerId, String supplierId, String side) {
        lockPair(retailerId, supplierId);
        getStatus(retailerId, supplierId).ifPresent(conn -> {
            if (conn.getStatus() == ConnectionStatus.CANCELLED) return;
            if (conn.getStatus() != ConnectionStatus.PENDING) throw new ConflictException("Only pending requests can be cancelled.");
            if (!side.equals(conn.getInitiatedBy())) throw new ForbiddenException("Only the sender can cancel a request.");
            conn.setStatus(ConnectionStatus.CANCELLED);
        });
    }

    public Optional<Connection> getStatus(String retailerId, String supplierId) {
        return repo.findFirstByRetailerIdAndSupplierIdOrderByIdDesc(retailerId, supplierId);
    }

    @Transactional
    public Optional<Connection> accept(String retailerId, String supplierId, String side) {
        return decide(retailerId, supplierId, side, ConnectionStatus.ACCEPTED);
    }

    @Transactional
    public Optional<Connection> rejectConnection(String retailerId, String supplierId, String side) {
        return decide(retailerId, supplierId, side, ConnectionStatus.CANCELLED);
    }

    private Optional<Connection> decide(String retailerId, String supplierId, String side, ConnectionStatus status) {
        lockPair(retailerId, supplierId);
        return getStatus(retailerId, supplierId).map(conn -> {
            if (side.equals(conn.getInitiatedBy())) throw new ForbiddenException("Only the recipient can decide on a request.");
            if (conn.getStatus() == status) return conn;
            if (conn.getStatus() != ConnectionStatus.PENDING) throw new ConflictException("This request is no longer pending.");
            conn.setStatus(status);
            return conn;
        });
    }

    public List<Connection> getPendingRequests(String supplierId) {
        return repo.findBySupplierIdAndStatusAndInitiatedBy(supplierId, ConnectionStatus.PENDING, "RETAILER");
    }

    public List<Connection> getPendingRequestsForRetailer(String retailerId) {
        return repo.findByRetailerIdAndStatusAndInitiatedBy(retailerId, ConnectionStatus.PENDING, "SUPPLIER");
    }

    public List<Connection> getAllConnections(String retailerId, String supplierId) {
        return repo.findAllByRetailerIdAndSupplierId(retailerId, supplierId);
    }
}
