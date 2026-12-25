package com.sattva;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import com.sattva.dto.CreateOrderRequestDTO;
import com.sattva.enums.OrderStatus;
import com.sattva.exception.ConflictException;
import com.sattva.exception.ForbiddenException;
import com.sattva.exception.InvalidInputException;
import com.sattva.model.Cart;
import com.sattva.model.CartItem;
import com.sattva.model.Order;
import com.sattva.model.Product;
import com.sattva.model.Retailer;
import com.sattva.model.Shop;
import com.sattva.model.Supplier;
import com.sattva.repository.CartRepository;
import com.sattva.repository.OrderItemRepository;
import com.sattva.repository.OrderRepository;
import com.sattva.repository.ProductRepository;
import com.sattva.service.AggregateOrderService;
import com.sattva.service.impl.OrderServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.modelmapper.ModelMapper;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderFlowTest {
    @Mock private CartRepository carts;
    @Mock private OrderRepository orders;
    @Mock private OrderItemRepository orderItems;
    @Mock private ProductRepository products;
    @Mock private com.sattva.service.impl.ConnectionService connections;
    @Mock private AggregateOrderService aggregates;
    @Spy private ModelMapper mapper = new ModelMapper();
    @InjectMocks private OrderServiceImpl service;

    @Test
    void retailerDeliveryScheduleSurvivesSubmitAndSupplierMovesOrderToDelivered() {
        var retailer = new Retailer();
        retailer.setId("retailer");
        var supplier = new Supplier();
        supplier.setId("supplier");
        var shop = new Shop();
        shop.setRetailer(retailer);
        var product = new Product();
        product.setProductId("sku");
        product.setPrice(12.5);
        product.setStockQuantity(10);
        var item = new CartItem();
        item.setProduct(product);
        item.setQuantity(3);
        var cart = new Cart();
        cart.setShop(shop);
        cart.setSupplier(supplier);
        cart.setItems(Set.of(item));
        var request = new CreateOrderRequestDTO();
        request.setCartId("cart");
        request.setDeliveryDate(LocalDate.now().plusDays(2));
        request.setDeliveryTimeSlot("Evening");
        when(carts.findForUpdate("cart")).thenReturn(Optional.of(cart));
        var created = new Order[1];
        when(orders.save(any(Order.class))).thenAnswer(call -> {
            created[0] = call.getArgument(0);
            created[0].setId("order");
            return created[0];
        });

        var link = new com.sattva.model.Connection();
        link.setStatus(com.sattva.enums.ConnectionStatus.ACCEPTED);
        when(connections.getStatus("retailer", "supplier")).thenReturn(Optional.of(link));
        var placed = service.createOrderFromCart(request, "retailer");
        assertEquals(request.getDeliveryDate(), placed.getDeliveryDate());
        assertEquals("Evening", placed.getDeliveryTimeSlot());
        assertEquals(OrderStatus.NEW, placed.getStatus());
        verify(carts).delete(cart);
        verify(aggregates).addToAggregate(created[0]);
        when(orders.findForUpdate("order")).thenReturn(Optional.of(created[0]));
        assertThrows(ForbiddenException.class, () -> service.markDelivered("order", "other"));
        assertThrows(ConflictException.class, () -> service.markDelivered("order", "supplier"));
        when(products.findForUpdate("sku")).thenReturn(Optional.of(product));
        var fulfilled = service.fulfillOrder("order", "supplier");
        assertEquals(OrderStatus.PROCESSING, fulfilled.getStatus());
        assertEquals(3, fulfilled.getItems().iterator().next().getFulfilledQuantity());
        assertEquals(7, product.getStockQuantity());
        assertThrows(ConflictException.class, () -> service.fulfillOrder("order", "supplier"));
        assertEquals(7, product.getStockQuantity());
        var delivered = service.markDelivered("order", "supplier");
        assertEquals(OrderStatus.COMPLETED, delivered.getStatus());
        assertTrue(delivered.isCompleted());
        assertEquals(OrderStatus.COMPLETED, service.markDelivered("order", "supplier").getStatus());
        verify(orders,times(3)).save(any(Order.class));
    }

    @Test
    void missingOrPastDeliveryDateDoesNotTouchCart() {
        var request = new CreateOrderRequestDTO();
        request.setCartId("cart");
        assertThrows(InvalidInputException.class, () -> service.createOrderFromCart(request, "retailer"));
        request.setDeliveryDate(LocalDate.now().minusDays(1));
        request.setDeliveryTimeSlot("Evening");
        assertThrows(InvalidInputException.class, () -> service.createOrderFromCart(request, "retailer"));
        verifyNoInteractions(carts);
    }
}
