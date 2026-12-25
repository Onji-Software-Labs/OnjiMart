package com.sattva;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.UUID;

import com.sattva.dto.CreateOrderRequestDTO;
import com.sattva.dto.ProductDTO;
import com.sattva.enums.OrderStatus;
import com.sattva.enums.UserStatus;
import com.sattva.enums.UserType;
import com.sattva.exception.ForbiddenException;
import com.sattva.model.*;
import com.sattva.service.CartService;
import com.sattva.service.OrderService;
import com.sattva.service.ProductService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:3307/sattva",
    "spring.datasource.username=onji_local",
    "spring.datasource.password=${ONJI_TEST_DB_PASSWORD}",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "wati.api.url=http://127.0.0.1:1",
    "wati.api.token=local-test-disabled"
})
@EnabledIfEnvironmentVariable(named = "ONJI_TEST_DB_PASSWORD", matches = "\\S+")
@Transactional
class LocalOrderIntegrationTest {
    @Autowired EntityManager em;
    @Autowired ProductService products;
    @Autowired CartService carts;
    @Autowired OrderService orders;

    @Test
    void supplierListsRetailerOrdersAndBothSeeDelivery() {
        String suffix = UUID.randomUUID().toString();
        User retailerUser = account(UserType.RETAILER, "retailer-" + suffix);
        User supplierUser = account(UserType.SUPPLIER, "supplier-" + suffix);
        var retailer = new Retailer();
        retailer.setUser(retailerUser);
        em.persist(retailer);
        var supplier = new Supplier();
        supplier.setUser(supplierUser);
        em.persist(supplier);
        var shop = new Shop();
        shop.setRetailer(retailer);
        shop.setName("Local test shop");
        shop.setActive(true);
        em.persist(shop);
        var category = new Category();
        category.setName("Local test produce");
        em.persist(category);
        em.flush();

        var product = products.createProduct(ProductDTO.builder()
                .categoryId(category.getId()).name("Test Apples").price(12.5)
                .stockQuantity(10).unitValue("unit").minOrderQuantity(1)
                .imageUrl("/local-test/" + suffix + ".png").build());
        products.mapProductsToSupplier(supplier.getId(), java.util.List.of(product.getProductId()));
        em.flush();
        em.clear();
        assertTrue(products.getProductsBySupplier(supplier.getId()).stream()
                .anyMatch(entry -> product.getProductId().equals(entry.getProductId())));

        var cart = carts.addProductToCart(shop.getId(), supplier.getId(), product.getProductId(), 3);
        assertEquals(1, cart.getItems().size());
        assertEquals(3, cart.getItems().get(0).getQuantity());
        em.flush();
        em.clear();
        var request = new CreateOrderRequestDTO();
        request.setCartId(cart.getId());
        request.setDeliveryDate(LocalDate.now().plusDays(1));
        request.setDeliveryTimeSlot("Morning");
        String orderId = place(request, retailer.getId());
        assertEquals(7, products.getProductById(product.getProductId()).getStockQuantity());
        assertThrows(ForbiddenException.class, () -> orders.getOrderById(orderId, "unrelated"));
    }

    private String place(CreateOrderRequestDTO request, String retailerId) {
        var placed = orders.createOrderFromCart(request, retailerId);
        assertEquals(OrderStatus.NEW, placed.getStatus());
        assertEquals(request.getDeliveryDate(), placed.getDeliveryDate());
        em.flush();
        em.clear();
        String supplierId = placed.getSupplierId();
        assertEquals(OrderStatus.NEW, orders.getOrdersBySupplierId(supplierId).get(0).getStatus());
        var processing = orders.fulfillOrder(placed.getId(), supplierId);
        assertEquals(OrderStatus.PROCESSING, processing.getStatus());
        assertEquals(3, processing.getItems().iterator().next().getFulfilledQuantity());
        em.flush();
        em.clear();
        var delivered = orders.markDelivered(placed.getId(), supplierId);
        assertEquals(OrderStatus.COMPLETED, delivered.getStatus());
        assertTrue(delivered.isCompleted());
        em.flush();
        em.clear();
        assertEquals(OrderStatus.COMPLETED, orders.getOrderById(placed.getId(), retailerId).getStatus());
        assertEquals(OrderStatus.COMPLETED, orders.getOrderById(placed.getId(), supplierId).getStatus());
        return placed.getId();
    }

    private User account(UserType type, String name) {
        var u = new User();
        u.setFullName("Local test");
        u.setEmail(name + "@example.invalid");
        u.setPhoneNumber("555" + Math.floorMod(name.hashCode(), 10000000));
        u.setUserType(type);
        u.setStatus(UserStatus.ACTIVE);
        em.persist(u);
        return u;
    }
}
