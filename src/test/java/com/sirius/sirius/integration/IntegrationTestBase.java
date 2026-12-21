package com.sirius.sirius.integration;

import com.sirius.sirius.dto.auth.AuthResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("integration")
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.docker.compose.enabled=false",
        "security.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "security.jwt.access-token-ttl=15m",
        "app.data-encryption.key-id=test",
        "app.data-encryption.key-base64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.data-encryption.hash-key-base64=YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg=",
        "app.bootstrap-admin.email=integration-admin@sirius.test",
        "app.bootstrap-admin.password=integration-admin-password",
        "app.auth.rate-limit.max-requests=1000",
        "app.auth.rate-limit.window=1h",
        "app.swagger.enabled=true",
        "app.time-zone=UTC"
})
@AutoConfigureMockMvc
@Import(IntegrationTestBase.PostgresConfiguration.class)
@TestInstance(Lifecycle.PER_CLASS)
public abstract class IntegrationTestBase {

    protected static final String ADMIN_EMAIL = "integration-admin@sirius.test";
    protected static final String ADMIN_PASSWORD = "integration-admin-password";

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected ObjectMapper objectMapper;

    protected String adminToken;

    @BeforeEach
    void authenticateBootstrapAdmin() throws Exception {
        adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD).token();
    }

    protected AuthResponse login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }

    protected String auth(String token) {
        return "Bearer " + token;
    }

    protected Long hotel(String name) {
        return id("insert into hotels (hotel_name) values (?) returning id", name + "-" + suffix());
    }

    protected HotelFixture hotelFixture(String name) {
        Long hotelId = hotel(name);
        Long legalEntityId = legalEntity(hotelId);
        Long profileId = customerProfile(hotelId, "Guest" + suffix().substring(0, 3));
        Long categoryId = category(hotelId);
        Long rateId = rate(categoryId);
        Long roomId = room(hotelId, categoryId, "10");
        Long registerId = cashRegister(hotelId, legalEntityId);
        return new HotelFixture(hotelId, legalEntityId, profileId, categoryId, rateId, roomId, registerId);
    }

    protected Long legalEntity(Long hotelId) {
        String edrpou = String.format("%08d", Math.abs(UUID.randomUUID().hashCode()) % 100_000_000);
        Long id = id("""
                insert into legal_entities (active, created_at, updated_at, organizational_legal_form,
                    edrpou, full_name, short_name)
                values (true, now(), now(), 'LLC', ?, 'Integration LLC', 'Integration') returning id
                """, edrpou);
        jdbc.update("insert into hotels_legal_entities (hotel_id, legal_entity_id) values (?, ?)", hotelId, id);
        return id;
    }

    protected Long customerProfile(Long hotelId, String firstName) {
        Long customerId = id("insert into customers (customer_type) values ('PROFILE') returning id");
        jdbc.update("""
                insert into profiles (id, hotel_id, first_name, last_name, in_black_list, vip)
                values (?, ?, ?, 'Guest', false, false)
                """, customerId, hotelId, firstName);
        return customerId;
    }

    protected Long category(Long hotelId) {
        return id("insert into room_categories (hotel_id, name, count_of_beds) values (?, ?, 2) returning id",
                hotelId, "STD" + UUID.randomUUID().toString().substring(0, 5));
    }

    protected Long rate(Long categoryId) {
        Long rateId = id("insert into rates (active, currency, category_id, name) values (true, 'USD', ?, ?) returning id",
                categoryId, "BAR-" + suffix());
        Long hotelId = jdbc.queryForObject("select hotel_id from room_categories where id = ?", Long.class, categoryId);
        Long facilityId = id("""
                insert into facilities (active, hotel_id, type, unit, name, service_category)
                values (true, ?, 'STANDARD', 'night', 'Accommodation', 'ACCOMMODATION') returning id
                """, hotelId);
        jdbc.update("""
                insert into service_components (active, included, multiplier, sort_order, facility_id,
                    rate_id, price_source, quantity_basis)
                values (true, true, 1, 0, ?, ?, 'RATE_PRICE', 'PER_NIGHT')
                """, facilityId, rateId);
        jdbc.update("insert into rate_prices (price, valid_from, rate_id) values (100, '2020-01-01', ?)", rateId);
        return rateId;
    }

    protected Long room(Long hotelId, Long categoryId, String number) {
        return id("""
                insert into rooms (floor, is_clean, category_id, hotel_id, room_number, room_view, status)
                values (1, true, ?, ?, ?, 'CITY', 'INSPECTED') returning id
                """, categoryId, hotelId, number + suffix().substring(0, 3));
    }

    protected Long folio(Long hotelId, Long profileId, Long legalEntityId, BigDecimal amount) {
        return id("""
                insert into folios (total_amount, paid_amount, created_at, hotel_id, payer_id,
                    recipient_id, service_provider_id, status)
                values (?, 0, now(), ?, ?, ?, ?, 'OPEN') returning id
                """, amount, hotelId, profileId, profileId, legalEntityId);
    }

    protected Long cashRegister(Long hotelId, Long legalEntityId) {
        return id("""
                insert into cash_registers (active, currency, created_at, updated_at, hotel_id, legal_entity_id, name)
                values (true, 'USD', now(), now(), ?, ?, ?) returning id
                """, hotelId, legalEntityId, "Register-" + suffix());
    }

    protected Long balanceAccount(Long customerId, Long hotelId, BigDecimal balance) {
        return id("""
                insert into balance_accounts (balance, currency, created_at, customer_id, hotel_id, updated_at, status)
                values (?, 'USD', now(), ?, ?, now(), 'ACTIVE') returning id
                """, balance, customerId, hotelId);
    }

    protected Long hotelUser(Long hotelId, String email, String password) {
        return id("""
                insert into users (hotel_id, full_name, email, password, role, enabled,
                    failed_login_attempts)
                values (?, 'Integration Hotel User', ?, ?, 'RECEPTIONIST', true, 0) returning id
                """, hotelId, email, passwordEncoder.encode(password));
    }

    protected Long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    protected static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    protected record HotelFixture(Long hotelId, Long legalEntityId, Long profileId,
                                  Long categoryId, Long rateId, Long roomId, Long registerId) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresConfiguration {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres16() {
            return new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("sirius_integration")
                    .withUsername("sirius")
                    .withPassword("sirius");
        }

        @Bean
        @org.springframework.context.annotation.Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}
