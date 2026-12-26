package com.sattva.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import com.sattva.enums.OrderStatus;
import com.sattva.exception.ConflictException;
import com.sattva.exception.ForbiddenException;
import com.sattva.exception.InvalidInputException;
import java.util.stream.Collectors;

import com.sattva.dto.NotificationsDTO;
import com.sattva.service.NotificationsService;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.sattva.dto.InvoiceDTO;
import com.sattva.enums.InvoiceStatus;
import com.sattva.exception.ResourceNotFoundException;
import com.sattva.model.Invoice;
import com.sattva.model.InvoiceOrderItem;
import com.sattva.model.Order;
import com.sattva.model.OrderItem;
import com.sattva.repository.InvoiceRepository;
import com.sattva.repository.OrderRepository;
import com.sattva.service.InvoiceService;
import com.sattva.util.SecurityUtil;

import jakarta.transaction.Transactional;

@Service
public class InvoiceServiceImpl implements InvoiceService {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private ModelMapper modelMapper;

    @Autowired
    private NotificationsService notificationsService;

    @Transactional
    @Override
    public InvoiceDTO generateInvoice(String supplierId, String orderId, Double deliveryCharge) {

        // Fetch order
        Order order = orderRepository.findForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + orderId));

        if (!Objects.equals(order.getSupplier().getId(), supplierId)) {
            throw new ForbiddenException("Only the assigned supplier can issue an invoice.");
        }
        if (order.getStatus() != OrderStatus.COMPLETED) {
            throw new ConflictException("Mark the order delivered before issuing its invoice.");
        }
        var existing = invoiceRepository.findForOrder(orderId);
        if (!existing.isEmpty()) return toDTO(existing.get(0));
        if (deliveryCharge != null && (!Double.isFinite(deliveryCharge) || deliveryCharge < 0)) {
            throw new InvalidInputException("Delivery charge must be non-negative.");
        }

        Invoice invoice = new Invoice();
        invoice.setSupplier(order.getSupplier()); // ✅ use order
        invoice.setRetailer(order.getRetailer());
        invoice.setShop(order.getShop());
        invoice.setInvoiceDate(LocalDateTime.now());
        String supplierName = order.getSupplier().getBusinesses().stream().findFirst()
                .map(business -> business.getName()).orElse("Supplier");
        invoice.setSupplierBusinessName(supplierName);

        // Create invoice items (ONLY fulfilled items)
        List<InvoiceOrderItem> invoiceOrderItems = order.getItems().stream()
                .filter(item -> item.isFulfilled() && item.getFulfilledQuantity() > 0)
                .map(orderItem -> {
                    InvoiceOrderItem item = new InvoiceOrderItem();
                    item.setOrderItem(orderItem);
                    item.setUnitPrice(orderItem.getUnitPrice());
                    item.setQuantity(orderItem.getFulfilledQuantity());
                    item.setTotalPrice(money(BigDecimal.valueOf(orderItem.getUnitPrice())
                            .multiply(BigDecimal.valueOf(orderItem.getFulfilledQuantity()))));
                    item.setInvoice(invoice);
                    return item;
                })
                .collect(Collectors.toList());

        // Edge case: no fulfilled items
        if (invoiceOrderItems.isEmpty()) {
            throw new ConflictException("There are no fulfilled items to invoice.");
        }

        BigDecimal total = invoiceOrderItems.stream()
                .map(line -> BigDecimal.valueOf(line.getTotalPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (deliveryCharge != null) {
            double roundedCharge = money(BigDecimal.valueOf(deliveryCharge));
            invoice.setDeliveryCharge(roundedCharge);
            total = total.add(BigDecimal.valueOf(roundedCharge));
        }

        // Set final values
        invoice.setInvoiceOrderItems(invoiceOrderItems);
        invoice.setGrandTotal(money(total));
        invoice.setStatus(InvoiceStatus.GENERATED);
        invoice.setModifiedUserId(SecurityUtil.getCurrentUserId());

        // Save
        invoiceRepository.saveAndFlush(invoice);

        NotificationsDTO notificationData = NotificationsDTO.builder()
                .retailerId(order.getRetailer().getId())
                .supplierId(order.getSupplier().getId())
                .orderId(order.getId())
                .invoiceId(invoice.getId())
                .status(order.getStatus())
                .notificationText("Your invoice is available from " + supplierName)
                .createdAt(LocalDateTime.now())
                .build();

        notificationsService.createNotifications(notificationData);

        return toDTO(invoice);
    }

    private InvoiceDTO toDTO(Invoice invoice) {
        InvoiceDTO dto = modelMapper.map(invoice, InvoiceDTO.class);
        dto.setTotalPrice(invoice.getGrandTotal());
        var items = invoice.getInvoiceOrderItems();
        if (items != null && dto.getInvoiceOrderItems() != null) {
            for (int i = 0; i < items.size(); i++) {
                var product = items.get(i).getOrderItem().getProduct();
                if (product != null) {
                    dto.getInvoiceOrderItems().get(i).setProductId(product.getProductId());
                    dto.getInvoiceOrderItems().get(i).setProductName(product.getName());
                }
            }
        }
        return dto;
    }

    private static double money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    @Override
    @Transactional
    public List<InvoiceDTO> getInvoicesForSupplier(String supplierId) {
        List<Invoice> invoices = invoiceRepository.findBySupplier_Id(supplierId);
        return invoices.stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public InvoiceDTO viewInvoice(String invoiceId, String actorId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with ID: " + invoiceId));
        if (actorId == null || !(actorId.equals(invoice.getSupplier().getId())
                || actorId.equals(invoice.getRetailer().getId()))) {
            throw new ForbiddenException("You can only view your own invoices.");
        }
        return toDTO(invoice);
    }

    @Override
    @Transactional
    public java.util.Optional<InvoiceDTO> findInvoiceForOrder(String orderId, String actorId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        if (actorId == null || !(actorId.equals(order.getRetailer().getId())
                || actorId.equals(order.getSupplier().getId()))) {
            throw new ForbiddenException("You can only view invoices for your own orders.");
        }
        return invoiceRepository.findForOrder(orderId).stream().findFirst().map(this::toDTO);
    }

    @Override
    @Transactional
    public List<InvoiceDTO> getInvoicesForRetailer(String retailerId) {
        List<Invoice> invoices = invoiceRepository.findByRetailer_Id(retailerId);

        return invoices.stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }
}