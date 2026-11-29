package com.sirius.sirius.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.test.web.servlet.MvcResult;
import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.store.enums.TaxStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("integration")
class PaymentReservationCashIntegrationTest extends IntegrationTestBase {

    @Test
    void paymentCreationOverpaymentRefundsAndIdempotentReplay() throws Exception {
        HotelFixture hotel = hotelFixture("Payment Integration");
        Long folioId = folio(hotel.hotelId(), hotel.profileId(), hotel.legalEntityId(), new BigDecimal("100.00"));
        Long shiftId = openShift(hotel.registerId());
        String key = "payment-" + UUID.randomUUID();

        MvcResult payment = mvc.perform(post("/api/payments")
                        .header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content(paymentBody(folioId, "20.00", key)))
                .andExpect(status().isCreated()).andReturn();
        long paymentId = objectMapper.readTree(payment.getResponse().getContentAsString()).get("id").asLong();

        MvcResult replay = mvc.perform(post("/api/payments")
                        .header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content(paymentBody(folioId, "20.00", key)))
                .andExpect(status().isCreated()).andReturn();
        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString()).get("id").asLong()).isEqualTo(paymentId);

        mvc.perform(post("/api/payments").header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content(paymentBody(folioId, "81.00", "overpay-" + UUID.randomUUID())))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/payments/{id}/refund", paymentId).header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(refundBody("5.00", "partial", "refund-" + UUID.randomUUID())))
                .andExpect(status().isOk());
        mvc.perform(post("/api/payments/{id}/refund", paymentId).header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(refundBody("15.00", "remainder", "refund-" + UUID.randomUUID())))
                .andExpect(status().isOk());
        mvc.perform(post("/api/payments/{id}/refund", paymentId).header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(refundBody("0.01", "too much", "refund-" + UUID.randomUUID())))
                .andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("select count(*) from payments where idempotency_key = ?", Integer.class, key)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from cash_register_shifts where id = ?", String.class, shiftId)).isEqualTo("OPEN");
    }

    @Test
    void reservationsCanBeCreatedCannotOverlapAndConcurrentBookingHasOneWinner() throws Exception {
        HotelFixture hotel = hotelFixture("Reservation Integration");
        String body = reservationBody(hotel);

        MvcResult created = mvc.perform(post("/api/reservations").header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(body)).andReturn();
        assertThat(created.getResponse().getStatus()).withFailMessage(created.getResponse().getContentAsString())
                .isEqualTo(201);
        long reservationId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        assertThat(reservationId).isPositive();

        mvc.perform(post("/api/reservations").header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        HotelFixture concurrentHotel = hotelFixture("Concurrent Reservation");
        String concurrentBody = reservationBody(concurrentHotel);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> postReservationAfterStart(concurrentBody, ready, start));
            var second = executor.submit(() -> postReservationAfterStart(concurrentBody, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Integer> statuses = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertThat(statuses.stream().filter(code -> code == 201).count()).isEqualTo(1);
            assertThat(statuses.stream().filter(code -> code == 409).count()).isEqualTo(1);
        }
    }

    @Test
    void cashRegisterOpenPaymentRefundAndCloseTotalsReconcile() throws Exception {
        HotelFixture hotel = hotelFixture("Cash Integration");
        Long folioId = folio(hotel.hotelId(), hotel.profileId(), hotel.legalEntityId(), new BigDecimal("100.00"));
        long shiftId = openShift(hotel.registerId());
        MvcResult payment = mvc.perform(post("/api/payments").header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(paymentBody(folioId, "50.00", "cash-" + UUID.randomUUID())))
                .andExpect(status().isCreated()).andReturn();
        long paymentId = objectMapper.readTree(payment.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/payments/{id}/refund", paymentId).header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(refundBody("10.00", "cash refund", "cash-refund-" + UUID.randomUUID())))
                .andExpect(status().isOk());

        mvc.perform(post("/api/cash-registers/{id}/shifts/{shiftId}/z-report", hotel.registerId(), shiftId)
                        .header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content("{\"actualBalance\":40.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shift.status").value("CLOSED"))
                .andExpect(jsonPath("$.shift.cashPayments").value(50.0))
                .andExpect(jsonPath("$.shift.cashRefunds").value(10.0))
                .andExpect(jsonPath("$.shift.closingBalanceExpected").value(40.0))
                .andExpect(jsonPath("$.shift.difference").value(0.0));
    }

    private int postReservationAfterStart(String body, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent reservation test did not start");
        return mvc.perform(post("/api/reservations").header("Authorization", auth(adminToken))
                        .contentType(APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
    }

    private long openShift(Long registerId) throws Exception {
        MvcResult result = mvc.perform(post("/api/cash-registers/{id}/shifts/open", registerId)
                        .header("Authorization", auth(adminToken)).contentType(APPLICATION_JSON)
                        .content("{\"openingBalance\":0}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String paymentBody(Long folioId, String amount, String key) {
        return "{\"folioId\":" + folioId + ",\"method\":\"CASH\",\"amount\":" + amount
                + ",\"description\":\"integration payment\",\"idempotencyKey\":\"" + key + "\"}";
    }

    private String refundBody(String amount, String reason, String key) {
        return "{\"amount\":" + amount + ",\"reason\":\"" + reason + "\",\"idempotencyKey\":\"" + key + "\"}";
    }

    private String reservationBody(HotelFixture hotel) throws Exception {
        ReservationRequest request = new ReservationRequest(hotel.roomId(), hotel.rateId(), hotel.categoryId(),
                null, false, Set.of(), LocalDateTime.of(2032, 5, 1, 14, 0),
                LocalDateTime.of(2032, 5, 4, 12, 0), 1, 0, TaxStatus.EXEMPT,
                null, null, null, null, "Integration Guest", null, null, false, false, false, false);
        return objectMapper.writeValueAsString(request);
    }
}
