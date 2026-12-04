package com.sirius.sirius.integration;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("integration")
class TenantIsolationIntegrationTest extends IntegrationTestBase {

    @Test
    void hotelUserCannotMutateRoomsCategoriesFacilitiesOrRepairsInAnotherHotel() throws Exception {
        HotelFixture a = hotelFixture("MUTA");
        HotelFixture b = hotelFixture("MUTB");
        String email = "mut-" + UUID.randomUUID() + "@sirius.test";
        String password = "Password12345!";
        long userId = hotelUser(a.hotelId(), email, password);
        jdbc.update("update users set role='HOTEL_ADMIN' where id=?", userId);
        String token = login(email, password).token();
        long facilityB = id("select id from facilities where hotel_id=? order by id limit 1", b.hotelId());
        long componentB = id("select id from service_components where rate_id=? order by id limit 1", b.rateId());
        long repairB = id("""
                insert into room_unavailabilities (room_id, status, start_at, end_at, reason, created_at)
                values (?, 'OUT_OF_SERVICE', '2027-01-01 00:00:00', '2027-01-02 00:00:00', 'test', now()) returning id
                """, b.roomId());
        String roomBodyB = roomBody(b);
        String categoryBodyB = categoryBody(b);
        String facilityBodyB = facilityBody(b);

        assertThat(mvc.perform(post("/api/rooms").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(roomBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(put("/api/rooms/" + b.roomId()).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(roomBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(delete("/api/rooms/" + b.roomId()).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        assertThat(mvc.perform(post("/api/room-category").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(categoryBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(put("/api/room-category/" + b.categoryId()).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(categoryBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(delete("/api/room-category/" + b.categoryId()).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        assertThat(mvc.perform(post("/api/facilities").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(facilityBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(put("/api/facilities/" + facilityB).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(facilityBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(patch("/api/facilities/" + facilityB + "/deactivate").header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        String rateBodyB = "{\"name\":\"Other hotel rate\",\"currency\":\"UAH\",\"categoryId\":" + b.categoryId() + ",\"active\":true}";
        assertThat(mvc.perform(post("/api/rates").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(rateBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(put("/api/rates/" + b.rateId()).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(rateBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(delete("/api/rates/" + b.rateId()).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(get("/api/service-components/rate/" + b.rateId()).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(get("/api/service-components/facility/" + facilityB).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        String componentBodyB = "{\"rateId\":" + b.rateId() + ",\"facilityId\":" + facilityB
                + ",\"priceSource\":\"RATE_PRICE\",\"quantityBasis\":\"PER_NIGHT\",\"multiplier\":1,\"included\":true,\"sortOrder\":0,\"active\":true}";
        assertThat(mvc.perform(post("/api/service-components").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(componentBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(put("/api/service-components/" + componentB).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(componentBodyB)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(delete("/api/service-components/" + componentB).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        String repairBody = "{\"roomId\":" + b.roomId() + ",\"status\":\"OUT_OF_SERVICE\",\"startAt\":\"2027-02-01T00:00:00\",\"endAt\":\"2027-02-02T00:00:00\",\"reason\":\"maintenance\"}";
        assertThat(mvc.perform(post("/api/room-unavailabilities").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(repairBody)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(get("/api/room-unavailabilities/room/" + b.roomId()).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(patch("/api/room-unavailabilities/" + repairB + "/finish").header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        String batchBody = "{\"hotelId\":" + b.hotelId() + ",\"roomIds\":[" + b.roomId()
                + "],\"status\":\"OUT_OF_SERVICE\",\"startAt\":\"2027-03-01T00:00:00\",\"endAt\":\"2027-03-02T00:00:00\",\"reason\":\"maintenance\"}";
        assertThat(mvc.perform(post("/api/room-unavailabilities/batch").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(batchBody)).andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    private String roomBody(HotelFixture h) {
        return "{\"roomNumber\":\"99\",\"floor\":1,\"status\":\"AVAILABLE\",\"roomView\":\"CITY\",\"hotelId\":"
                + h.hotelId() + ",\"categoryId\":" + h.categoryId() + "}";
    }

    private String categoryBody(HotelFixture h) {
        return "{\"name\":\"CAT-" + suffix() + "\",\"description\":\"test\",\"countOfBeds\":2,\"hotelId\":" + h.hotelId() + "}";
    }

    private String facilityBody(HotelFixture h) {
        return "{\"hotelId\":" + h.hotelId() + ",\"name\":\"Service\",\"unit\":\"unit\",\"active\":true,\"type\":\"STANDARD\"}";
    }

    @Test
    void hotelUserCannotReadUpdateDeleteOtherHotelResources() throws Exception {
        HotelFixture a = hotelFixture("A");
        HotelFixture b = hotelFixture("B");
        String email = "tenant-a-" + UUID.randomUUID() + "@sirius.test";
        String pass = "Password12345!";
        hotelUser(a.hotelId(), email, pass);
        String token = login(email, pass).token();

        long reservationB = reservation(b, "RESERVED");
        long folioB = folio(b.hotelId(), b.profileId(), b.legalEntityId(), BigDecimal.TEN);
        jdbc.update("update folios set reservation_id=? where id=?", reservationB, folioB);
        long paymentB = id("insert into payments (amount, folio_id, paid_at, method, idempotency_key) values (1,?,now(),'CASH',?) returning id", folioB, "p-"+UUID.randomUUID());
        long accountB = balanceAccount(b.profileId(), b.hotelId(), BigDecimal.ZERO);

        assertForbiddenOrHidden(get("/api/reservations/" + reservationB), token);
        assertForbiddenOrHidden(get("/api/folios/" + folioB), token);
        assertForbiddenOrHidden(get("/api/payments/" + paymentB), token);
        assertForbiddenOrHidden(get("/api/profiles/" + b.profileId()), token);
        assertForbiddenOrHidden(get("/api/balance-accounts/" + accountB + "/transactions"), token);
        assertForbiddenOrHidden(get("/api/cash-registers/" + b.registerId()), token);
        assertForbiddenOrHidden(get("/api/rooms/" + b.roomId()), token);
        assertForbiddenOrHidden(get("/api/room-categories/" + b.categoryId()), token);
        assertForbiddenOrHidden(get("/api/rates/" + b.rateId()), token);

        var updRes = mvc.perform(put("/api/reservations/" + reservationB).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(reservationBody(a))).andReturn().getResponse();
        assertThat(updRes.getStatus()).isEqualTo(403);

        int updFolio = mvc.perform(patch("/api/folios/" + folioB + "/parties").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content("{\"reservationId\":"+reservationB+",\"recipientId\":"+b.profileId()+"}"))
                .andReturn().getResponse().getStatus();
        assertThat(updFolio).isIn(403,404);

        int delRoom = mvc.perform(delete("/api/rooms/" + b.roomId()).header("Authorization", auth(token)))
                .andReturn().getResponse().getStatus();
        assertThat(delRoom).isIn(403,404);
    }

    @Test
    void hotelIdSubstitutionAndRelatedResourceMisuseAreRejected() throws Exception {
        HotelFixture a = hotelFixture("A2");
        HotelFixture b = hotelFixture("B2");
        String token = loginUser(a, "sub-"+UUID.randomUUID()+"@sirius.test");
        long reservationA = reservation(a, "RESERVED");

        var createFolio = mvc.perform(post("/api/folios").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON)
                .content("{\"hotelId\":"+b.hotelId()+",\"reservationId\":"+reservationA+",\"recipientId\":"+a.profileId()+",\"payerId\":"+a.profileId()+"}"))
                .andReturn().getResponse();
        assertThat(createFolio.getStatus()).isEqualTo(403);

        int createReservation = mvc.perform(post("/api/reservations").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(reservationBodyForHotel(a, b.roomId(), b.rateId(), b.categoryId(), b.profileId())))
                .andReturn().getResponse().getStatus();
        assertThat(createReservation).isIn(403,404,409);
    }

    @Test
    void searchWithoutHotelIdAndAdminAccess() throws Exception {
        HotelFixture a = hotelFixture("A3");
        HotelFixture b = hotelFixture("B3");
        reservation(a, "RESERVED");
        reservation(b, "RESERVED");
        String tokenA = loginUser(a, "search-"+UUID.randomUUID()+"@sirius.test");

        MvcResult userRes = mvc.perform(get("/api/reservations").header("Authorization", auth(tokenA))).andExpect(status().isOk()).andReturn();
        String body = userRes.getResponse().getContentAsString();
        assertThat(body).contains("\"hotelId\":" + a.hotelId());
        assertThat(body).doesNotContain("\"hotelId\":" + b.hotelId());

        MvcResult adminRes = mvc.perform(get("/api/reservations").header("Authorization", auth(adminToken))).andExpect(status().isOk()).andReturn();
        String adminBody = adminRes.getResponse().getContentAsString();
        assertThat(adminBody).contains("\"hotelId\":" + a.hotelId());
        assertThat(adminBody).contains("\"hotelId\":" + b.hotelId());
    }

    @Test
    void userWithoutAssignedHotelIsRejected() throws Exception {
        String email = "nohotel-"+UUID.randomUUID()+"@sirius.test";
        String pass = "Password12345!";
        jdbc.update("insert into users (hotel_id, full_name, email, password, role, enabled, failed_login_attempts) values (null, 'No Hotel', ?, ?, 'RECEPTIONIST', true, 0)", email, passwordEncoder.encode(pass));
        String token = login(email, pass).token();
        int status = mvc.perform(get("/api/reservations").header("Authorization", auth(token))).andReturn().getResponse().getStatus();
        assertThat(status).isIn(200,403);
        if (status == 200) {
            String body = mvc.perform(get("/api/reservations").header("Authorization", auth(token))).andReturn().getResponse().getContentAsString();
            assertThat(body).isIn("[]","[ ]");
        }
    }

    @Test
    void crossHotelPaymentsAccrualsReportsAndProfileReassignmentAreRejected() throws Exception {
        HotelFixture a = hotelFixture("PA");
        HotelFixture b = hotelFixture("PB");
        String token = loginUser(a, "pa-" + UUID.randomUUID() + "@sirius.test");

        long folioB = folio(b.hotelId(), b.profileId(), b.legalEntityId(), BigDecimal.TEN);
        long facilityB = id("select id from facilities where hotel_id=? order by id limit 1", b.hotelId());
        long reservationB = reservation(b, "RESERVED");

        String paymentBody = "{\"folioId\":" + folioB + ",\"method\":\"CASH\",\"amount\":1,"
                + "\"description\":\"cross-hotel\",\"idempotencyKey\":\"pay-" + UUID.randomUUID() + "\"}";
        assertThat(mvc.perform(post("/api/payments").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(paymentBody)).andReturn().getResponse().getStatus()).isEqualTo(403);

        String accrualBody = "{\"facilityId\":" + facilityB + ",\"reservationId\":" + reservationB
                + ",\"serviceDate\":\"2032-06-01\",\"quantity\":1,"
                + "\"idempotencyKey\":\"acc-" + UUID.randomUUID() + "\"}";
        assertThat(mvc.perform(post("/api/accruals").header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(accrualBody)).andReturn().getResponse().getStatus()).isEqualTo(403);

        String reportBody = "{\"hotelId\":" + b.hotelId() + ",\"hotelName\":\"B\",\"title\":\"Report\","
                + "\"fromDate\":\"2032-01-01\",\"toDate\":\"2032-01-02\",\"columns\":[\"Column\"],\"rows\":[[\"Value\"]]}";
        assertThat(mvc.perform(post("/api/reports/documents").param("format", "XLSX")
                .header("Authorization", auth(token)).contentType(APPLICATION_JSON).content(reportBody))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        String profileBody = "{\"firstName\":\"Changed\",\"lastName\":\"Guest\",\"vip\":false,"
                + "\"inBlackList\":false,\"hotelId\":" + b.hotelId() + "}";
        int profileStatus = mvc.perform(put("/api/profiles/" + a.profileId()).header("Authorization", auth(token))
                .contentType(APPLICATION_JSON).content(profileBody)).andReturn().getResponse().getStatus();
        assertThat(profileStatus).isEqualTo(200);
        assertThat(id("select hotel_id from profiles where id=?", a.profileId())).isEqualTo(a.hotelId());
    }

    private long reservation(HotelFixture h, String status) {
        return id("""
                insert into reservations (adults, children, room_locked, check_in, check_out, created_at,
                    payment_category_id, primary_guest_id, rate_id, room_id, status, tax_status, confirmation_number)
                values (1,0,false,'2032-06-01 14:00:00','2032-06-03 12:00:00',now(),?,?,?,?,?, 'RESIDENT', ?) returning id
                """, h.categoryId(), h.profileId(), h.rateId(), h.roomId(), status, "T-"+UUID.randomUUID().toString().substring(0,12));
    }

    private String loginUser(HotelFixture h, String email) throws Exception {
        String pass = "Password12345!";
        hotelUser(h.hotelId(), email, pass);
        return login(email, pass).token();
    }

    private void assertForbiddenOrHidden(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String token) throws Exception {
        int status = mvc.perform(req.header("Authorization", auth(token))).andReturn().getResponse().getStatus();
        assertThat(status).isIn(403,404);
    }

    private String reservationBody(HotelFixture h) {
        return "{" +
                "\"roomId\":"+h.roomId()+"," +
                "\"rateId\":"+h.rateId()+"," +
                "\"paymentCategoryId\":"+h.categoryId()+"," +
                "\"primaryGuestId\":"+h.profileId()+"," +
                "\"guestIds\":["+h.profileId()+"]," +
                "\"checkIn\":\"2032-07-01T14:00:00\",\"checkOut\":\"2032-07-03T12:00:00\",\"adults\":1,\"children\":0,\"taxStatus\":\"RESIDENT\",\"roomLocked\":false,\"earlyCheckInAccepted\":false,\"lateCheckOutAccepted\":false,\"earlyExtraNightAccepted\":false,\"lateExtraNightAccepted\":false}";
    }

    @Test
    void groupBookingAndCompanyCrossHotelAccessIsRejected() throws Exception {
        HotelFixture a = hotelFixture("GA");
        HotelFixture b = hotelFixture("GB");
        String tokenA = loginUser(a, "ga-"+UUID.randomUUID()+"@sirius.test");

        MvcResult created = mvc.perform(post("/api/group-bookings").header("Authorization", auth(tokenA))
                .contentType(APPLICATION_JSON)
                .content(groupBookingBody(a)))
                .andExpect(status().isCreated()).andReturn();
        long groupA = objectMapper.readTree(created.getResponse().getContentAsString()).path("group").path("id").asLong();

        MvcResult createdB = mvc.perform(post("/api/group-bookings").header("Authorization", auth(adminToken))
                .contentType(APPLICATION_JSON)
                .content(groupBookingBody(b)))
                .andExpect(status().isCreated()).andReturn();
        long groupB = objectMapper.readTree(createdB.getResponse().getContentAsString()).path("group").path("id").asLong();

        assertForbiddenOrHidden(get("/api/group-bookings/" + groupB), tokenA);
        assertForbiddenOrHidden(get("/api/group-bookings/" + groupB + "/folios"), tokenA);
        assertForbiddenOrHidden(get("/api/group-bookings/" + groupB + "/accruals"), tokenA);

        int addMixed = mvc.perform(post("/api/group-bookings/" + groupA + "/reservations").header("Authorization", auth(tokenA))
                .contentType(APPLICATION_JSON)
                .content("{\"reservations\":[" + groupRoomAddBody(b) + "]}"))
                .andReturn().getResponse().getStatus();
        assertThat(addMixed).isIn(400,403,404,409);

        // company/legal entity cross-hotel read should be hidden
        long companyB = createCompanyForHotel(b);
        int companyRead = mvc.perform(get("/api/companies/" + companyB).header("Authorization", auth(tokenA)))
                .andReturn().getResponse().getStatus();
        assertThat(companyRead).isIn(403,404);

        String bodyWithForeignCompany = groupBookingBody(a).replace("}", ",\"sourceCompanyId\":" + companyB + "}");
        int foreignCompanyCreate = mvc.perform(post("/api/group-bookings").header("Authorization", auth(tokenA))
                .contentType(APPLICATION_JSON).content(bodyWithForeignCompany)).andReturn().getResponse().getStatus();
        assertThat(foreignCompanyCreate).isEqualTo(403);

        String bodyWithForeignRate = groupBookingBody(a).replace("}", ",\"rateId\":" + b.rateId() + "}");
        int foreignRateCreate = mvc.perform(post("/api/group-bookings").header("Authorization", auth(tokenA))
                .contentType(APPLICATION_JSON).content(bodyWithForeignRate)).andReturn().getResponse().getStatus();
        assertThat(foreignRateCreate).isEqualTo(403);
    }

    private String groupBookingBody(HotelFixture h) {
        return "{" +
                "\"hotelId\":"+h.hotelId()+"," +
                "\"groupName\":\"Group-"+suffix()+"\",\"organizerName\":\"Org\",\"contactPhone\":\"+380501112233\",\"contactEmail\":\"g"+suffix()+"@test.com\"," +
                "\"checkIn\":\"2032-08-01T14:00:00\",\"checkOut\":\"2032-08-05T12:00:00\",\"adults\":1,\"children\":0,\"taxStatus\":\"RESIDENT\"}";
    }

    private String groupRoomAddBody(HotelFixture h) {
        return "{" +
                "\"roomId\":"+h.roomId()+",\"rateId\":"+h.rateId()+",\"paymentCategoryId\":"+h.categoryId()+",\"primaryGuestId\":"+h.profileId()+",\"guestIds\":["+h.profileId()+"]," +
                "\"adults\":1,\"children\":0,\"roomLocked\":false,\"guestName\":\"Guest\",\"checkIn\":\"2032-08-01T14:00:00\",\"checkOut\":\"2032-08-03T12:00:00\",\"taxStatus\":\"RESIDENT\"}";
    }

    private long createCompanyForHotel(HotelFixture h) throws Exception {
        String edrpou = String.format("%08d", Math.abs(UUID.randomUUID().hashCode()) % 100000000);
        MvcResult le = mvc.perform(post("/api/legal-entities").header("Authorization", auth(adminToken))
                .contentType(APPLICATION_JSON)
                .content("{\"organizationalLegalForm\":\"LLC\",\"edrpou\":\""+edrpou+"\",\"fullName\":\"LE "+edrpou+"\",\"shortName\":\"LE"+edrpou.substring(0,4)+"\"}"))
                .andExpect(status().isCreated()).andReturn();
        long leId = objectMapper.readTree(le.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(put("/api/hotels/"+h.hotelId()+"/legal-entities").header("Authorization", auth(adminToken))
                .contentType(APPLICATION_JSON).content("["+leId+"]")).andExpect(status().isOk());
        MvcResult c = mvc.perform(post("/api/companies").header("Authorization", auth(adminToken))
                .contentType(APPLICATION_JSON).content("{\"legalEntityId\":"+leId+"}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(c.getResponse().getContentAsString()).get("id").asLong();
    }
    private String reservationBodyForHotel(HotelFixture targetHotel, Long roomId, Long rateId, Long categoryId, Long profileId) {
        return "{" +
                "\"roomId\":"+roomId+"," +
                "\"rateId\":"+rateId+"," +
                "\"paymentCategoryId\":"+categoryId+"," +
                "\"primaryGuestId\":"+profileId+"," +
                "\"guestIds\":["+profileId+"]," +
                "\"checkIn\":\"2032-07-01T14:00:00\",\"checkOut\":\"2032-07-03T12:00:00\",\"adults\":1,\"children\":0,\"taxStatus\":\"RESIDENT\",\"roomLocked\":false,\"earlyCheckInAccepted\":false,\"lateCheckOutAccepted\":false,\"earlyExtraNightAccepted\":false,\"lateExtraNightAccepted\":false}";
    }
}

