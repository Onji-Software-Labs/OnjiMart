package com.sattva;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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
import com.sattva.service.InvoiceService;

import com.sattva.dto.CreditAccountDTO;
import com.sattva.exception.ConflictException;
import com.sattva.service.ProductService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:${ONJI_TEST_DB_PORT:3307}/sattva",
    "spring.datasource.username=onji_local",
    "spring.datasource.password=${ONJI_TEST_DB_PASSWORD}",
    "spring.jpa.hibernate.ddl-auto=${ONJI_TEST_DDL_MODE:validate}",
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
    @Autowired InvoiceService invoices;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired com.sattva.security.JwtHelper jwt;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper json;

    @Autowired com.sattva.service.impl.ConnectionService connections;

    @Test
    void supplierListsRetailerOrdersAndBothSeeDelivery() throws Exception {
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
        shop.setName("Shop B");
        shop.setStreet("22 South Road");
        shop.setCity("Udupi");
        var shopA = new Shop();
        shopA.setRetailer(retailer);
        shopA.setName("Shop A");
        shopA.setStreet("11 North Road");
        shopA.setCity("Udupi");
        shopA.setActive(true);
        em.persist(shopA);
        shop.setActive(true);
        em.persist(shop);
        var category = new Category();
        category.setName("Local test produce");
        em.persist(category);
        em.flush();

        var product = products.createProduct(ProductDTO.builder()
                .categoryId(category.getId()).name("Test Apples").price(20.0)
                .stockQuantity(12).unitValue("unit").minOrderQuantity(1)
                .imageUrl("/local-test/" + suffix + ".png").build());
        products.mapProductsToSupplier(supplier.getId(), java.util.List.of(product.getProductId()));
        em.flush();
        em.clear();
        assertTrue(products.getProductsBySupplier(supplier.getId()).stream()
                .anyMatch(entry -> product.getProductId().equals(entry.getProductId())));

        var cart = carts.addProductToCart(shop.getId(), supplier.getId(), product.getProductId(), 2);
        assertEquals(1, cart.getItems().size());
        assertEquals(2, cart.getItems().get(0).getQuantity());
        var otherCart = carts.addProductToCart(shopA.getId(), supplier.getId(), product.getProductId(), 3);
        assertNotEquals(cart.getId(), otherCart.getId());
        assertEquals("22 South Road, Udupi", carts.getCartByShop(shop.getId()).get(0).getShopAddress());
        carts.updateProductQuantity(cart.getId(), product.getProductId(), 7);
        em.flush();
        em.clear();
        var request = new CreateOrderRequestDTO();
        request.setCartId(cart.getId());
        request.setDeliveryDate(LocalDate.now().plusDays(1));
        request.setDeliveryTimeSlot("Morning");
        String retailerId = retailer.getId(), supplierId = supplier.getId();
        assertTrue(connections.getStatus(retailerId, supplierId).isEmpty());
        var requested = connections.connect(retailerId, supplierId, "RETAILER");
        em.flush(); em.clear();
        assertEquals(com.sattva.enums.ConnectionStatus.PENDING, connections.getStatus(retailerId, supplierId).orElseThrow().getStatus());
        assertEquals(requested.getId(), connections.connect(retailerId, supplierId, "RETAILER").getId());
        connections.cancel(retailerId, supplierId, "RETAILER");
        em.flush(); em.clear();
        assertEquals(com.sattva.enums.ConnectionStatus.CANCELLED, connections.getStatus(retailerId, supplierId).orElseThrow().getStatus());
        connections.connect(retailerId, supplierId, "RETAILER");
        assertEquals(1, connections.getPendingRequests(supplierId).size());
        connections.accept(retailerId, supplierId, "SUPPLIER");
        em.flush(); em.clear();
        assertEquals(com.sattva.enums.ConnectionStatus.ACCEPTED, connections.getStatus(retailerId, supplierId).orElseThrow().getStatus());
        String retailerToken = "Bearer " + jwt.generateToken(retailerUser.getPhoneNumber(), retailerId, "phoneNumber");
        String supplierToken = "Bearer " + jwt.generateToken(supplierUser.getPhoneNumber(), supplierId, "phoneNumber");
        String orderId = submitThroughApi(request, retailerId, retailerToken, supplierToken);
        assertEquals(6, products.getProductById(product.getProductId()).getStockQuantity());
        mvc.perform(get("/api/orders/{id}", orderId).header("Authorization", retailerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subtotal").value(120.0))
                .andExpect(jsonPath("$.grandTotal").value(120.0)).andExpect(jsonPath("$.taxAmount").doesNotExist());
        mvc.perform(get("/api/invoices/order/{id}", orderId).header("Authorization", retailerToken))
                .andExpect(status().isNoContent());
        var issue = mvc.perform(post("/api/invoices/generate")
                        .header("Authorization", supplierToken).param("supplierId", supplierId)
                        .param("orderId", orderId).param("deliveryCharge", "30"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPrice").value(150.0))
                .andReturn().getResponse().getContentAsString();
        String invoiceId = json.readTree(issue).get("id").asText();
        mvc.perform(post("/api/invoices/generate").header("Authorization", supplierToken)
                        .param("supplierId", supplierId).param("orderId", orderId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(invoiceId));
        em.flush();
        em.clear();
        var invoice = invoices.viewInvoice(invoiceId, retailerId);
        assertInvoiceAmounts(invoice);
        assertEquals("Test Apples", invoice.getInvoiceOrderItems().get(0).getProductName());
        mvc.perform(get("/api/notifications/{id}", retailerId).header("Authorization", retailerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].orderId").value(orderId))
                .andExpect(jsonPath("$[0].invoiceId").value(invoice.getId()));
        mvc.perform(get("/api/notifications/{id}", retailerId).header("Authorization", supplierToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/invoices/{id}", invoice.getId()).header("Authorization", retailerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(invoice.getId()))
                .andExpect(jsonPath("$.totalPrice").value(150.0));
        assertInvoiceAmounts(invoices.viewInvoice(invoice.getId(), supplierId));
        mvc.perform(get("/api/invoices/order/{id}", orderId).header("Authorization", retailerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(invoiceId))
                .andExpect(jsonPath("$.deliveryCharge").value(30.0)).andExpect(jsonPath("$.totalPrice").value(150.0));
        mvc.perform(get("/api/invoices/order/{id}", orderId).header("Authorization", supplierToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(invoiceId));
        mvc.perform(get("/api/invoices/order/{id}", orderId))
                .andExpect(status().isUnauthorized());
        assertThrows(ForbiddenException.class, () -> invoices.findInvoiceForOrder(orderId, "unrelated"));
        var retailerInvoices = invoices.getInvoicesForRetailer(retailerId);
        var supplierInvoices = invoices.getInvoicesForSupplier(supplierId);
        assertEquals(1, retailerInvoices.size());
        assertEquals(1, supplierInvoices.size());
        assertEquals(invoice.getId(), retailerInvoices.get(0).getId());
        assertEquals(invoice.getId(), supplierInvoices.get(0).getId());
        assertInvoiceAmounts(retailerInvoices.get(0));
        assertInvoiceAmounts(supplierInvoices.get(0));
        assertEquals(invoice.getId(), invoices.viewInvoice(invoice.getId(), supplier.getId()).getId());

        var secondCart = carts.addProductToCart(shop.getId(), supplier.getId(), product.getProductId(), 2);
        request.setCartId(secondCart.getId());
        var ordered = orders.createOrderFromCart(request, retailer.getId());
        for (int retry = 0; retry < 2; retry++) {
            mvc.perform(put("/api/orders/{id}/cancel", ordered.getId()).header("Authorization", retailerToken))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        }
        mvc.perform(get("/api/orders/{id}", ordered.getId()).header("Authorization", retailerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals(6, products.getProductById(product.getProductId()).getStockQuantity());

        var creditRequest = CreditAccountDTO.builder().retailerId("ignored-from-body").supplierId(supplierId)
                .status("ONGOING").totalOwed(9999.0).build();
        String creditPayload = json.writeValueAsString(creditRequest);
        var creditJson = mvc.perform(post("/api/credit/submit").header("Authorization", retailerToken)
                        .contentType("application/json").content(creditPayload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.retailerId").value(retailerId))
                .andExpect(jsonPath("$.totalOwed").value(0.0)).andReturn().getResponse().getContentAsString();
        String creditId = json.readTree(creditJson).get("id").asText();
        mvc.perform(post("/api/credit/submit").header("Authorization", retailerToken)
                        .contentType("application/json").content(creditPayload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(creditId));
        mvc.perform(get("/api/credit/{supplier}/NEW", supplierId).header("Authorization", supplierToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(creditId));
        mvc.perform(post("/api/credit/{supplier}/{id}/accept", supplierId, creditId)
                        .header("Authorization", retailerToken)).andExpect(status().isForbidden());
        mvc.perform(post("/api/credit/{supplier}/{id}/accept", supplierId, creditId)
                        .header("Authorization", supplierToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ONGOING")).andExpect(jsonPath("$.totalPaid").value(0.0));
        mvc.perform(get("/api/credit/retailer/{retailer}/supplier/{supplier}", retailerId, supplierId)
                        .header("Authorization", retailerToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ONGOING")).andExpect(jsonPath("$.totalOwed").value(0.0));
        mvc.perform(post("/api/credit/{supplier}/{id}/decline", supplierId, creditId)
                        .header("Authorization", supplierToken)).andExpect(status().isConflict());
        assertThrows(ConflictException.class, () -> orders.cancelOrder(orderId, retailer.getId()));
        assertThrows(ForbiddenException.class, () -> invoices.viewInvoice(invoice.getId(), "unrelated"));
        assertThrows(ForbiddenException.class, () -> orders.getOrderById(orderId, "unrelated"));
    }

    private String submitThroughApi(CreateOrderRequestDTO request, String retailerId,
                                    String retailerToken, String supplierToken) throws Exception {
        var orderJson = mvc.perform(post("/api/orders/submit").header("Authorization", retailerToken)
                        .contentType("application/json").content(json.writeValueAsString(request)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var placed = json.readValue(orderJson, com.sattva.dto.OrderDTO.class);
        assertEquals(OrderStatus.NEW, placed.getStatus());
        assertEquals(request.getDeliveryDate(), placed.getDeliveryDate());
        assertEquals("Shop B", placed.getShopName());
        assertEquals("22 South Road, Udupi", placed.getRetailerAddress());
        assertEquals(7, placed.getItems().iterator().next().getRequestedQuantity());
        em.flush();
        em.clear();
        String supplierId = placed.getSupplierId();
        var supplierView = orders.getOrdersBySupplierId(supplierId).get(0);
        assertEquals(OrderStatus.NEW, supplierView.getStatus());
        assertEquals("Shop B", supplierView.getShopName());
        assertEquals("22 South Road, Udupi", supplierView.getRetailerAddress());
        assertEquals(7, supplierView.getItems().iterator().next().getRequestedQuantity());
        assertEquals(7, orders.getOrderById(placed.getId(), retailerId).getItems().iterator().next().getRequestedQuantity());
        var edit = new com.sattva.dto.EditOrderRequestDTO();
        var line = new com.sattva.dto.EditOrderItemRequestDTO();
        line.setItemId(placed.getItems().iterator().next().getId());
        line.setFulfilledQuantity(6);
        edit.setItems(java.util.List.of(line));
        mvc.perform(put("/api/orders/{id}/edit", placed.getId()).header("Authorization", supplierToken)
                        .contentType("application/json").content(json.writeValueAsString(edit)))
                .andExpect(status().isOk());
        mvc.perform(put("/api/orders/{id}/fulfill", placed.getId()).header("Authorization", supplierToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROCESSING"));
        var processing = orders.getOrderById(placed.getId(), supplierId);
        assertEquals(OrderStatus.PROCESSING, processing.getStatus());
        assertEquals(6, processing.getItems().iterator().next().getFulfilledQuantity());
        em.flush();
        em.clear();
        mvc.perform(put("/api/orders/{id}/deliver", placed.getId()).header("Authorization", supplierToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        var delivered = orders.getOrderById(placed.getId(), supplierId);
        assertEquals(OrderStatus.COMPLETED, delivered.getStatus());
        assertTrue(delivered.isCompleted());
        em.flush();
        em.clear();
        assertEquals(OrderStatus.COMPLETED, orders.getOrderById(placed.getId(), retailerId).getStatus());
        assertEquals(OrderStatus.COMPLETED, orders.getOrderById(placed.getId(), supplierId).getStatus());
        return placed.getId();
    }

    private void assertInvoiceAmounts(com.sattva.dto.InvoiceDTO invoice) {
        assertEquals(150.0, invoice.getTotalPrice(), 0.001);
        assertEquals(30.0, invoice.getDeliveryCharge(), 0.001);
        assertEquals(1, invoice.getInvoiceOrderItems().size());
        var line = invoice.getInvoiceOrderItems().get(0);
        assertEquals(6, line.getQuantity());
        assertEquals(20.0, line.getUnitPrice(), 0.001);
        assertEquals(120.0, line.getTotalPrice(), 0.001);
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
