package com.sattva.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;

import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.sattva.dto.CreateOrderRequestDTO;
import com.sattva.dto.EditOrderItemRequestDTO;
import com.sattva.dto.EditOrderRequestDTO;
import com.sattva.dto.OrderDTO;
import com.sattva.dto.OrderItemDTO;
import com.sattva.enums.OrderItemStatus;
import com.sattva.enums.OrderStatus;
import com.sattva.exception.InvalidInputException;
import com.sattva.exception.ForbiddenException;
import com.sattva.exception.ConflictException;
import com.sattva.exception.ResourceNotFoundException;
import com.sattva.model.AggregateOrder;
import com.sattva.model.Cart;
import com.sattva.model.Order;
import com.sattva.model.OrderItem;
import com.sattva.model.Product;
import com.sattva.model.ProductAggregate;
import com.sattva.model.Shop;
import com.sattva.repository.AggregateOrderRepository;
import com.sattva.repository.CartRepository;
import com.sattva.repository.OrderItemRepository;
import com.sattva.repository.OrderRepository;
import com.sattva.repository.ProductRepository;
import com.sattva.service.AggregateOrderService;
import com.sattva.service.OrderService;

import jakarta.transaction.Transactional;

@Service
public class OrderServiceImpl implements OrderService {

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ConnectionService connections;

    @Autowired
    private AggregateOrderService aggregateOrderService;

    @Autowired
    private ModelMapper modelMapper;
    
    @Autowired
    AggregateOrderRepository aggregateOrderRepository;

    @Transactional
    @Override
    public OrderDTO createOrderFromCart(CreateOrderRequestDTO request, String retailerId) {
        if (request.getCartId() == null || request.getCartId().isBlank()) {
            throw new InvalidInputException("A cart is required.");
        }
        if (request.getDeliveryDate() == null || request.getDeliveryDate().isBefore(LocalDate.now())) {
            throw new InvalidInputException("Choose a valid delivery date.");
        }
        if (request.getDeliveryTimeSlot() == null || request.getDeliveryTimeSlot().isBlank()) {
            throw new InvalidInputException("Choose a delivery time slot.");
        }

        // Fetch the cart by cartId
        Cart cart = cartRepository.findForUpdate(request.getCartId())
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found with id: " + request.getCartId()));
        
        // 🔹 Step 2: Validate cart is not empty (NEW CHANGE)
        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            throw new InvalidInputException("Cart is empty"); // prevents invalid order
        }

        // Step 3: Create a new order and set its relationships
        Order order = new Order();
        order.setShop(cart.getShop()); // Set the shop from the cart
        order.setSupplier(cart.getSupplier()); // Set the supplier from the cart

        // Set the retailer from the shop
        Shop shop = cart.getShop();
        if (shop == null || shop.getRetailer() == null) {
            throw new InvalidInputException("Shop or Retailer information is missing in the cart");
        }
        if (retailerId == null || !retailerId.equals(shop.getRetailer().getId())) {
            throw new ForbiddenException("Only the retailer who owns this cart can submit it.");
        }
        if (cart.getSupplier() == null || connections.getStatus(retailerId, cart.getSupplier().getId())
                .filter(connection -> connection.getStatus() == com.sattva.enums.ConnectionStatus.ACCEPTED).isEmpty()) {
            throw new ConflictException("Connect with this supplier before placing an order.");
        }
        order.setRetailer(shop.getRetailer()); // Set retailer of the order

        // Set delivery details selected by retailer
        order.setDeliveryDate(request.getDeliveryDate());

        order.setDeliveryTimeSlot(
                request.getDeliveryTimeSlot()
        );

        // Set Order date and default status
        order.setOrderDate(LocalDateTime.now());
        order.setStatus(OrderStatus.NEW);
        order.setIsCompleted(false);

        // Step 4: Convert cart items to order items
        Set<OrderItem> orderItems = cart.getItems().stream()
                .map(cartItem -> {
                    Product product = cartItem.getProduct();
                    OrderItem orderItem = new OrderItem();
                    orderItem.setOrder(order); // Link each order item back to the order
                    orderItem.setProduct(cartItem.getProduct());
                    orderItem.setRequestedQuantity(cartItem.getQuantity());
                    orderItem.setUnitPrice(product.getPrice()); // price per item
                    orderItem.setTotalPrice(product.getPrice() * cartItem.getQuantity()); // total = price * quantity
                    orderItem.setStatus(OrderItemStatus.PENDING); // Set default status
                    return orderItem;
                })
                .collect(Collectors.toSet());

        // Add the items to the order
        order.setItems(orderItems);

        // Step 5: Save the new order and delete the cart if needed
        orderRepository.save(order);

        // Step 6: Add the order items to the aggregate order for the day
        aggregateOrderService.addToAggregate(order);

        // Optional: delete the cart after creating the order if no longer needed
        cartRepository.delete(cart);

        // Convert order to DTO and return it
        return modelMapper.map(order, OrderDTO.class);
    }

    @Override
    public List<OrderDTO> getOrdersBySupplierId(String supplierId) {
        List<Order> orders = orderRepository.findBySupplier_Id(supplierId);
        return orders.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    @Override
    public OrderItemDTO updateOrderItemStatus(String orderId, String itemId, OrderItemStatus status, String supplierId) {
        Order order = supplierOrderForUpdate(orderId, supplierId);
        OrderItem orderItem = orderItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("OrderItem not found with ID: " + itemId));

        if (!orderId.equals(orderItem.getOrder().getId())) {
            throw new ResourceNotFoundException("Order item not found.");
        }
        if (order.getStatus() != OrderStatus.NEW) throw new ConflictException("This order is already confirmed.");
        // Update the status of the item
        orderItem.setStatus(status);
        if (status == OrderItemStatus.FULFILLED) {
            orderItem.setFulfilled(true);
            orderItem.setBackordered(false);
            orderItem.setEditable(false);

            // Step 6: Remove fulfilled items from the aggregate
            aggregateOrderService.removeFromAggregate(orderItem.getOrder());
        } else if (status == OrderItemStatus.BACKORDERED) {
            orderItem.setBackordered(true);
            orderItem.setFulfilled(false);
        } else if (status == OrderItemStatus.OUT_OF_STOCK) {
            orderItem.setFulfilled(false);
            orderItem.setBackordered(false);
        }

        OrderItem updatedItem = orderItemRepository.save(orderItem);
        return convertToOrderItemDTO(updatedItem);
    }

   // Populate additional fields required by the supplier order details screen.
        private OrderItemDTO convertToOrderItemDTO(OrderItem orderItem) {

        OrderItemDTO dto = modelMapper.map(orderItem, OrderItemDTO.class);

        // Return the current stock available for this product.
        dto.setAvailableQuantity(
                orderItem.getProduct().getStockQuantity()
        );

        // Indicates whether this order item has been edited.
       dto.setEdited(orderItem.isEdited());

        return dto;
        }
   private OrderDTO convertToDTO(Order order) {

        OrderDTO dto = modelMapper.map(order, OrderDTO.class);

        dto.setItems(
        order.getItems().stream()
                .map(this::convertToOrderItemDTO)
                .collect(Collectors.toSet())
        );

        //Supplier Details
        if (order.getSupplier() != null &&
                order.getSupplier().getUser() != null) {

            if (order.getSupplier().getBusinesses() != null &&
                !order.getSupplier().getBusinesses().isEmpty()) {

                dto.setSupplierName(
                        order.getSupplier().getBusinesses().get(0).getName());
                }

            dto.setSupplierPhoneNumber(
            order.getSupplier().getUser().getPhoneNumber());
        }

        //Retailer Details
        if (order.getRetailer() != null &&
                order.getRetailer().getUser() != null) {

           if (order.getRetailer().getRetailerBusinesses() != null &&
                !order.getRetailer().getRetailerBusinesses().isEmpty()) {

                dto.setRetailerName(
                        order.getRetailer().getRetailerBusinesses().get(0).getName());
                }

            dto.setRetailerPhoneNumber(
            order.getRetailer().getUser().getPhoneNumber());
        }

        //Retailer Address
        if (order.getShop() != null) {

                String retailerAddress =
                order.getShop().getStreet() + ", " +
                order.getShop().getCity() + ", " +
                order.getShop().getState() + " - " +
                order.getShop().getPincode();

                dto.setRetailerAddress(retailerAddress);
        }
        //Total Order Items
        int totalOrderItems = order.getItems()
                .stream()
                .mapToInt(OrderItem::getRequestedQuantity)
                .sum();

        dto.setTotalOrderItems(totalOrderItems);

        //Order Summary Calculations
        double subtotal = order.getItems()
                .stream()
                .mapToDouble(OrderItem::getTotalPrice)
                .sum();

        double taxAmount = subtotal * 0.05; // GST 5%

        double grandTotal = subtotal + taxAmount;

        dto.setSubtotal(subtotal);
        dto.setTaxAmount(taxAmount);
        dto.setGrandTotal(grandTotal);


        return dto;
    }

    @Override
    @Transactional
    public OrderItemDTO fulfillOrderItem(String orderId, String itemId, Double unitPrice, Integer fulfilledQuantity, String supplierId) {
        // Step 1: Fetch the order and order item
        Order order = supplierOrderForUpdate(orderId, supplierId);
        if (order.getStatus() != OrderStatus.NEW) throw new ConflictException("This order is already confirmed.");
        OrderItem orderItem = orderItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("OrderItem not found with ID: " + itemId));

        // Step 2: Check if the item is editable
        if (!orderItem.isEditable()) {
            throw new InvalidInputException("This order item is no longer editable.");
        }

        // Step 3: Fetch the aggregate order for today's date
        LocalDate today = LocalDate.now();
        AggregateOrder aggregateOrder = aggregateOrderRepository
                .findBySupplierAndAggregateDate(order.getSupplier(), today)
                .orElseThrow(() -> new ResourceNotFoundException("Aggregate order not found for supplier: " + order.getSupplier().getId() + " for today."));

        // Step 4: Find the product aggregate for the order item
        Product product = orderItem.getProduct();
        ProductAggregate productAggregate = aggregateOrder.getProductAggregates().stream()
                .filter(pa -> pa.getProduct().getProductId().equals(product.getProductId()))
                .findFirst()
                .orElse(null); // Handle null case if not found

        // Step 5: Determine the unit price
        if (productAggregate != null && productAggregate.getUnitPrice() != null) {
            // Use the unit price from the aggregate if available
            unitPrice = productAggregate.getUnitPrice();
        } else if (unitPrice == null) {
            // Throw an exception if no unit price is available and none was provided
            throw new InvalidInputException("Unit price is not available in the aggregate data. Please provide a price to fulfill the order item.");
        }

        // Step 6: Update the order item with the fulfilled quantity, unit price, and total price
        if (fulfilledQuantity != null) {
            orderItem.setFulfilledQuantity(fulfilledQuantity);
        } else {
            orderItem.setFulfilledQuantity(orderItem.getRequestedQuantity());
        }

        orderItem.setUnitPrice(unitPrice);
        orderItem.setTotalPrice(unitPrice * orderItem.getFulfilledQuantity());

        // Step 7: Mark the item as fulfilled and not editable
        orderItem.setFulfilled(true);
        orderItem.setEditable(false);

        // Step 8: Save the updated order item
        OrderItem updatedItem = orderItemRepository.save(orderItem);

        // Step 9: Update the aggregate order quantity if product aggregate exists
        if (productAggregate != null) {
            productAggregate.setTotalQuantity(productAggregate.getTotalQuantity() - orderItem.getRequestedQuantity());
            aggregateOrder.setDateModified(LocalDateTime.now());
            aggregateOrderRepository.save(aggregateOrder);
        }

        // Convert the order item to DTO and return
        return convertToOrderItemDTO(updatedItem);
    }

    // Fetch all retailer orders
    @Override
    public List<OrderDTO> getOrdersByRetailerId(String retailerId) {

        // Fetch orders from database
        List<Order> orders =
                orderRepository.findByRetailer_Id(retailerId);

        // Convert entities to DTOs
        return orders.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    // Fetch retailer orders by statuses
    @Override
    public List<OrderDTO> getOrdersByRetailerIdAndStatus(String retailerId,List<OrderStatus> statuses) {

        // Fetch matching orders from database
        List<Order> orders = orderRepository
                .findByRetailer_IdAndStatusIn(retailerId, statuses);

        // Convert Order entities to DTOs
        return orders.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    // Fetch retailer orders for specific supplier
    @Override
    public List<OrderDTO> getOrdersByRetailerAndSupplier(String retailerId,String supplierId) {

        // Fetch matching orders from database
        List<Order> orders = orderRepository
                .findByRetailer_IdAndSupplier_Id(
                        retailerId,
                        supplierId
                );

        // Convert Order entities to DTOs
        return orders.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    // Fetch supplier orders by statuses
    @Override
    public List<OrderDTO> getOrdersBySupplierIdAndStatus(String supplierId,List<OrderStatus> statuses) {

        // Fetch matching orders from database
        List<Order> orders = orderRepository
                .findBySupplier_IdAndStatusIn(
                        supplierId,
                        statuses
                );

        // Convert Order entities to DTOs
        return orders.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    // Fetch supplier orders for specific retailer
    @Override
    public List<OrderDTO> getOrdersBySupplierAndRetailer(String supplierId,String retailerId) {

        // Fetch matching orders from database
        List<Order> orders = orderRepository
                .findBySupplier_IdAndRetailer_Id(
                        supplierId,
                        retailerId
                );

        // Convert Order entities to DTOs
        return orders.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }


    // Fetch retailer order details by order ID
    @Override
    public OrderDTO getOrderById(String orderId, String actorId) {

        // Fetch order from database
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Order not found with ID: " + orderId
                        )
                );

        // Convert entity to DTO
        if (actorId == null || !(actorId.equals(order.getSupplier().getId()) || actorId.equals(order.getRetailer().getId()))) {
            throw new ForbiddenException("This order belongs to another account.");
        }
        return convertToDTO(order);
    }

        // Saves edited quantities and prices for all order items
        // before the supplier confirms the order.
        @Override
        @Transactional
        public OrderDTO editOrder(String orderId,
                                EditOrderRequestDTO request, String supplierId) {

        // Fetch the order
        Order order = supplierOrderForUpdate(orderId, supplierId);
        if (order.getStatus() != OrderStatus.NEW) throw new ConflictException("This order is already confirmed.");

        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new InvalidInputException("Choose at least one item to edit.");
        }

        // Update each edited order item
        for (EditOrderItemRequestDTO editedItem : request.getItems()) {

                // Fetch the order item
                OrderItem orderItem = orderItemRepository.findById(editedItem.getItemId())
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Order item not found with ID: " + editedItem.getItemId()
                                ));
                                
                // Validate that the order item belongs to the given order
                if (!orderItem.getOrder().getId().equals(orderId)) {
                        throw new InvalidInputException(
                                "Order item does not belong to the given order."
                        );
                }

                // Check if the order item is still editable
                if (!orderItem.isEditable()) {
                        throw new InvalidInputException(
                                "This order item can no longer be edited."
                        );
                }


                // Update fulfilled quantity
                if (editedItem.getFulfilledQuantity() != null) {
                int quantity = editedItem.getFulfilledQuantity();
                if (quantity < 0 || quantity > orderItem.getRequestedQuantity()) {
                    throw new InvalidInputException("Fulfilled quantity must be between zero and the requested quantity.");
                }
                orderItem.setFulfilledQuantity(quantity);
                }

                // Update unit price
                if (editedItem.getUnitPrice() != null) {
                double price = editedItem.getUnitPrice();
                if (!Double.isFinite(price) || price < 0) throw new InvalidInputException("Enter a valid non-negative price.");
                orderItem.setUnitPrice(price);
                }

                // Recalculate total price
                orderItem.setTotalPrice(
                        orderItem.getUnitPrice() * orderItem.getFulfilledQuantity()
                );

                // Mark item as edited
                orderItem.setEdited(true);

                // Save updated order item
                orderItemRepository.save(orderItem);
        }

        // Save updated order
        // orderRepository.save(order);

        // Return updated order
        return convertToDTO(order);
        }

        @Override
        @Transactional
        public OrderDTO fulfillOrder(String orderId, String supplierId) {

        // Fetch the order
        Order order = supplierOrderForUpdate(orderId, supplierId);
        if (order.getStatus() != OrderStatus.NEW) throw new ConflictException("This order is already confirmed.");

        boolean hasFulfilledItems = false;
        // A consistent lock order avoids races when two orders share inventory.
        var items = order.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getProductId())).toList();
        for (OrderItem item : items) {
            if (!item.isEditable()) throw new ConflictException("This order contains a line that was already confirmed.");
            Product product = productRepository.findForUpdate(item.getProduct().getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("A product is no longer listed."));
            int quantity = item.isEdited() ? item.getFulfilledQuantity() : item.getRequestedQuantity();
            if (product.getStockQuantity() == 0) quantity = 0;
            if (quantity < 0 || quantity > item.getRequestedQuantity() || quantity > product.getStockQuantity()) {
                throw new ConflictException("Adjust " + product.getName() + " to the available stock before confirming.");
            }
            item.setFulfilledQuantity(quantity);
            item.setStatus(quantity > 0 ? OrderItemStatus.FULFILLED : OrderItemStatus.OUT_OF_STOCK);
            item.setFulfilled(quantity > 0);
            item.setBackordered(false);
            item.setEditable(false);
            item.setTotalPrice(item.getUnitPrice() * quantity);
            if (quantity > 0) {
                product.setStockQuantity(product.getStockQuantity() - quantity);
                hasFulfilledItems = true;
            }
            orderItemRepository.save(item);
        }
        if (!hasFulfilledItems) throw new ConflictException("No items are available to fulfill.");
        order.setStatus(OrderStatus.PROCESSING);

        // Save the updated order
        orderRepository.save(order);

        // Return updated order details
        return convertToDTO(order);
        }

    @Override
    @Transactional
    public OrderDTO markDelivered(String orderId, String supplierId) {
        Order order = orderRepository.findForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        if (supplierId == null || !supplierId.equals(order.getSupplier().getId())) {
            throw new ForbiddenException("Only the assigned supplier can mark this order delivered.");
        }
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return convertToDTO(order);
        }
        if (order.getStatus() != OrderStatus.PROCESSING) {
            throw new ConflictException("Fulfill the order before marking it delivered.");
        }
        order.setStatus(OrderStatus.COMPLETED);
        order.setIsCompleted(true);
        return convertToDTO(orderRepository.save(order));
    }

    @Override
    @Transactional
    public OrderDTO cancelOrder(String orderId, String actorId) {
        Order order = orderRepository.findForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        if (actorId == null || !(actorId.equals(order.getRetailer().getId()) || actorId.equals(order.getSupplier().getId()))) {
            throw new ForbiddenException("This order belongs to another account.");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) return convertToDTO(order);
        if (order.getStatus() != OrderStatus.NEW || order.getItems().stream().anyMatch(OrderItem::isFulfilled)) {
            throw new ConflictException("Only orders awaiting confirmation can be cancelled.");
        }
        aggregateOrderService.removeFromAggregate(order);
        order.setStatus(OrderStatus.CANCELLED);
        order.setIsCompleted(false);
        return convertToDTO(orderRepository.save(order));
    }

    private Order supplierOrderForUpdate(String orderId, String supplierId) {
        Order order = orderRepository.findForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        if (supplierId == null || !supplierId.equals(order.getSupplier().getId())) {
            throw new ForbiddenException("This order belongs to another supplier.");
        }
        return order;
    }
}
