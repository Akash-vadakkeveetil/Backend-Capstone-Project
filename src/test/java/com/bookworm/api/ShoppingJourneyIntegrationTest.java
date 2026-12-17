package com.bookworm.api;

import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * End-to-end customer journey against a real PostgreSQL started by Testcontainers:
 * register, login, address, cart, quote, order, pay, ship, gift points, cancel.
 * Skipped automatically when no container engine is available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class ShoppingJourneyIntegrationTest {

    // Red Hat PostgreSQL image (requires `registry.redhat.io` login); override with TEST_POSTGRES_IMAGE.
    // It is configured through the POSTGRESQL_* variables instead of POSTGRES_*.
    private static final String IMAGE = System.getenv().getOrDefault("TEST_POSTGRES_IMAGE",
            "registry.redhat.io/rhel9/postgresql-16:latest");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse(IMAGE).asCompatibleSubstituteFor("postgres"))
            .withEnv("POSTGRESQL_USER", "test")
            .withEnv("POSTGRESQL_PASSWORD", "test")
            .withEnv("POSTGRESQL_DATABASE", "test");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.security.jwt-secret", () -> "integration-test-secret-integration-test-secret");
    }

    @Autowired
    MockMvc mvc;

    private static final String ADDRESS = """
            {"firstName":"Test","lastName":"Reader","email":"reader@example.com","phone":"9876543210",
             "line1":"1 Library Road","city":"Bengaluru","state":"Karnataka","pin":"560001","country":"India"}""";

    private static final String CARD = """
            {"method":"CREDIT_CARD","cardNumber":"4111111111111111","nameOnCard":"Test Reader",
             "cvv":"123","expiry":"12/2099"}""";

    private String json(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private String registerAndLogin() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Str0ng-Passw0rd\","
                                + "\"firstName\":\"Test\",\"lastName\":\"Reader\"}"))
                .andExpect(status().isCreated());
        String token = JsonPath.read(json(mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Str0ng-Passw0rd\"}"))
                .andExpect(status().isOk())), "$.accessToken");
        return "Bearer " + token;
    }

    @Test
    void fullPurchaseThenCancelJourney() throws Exception {
        String auth = registerAndLogin();

        // browse the public catalogue
        int bookId = JsonPath.read(json(mvc.perform(get("/api/v1/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()", greaterThan(0)))), "$.content[0].id");
        mvc.perform(get("/api/v1/books/" + bookId)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/books/" + bookId + "/related")).andExpect(status().isOk());

        // address + cart
        int addressId = JsonPath.read(json(mvc.perform(post("/api/v1/addresses")
                .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(ADDRESS))
                .andExpect(status().isCreated())), "$.id");
        mvc.perform(post("/api/v1/cart/items").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"quantity\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(5));

        // quote, then create the order
        mvc.perform(post("/api/v1/orders/quote").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total", greaterThan(0.0)));
        int orderId = JsonPath.read(json(mvc.perform(post("/api/v1/orders")
                .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))), "$.id");

        // pay: order confirmed, shipment created, gift points earned
        mvc.perform(post("/api/v1/orders/" + orderId + "/payments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(CARD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"));
        mvc.perform(get("/api/v1/orders/" + orderId + "/shipment").header("Authorization", auth))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/gift-points").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance", greaterThan(0)));

        // paying twice is rejected
        mvc.perform(post("/api/v1/orders/" + orderId + "/payments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(CARD))
                .andExpect(status().isConflict());

        // order history, then cancel within the 48 hour window
        mvc.perform(get("/api/v1/orders").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/v1/orders/" + orderId + "/cancel").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/v1/gift-points").header("Authorization", auth))
                .andExpect(jsonPath("$.balance").value(0));
        mvc.perform(post("/api/v1/orders/" + orderId + "/cancel").header("Authorization", auth))
                .andExpect(status().isConflict());
    }

    @Test
    void protectedEndpointsRejectAnonymousAndCustomers() throws Exception {
        mvc.perform(get("/api/v1/cart")).andExpect(status().isUnauthorized());
        String auth = registerAndLogin();
        mvc.perform(post("/api/v1/admin/books").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidCardIsRejectedAndAnotherUsersOrderIsHidden() throws Exception {
        String owner = registerAndLogin();
        int bookId = JsonPath.read(json(mvc.perform(get("/api/v1/books"))), "$.content[0].id");
        int addressId = JsonPath.read(json(mvc.perform(post("/api/v1/addresses")
                .header("Authorization", owner).contentType(MediaType.APPLICATION_JSON).content(ADDRESS))), "$.id");
        mvc.perform(post("/api/v1/cart/items").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + bookId + ",\"quantity\":1}")).andExpect(status().isOk());
        int orderId = JsonPath.read(json(mvc.perform(post("/api/v1/orders")
                .header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"addressId\":" + addressId + "}"))), "$.id");

        mvc.perform(post("/api/v1/orders/" + orderId + "/payments").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CARD.replace("4111111111111111", "4111111111111112")))
                .andExpect(status().isBadRequest());

        String stranger = registerAndLogin();
        mvc.perform(get("/api/v1/orders/" + orderId).header("Authorization", stranger))
                .andExpect(status().isNotFound());
    }
}
