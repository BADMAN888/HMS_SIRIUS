package com.sirius.sirius.integration;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("integration")
class BalanceAuthTenantIntegrationTest extends IntegrationTestBase {

    @Test
    void balanceDepositFolioPaymentInsufficientFundsAndConcurrentIdempotentReplay() throws Exception {
        HotelFixture hotel = hotelFixture("Balance Integration");
        Long folioId = folio(hotel.hotelId(), hotel.profileId(), hotel.legalEntityId(), new BigDecimal("200.00"));
        MvcResult accountResponse = mvc.perform(post("/api/balance-accounts/profile/{profile}/hotel/{hotel}/accounts",
                        hotel.profileId(), hotel.hotelId()).header("Authorization", auth(adminToken)))
                .andExpect(status().isCreated()).andReturn();
        long accountId = objectMapper.readTree(accountResponse.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/balance-accounts/{id}/deposit", accountId).header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(balanceBody("50.00", "top-up-" + UUID.randomUUID(), "CARD", hotel.legalEntityId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(50.0));

        String key = "balance-payment-" + UUID.randomUUID();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> balancePayAfterStart(accountId, folioId, key, ready, start));
            var second = executor.submit(() -> balancePayAfterStart(accountId, folioId, key, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(20, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(second.get(20, TimeUnit.SECONDS)).isEqualTo(200);
        }
        assertThat(jdbc.queryForObject("select balance from balance_accounts where id = ?", BigDecimal.class, accountId))
                .isEqualByComparingTo("30.00");
        assertThat(jdbc.queryForObject("select count(*) from payments where idempotency_key = ?", Integer.class, key)).isEqualTo(1);

        mvc.perform(post("/api/balance-accounts/{account}/pay-folio/{folio}", accountId, folioId)
                        .header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content(balanceBody("31.00", "insufficient-" + UUID.randomUUID(), null, null)))
                .andExpect(status().isConflict());
    }

    @Test
    void refreshRotatesTokensAndFixedClockRejectsAnExpiredAccessToken() throws Exception {
        MvcResult login = mvc.perform(post("/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String firstCookie = login.getResponse().getCookie("sirius_refresh").getValue();
        MvcResult refreshed = mvc.perform(post("/auth/refresh").cookie(login.getResponse().getCookie("sirius_refresh"))
                        .header("X-Refresh-Request", "1"))
                .andExpect(status().isOk()).andReturn();
        String secondCookie = refreshed.getResponse().getCookie("sirius_refresh").getValue();
        assertThat(secondCookie).isNotEqualTo(firstCookie);

        Instant fixed = Instant.parse("2026-11-29T12:00:00Z");
        byte[] secret = java.util.Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        String expiredToken = Jwts.builder().subject(ADMIN_EMAIL)
                .issuedAt(Date.from(fixed.minusSeconds(120)))
                .expiration(Date.from(fixed.minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(secret), Jwts.SIG.HS256).compact();
        mvc.perform(get("/api/hotels").header("Authorization", auth(expiredToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void hotelAUserCannotAccessHotelBReservationFolioPaymentProfileAccountOrCashRegister() throws Exception {
        HotelFixture hotelA = hotelFixture("Tenant A");
        HotelFixture hotelB = hotelFixture("Tenant B");
        String userPassword = "hotel-a-integration-password";
        String userEmail = "hotel-a-" + UUID.randomUUID() + "@sirius.test";
        hotelUser(hotelA.hotelId(), userEmail, userPassword);
        String hotelAToken = login(userEmail, userPassword).token();

        Long reservationId = jdbc.queryForObject("""
                insert into reservations (adults, children, room_locked, check_in, check_out, created_at,
                    payment_category_id, primary_guest_id, rate_id, room_id, status, tax_status, confirmation_number)
                values (1, 0, false, '2032-06-01 14:00:00', '2032-06-03 12:00:00', now(), ?, ?, ?, ?,
                    'RESERVED', 'RESIDENT', ?) returning id
                """, Long.class, hotelB.categoryId(), hotelB.profileId(), hotelB.rateId(), hotelB.roomId(), "T-" + UUID.randomUUID().toString().substring(0, 12));
        Long folioId = folio(hotelB.hotelId(), hotelB.profileId(), hotelB.legalEntityId(), BigDecimal.TEN);
        jdbc.update("update folios set reservation_id = ? where id = ?", reservationId, folioId);
        Long paymentId = id("""
                insert into payments (amount, folio_id, paid_at, method, idempotency_key)
                values (1, ?, now(), 'CARD', ?) returning id
                """, folioId, "tenant-payment-" + UUID.randomUUID());
        Long accountId = balanceAccount(hotelB.profileId(), hotelB.hotelId(), BigDecimal.ZERO);

        assertForbiddenOrHidden("/api/reservations/" + reservationId, hotelAToken);
        assertForbiddenOrHidden("/api/folios/" + folioId, hotelAToken);
        assertForbiddenOrHidden("/api/payments/" + paymentId, hotelAToken);
        assertForbiddenOrHidden("/api/profiles/" + hotelB.profileId(), hotelAToken);
        assertForbiddenOrHidden("/api/balance-accounts/" + accountId + "/transactions", hotelAToken);
        assertForbiddenOrHidden("/api/cash-registers/" + hotelB.registerId(), hotelAToken);
    }

    private int balancePayAfterStart(Long accountId, Long folioId, String key,
                                     CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent balance test did not start");
        return mvc.perform(post("/api/balance-accounts/{account}/pay-folio/{folio}", accountId, folioId)
                        .header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content(balanceBody("20.00", key, null, null)))
                .andReturn().getResponse().getStatus();
    }

    private String balanceBody(String amount, String key, String method, Long legalEntityId) {
        String paymentFields = method == null ? "" : ",\"paymentMethod\":\"" + method + "\",\"legalEntityId\":" + legalEntityId;
        String idem = key == null ? "" : "\"idempotencyKey\":\"" + key + "\"";
        return "{\"amount\":" + amount + ",\"description\":\"integration balance operation\"," + idem + paymentFields + "}";
    }

    private void assertForbiddenOrHidden(String path, String token) throws Exception {
        int status = mvc.perform(get(path).header("Authorization", auth(token))).andReturn().getResponse().getStatus();
        assertThat(status).isIn(403, 404);
    }
}
