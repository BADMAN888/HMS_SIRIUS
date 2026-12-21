package com.sirius.sirius.http;

import com.sirius.sirius.dto.AccrualRequest;
import com.sirius.sirius.dto.CashRegisterRequest;
import com.sirius.sirius.dto.CashServiceOperationRequest;
import com.sirius.sirius.dto.CashShiftCloseRequest;
import com.sirius.sirius.dto.CashShiftOpenRequest;
import com.sirius.sirius.dto.CompanyRequest;
import com.sirius.sirius.dto.FacilityPriceRequest;
import com.sirius.sirius.dto.FacilityRequest;
import com.sirius.sirius.dto.FolioRequest;
import com.sirius.sirius.dto.GroupBookingCreateRequest;
import com.sirius.sirius.dto.GroupBookingRoomRequest;
import com.sirius.sirius.dto.HotelRequest;
import com.sirius.sirius.dto.HousekeepingPlanGenerateRequest;
import com.sirius.sirius.dto.LegalEntityRequest;
import com.sirius.sirius.dto.PaymentRefundRequest;
import com.sirius.sirius.dto.PaymentRequest;
import com.sirius.sirius.dto.PriceRequest;
import com.sirius.sirius.dto.PriceListRequest;
import com.sirius.sirius.dto.PriceListItemRequest;
import com.sirius.sirius.dto.RatePriceListRequest;
import com.sirius.sirius.dto.ProfileRequest;
import com.sirius.sirius.dto.RateRequest;
import com.sirius.sirius.document.dto.ReportDocumentRequest;
import com.sirius.sirius.dto.ReservationCancelRequest;
import com.sirius.sirius.dto.ReservationCommentRequest;
import com.sirius.sirius.dto.ReservationGuestsRequest;
import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.dto.RoomCategoryRequest;
import com.sirius.sirius.dto.RoomRequest;
import com.sirius.sirius.dto.ServiceComponentRequest;
import com.sirius.sirius.integration.IntegrationTestBase;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.Gender;
import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import com.sirius.sirius.store.enums.OrganizationalLegalForm;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.enums.ReservationCancellationReason;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.RoomUnavailabilityStatus;
import com.sirius.sirius.store.enums.RoomView;
import com.sirius.sirius.store.enums.TaxStatus;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("integration")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class siriusHotelTest extends IntegrationTestBase {

    private static String run;
    private static Long hotelId;
    private static Long legalEntityId;
    private static Long legalEntity2Id;
    private static Long cashRegisterId;
    private static Long cashRegister2Id;
    private static Long shiftId;
    private static Long shift2Id;
    private static Long categoryStdId;
    private static Long categorySupId;
    private static Long room101Id;
    private static Long room102Id;
    private static Long room201Id;
    private static Long rateRoId;
    private static Long rateBbId;
    private static Long breakfastFacilityId;
    private static Long accommodationFacilityId;
    private static Long serviceComponentId;
    private static Long profile1Id;
    private static Long profile2Id;
    private static Long profile3Id;
    private static Long guestDocumentId;
    private static Long companyId;
    private static Long reservation1Id;
    private static Long reservation2Id;
    private static Long commentId;
    private static Long folioId;
    private static Long accrualId;
    private static Long paymentId;
    private static Long balanceAccountId;
    private static Long groupBookingId;
    private static Long groupReservationId;
    private static Long housekeepingTaskId;
    private static Long unavailabilityId;

    private static LocalDate d1;
    private static LocalDate d2;
    private static LocalDate d3;
    private static LocalDate d4;

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
    }

    private long id(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private String str(MvcResult r, String field) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString()).path(field).asText();
    }

    @Test
    @Order(1)
    void auth_loginRefreshAndMe() throws Exception {
        run = UUID.randomUUID().toString().substring(0, 8);
        d1 = LocalDate.now().plusDays(30);
        d2 = d1.plusDays(2);
        d3 = d1.plusDays(3);
        d4 = d1.plusDays(5);

        assertThat(adminToken).isNotBlank();

        MvcResult loggedIn = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn();
        MvcResult refreshed = mvc.perform(post("/auth/refresh")
                        .cookie(loggedIn.getResponse().getCookie("sirius_refresh"))
                        .header("X-Refresh-Request", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").exists())
                .andReturn();
        assertThat(str(refreshed, "token")).isNotBlank();

        mvc.perform(get("/api/hotels").header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
    }
    @Test
    @Order(2)
    void hotel_createAndRead() throws Exception {
        HotelRequest req = new HotelRequest("Sirius Test " + run, "e2e", "+380671112233",
                "hotel" + run + "@test.com", "Kyiv", LocalTime.of(14, 0), LocalTime.of(12, 0), LocalTime.of(12, 0), LocalTime.of(14, 0));
        MvcResult created = mvc.perform(post("/api/hotels").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hotelName").value("Sirius Test " + run))
                .andReturn();
        hotelId = id(created);

        mvc.perform(get("/api/hotels/{id}", hotelId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(hotelId));
        mvc.perform(get("/api/hotels").header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/hotels/by-name").param("name", "Sirius Test " + run)
                        .header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(hotelId));
    }

    @Test
    @Order(3)
    void legalEntities_createAssociateAndRead() throws Exception {
        String ed1 = String.format("%08d", Math.abs(run.hashCode()) % 90_000_000 + 10_000_000);
        String ed2 = String.format("%08d", (Math.abs(run.hashCode()) + 1) % 90_000_000 + 10_000_000);
        LegalEntityRequest le1 = new LegalEntityRequest("LE One " + run, "LE1" + run, ed1, LocalDate.of(2020, 1, 1), OrganizationalLegalForm.LLC);
        LegalEntityRequest le2 = new LegalEntityRequest("LE Two " + run, "LE2" + run, ed2, LocalDate.of(2021, 1, 1), OrganizationalLegalForm.LLC);

        legalEntityId = id(mvc.perform(post("/api/legal-entities").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(le1)))
                .andExpect(status().isCreated()).andReturn());
        legalEntity2Id = id(mvc.perform(post("/api/legal-entities").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(le2)))
                .andExpect(status().isCreated()).andReturn());

        mvc.perform(put("/api/hotels/{id}/legal-entities", hotelId).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(List.of(legalEntityId, legalEntity2Id))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/legal-entities/hotel/{hotelId}", hotelId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/legal-entities/{id}", legalEntityId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    @Order(4)
    void cashRegisters_createOpenAndServiceOps() throws Exception {
        CashRegisterRequest r1 = new CashRegisterRequest(hotelId, legalEntityId, "Cash " + run, "UAH");
        CashRegisterRequest r2 = new CashRegisterRequest(hotelId, legalEntity2Id, "Cash2 " + run, "UAH");
        cashRegisterId = id(mvc.perform(post("/api/cash-registers").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(r1)))
                .andExpect(status().isCreated()).andReturn());
        cashRegister2Id = id(mvc.perform(post("/api/cash-registers").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(r2)))
                .andExpect(status().isCreated()).andReturn());

        mvc.perform(get("/api/cash-registers").param("hotelId", String.valueOf(hotelId))
                        .header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        shiftId = id(mvc.perform(post("/api/cash-registers/{id}/shifts/open", cashRegisterId)
                        .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CashShiftOpenRequest(new BigDecimal("500.00")))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN")).andReturn());
        shift2Id = id(mvc.perform(post("/api/cash-registers/{id}/shifts/open", cashRegister2Id)
                        .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CashShiftOpenRequest(new BigDecimal("100.00")))))
                .andExpect(status().isOk()).andReturn());

        mvc.perform(post("/api/cash-registers/{id}/shifts/{sid}/service-in", cashRegisterId, shiftId)
                        .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CashServiceOperationRequest(new BigDecimal("50.00"), "service in"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationType").value("SERVICE_IN"));
        mvc.perform(post("/api/cash-registers/{id}/shifts/{sid}/service-out", cashRegisterId, shiftId)
                        .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CashServiceOperationRequest(new BigDecimal("20.00"), "service out"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationType").value("SERVICE_OUT"));

        mvc.perform(get("/api/cash-registers/{id}/current-shift", cashRegisterId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(get("/api/cash-registers/{id}/shifts/{sid}/x-report", cashRegisterId, shiftId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reportType").value("X"));
    }
    @Test
    @Order(5)
    void roomCategoriesRoomsAndUnavailability() throws Exception {
        RoomCategoryRequest std = new RoomCategoryRequest("Standard " + run, "std", 2, hotelId);
        RoomCategoryRequest sup = new RoomCategoryRequest("Superior " + run, "sup", 2, hotelId);
        categoryStdId = id(mvc.perform(post("/api/room-category").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(std))).andExpect(status().isCreated()).andReturn());
        categorySupId = id(mvc.perform(post("/api/room-category").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(sup))).andExpect(status().isCreated()).andReturn());

        mvc.perform(get("/api/room-category/by-hotel/{hotelId}", hotelId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        room101Id = id(mvc.perform(post("/api/rooms").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new RoomRequest("101-" + run.substring(0,4), 1, RoomStatus.INSPECTED, RoomView.CITY, hotelId, categoryStdId))))
                .andExpect(status().isCreated()).andReturn());
        room102Id = id(mvc.perform(post("/api/rooms").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new RoomRequest("102-" + run.substring(0,4), 1, RoomStatus.INSPECTED, RoomView.GARDEN, hotelId, categoryStdId))))
                .andExpect(status().isCreated()).andReturn());
        room201Id = id(mvc.perform(post("/api/rooms").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new RoomRequest("201-" + run.substring(0,4), 2, RoomStatus.INSPECTED, RoomView.PANORAMIC, hotelId, categorySupId))))
                .andExpect(status().isCreated()).andReturn());

        mvc.perform(get("/api/rooms/hotel/{hotelId}", hotelId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(patch("/api/rooms/{id}/cleanliness", room101Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clean\":false}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/rooms/{id}/cleanliness", room101Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clean\":true}"))
                .andExpect(status().isOk());

        unavailabilityId = id(mvc.perform(post("/api/room-unavailabilities").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new com.sirius.sirius.dto.RoomUnavailabilityRequest(
                                room102Id, RoomUnavailabilityStatus.OUT_OF_ORDER,
                                LocalDateTime.of(2000, 1, 1, 0, 0), LocalDateTime.of(2099, 1, 1, 0, 0), "repair"))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(get("/api/room-unavailabilities/room/{roomId}", room102Id).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/room-unavailabilities/{id}/finish", unavailabilityId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
    }
    @Test
    @Order(6)
    void ratesPricesFacilitiesAndComponents() throws Exception {
        rateRoId = id(mvc.perform(post("/api/rates").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new RateRequest("BAR-RO-" + run, "ro", "UAH", categoryStdId, true))))
                .andExpect(status().isCreated()).andReturn());
        rateBbId = id(mvc.perform(post("/api/rates").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new RateRequest("BAR-BB-" + run, "bb", "UAH", categorySupId, true))))
                .andExpect(status().isCreated()).andReturn());

        mvc.perform(post("/api/prices").header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new PriceRequest(rateRoId, new BigDecimal("2000.00"), d1.minusDays(10), d4.plusDays(30)))))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/prices").header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new PriceRequest(rateBbId, new BigDecimal("2500.00"), d1.minusDays(10), d4.plusDays(30)))))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/prices/rate/{rateId}", rateRoId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());

        breakfastFacilityId = id(mvc.perform(post("/api/facilities").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new FacilityRequest(hotelId, "Breakfast " + run, "bf", "person", true, FacilityType.BREAKFAST, null, com.sirius.sirius.store.enums.ServiceCategory.FOOD_BEVERAGE, null))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.category").value("FOOD_BEVERAGE")).andReturn());
        accommodationFacilityId = id(mvc.perform(post("/api/facilities").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new FacilityRequest(hotelId, "Accommodation " + run, "acc", "night", true, FacilityType.ACCOMMODATION, null))))
                .andExpect(status().isCreated()).andReturn());
        Long touristRateId = id(mvc.perform(post("/api/tax-rates").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new com.sirius.sirius.dto.TaxRateRequest(
                                hotelId, "Tourist tax " + run, com.sirius.sirius.store.enums.TaxType.TOURIST_TAX,
                                com.sirius.sirius.store.enums.TaxCalculationMethod.FIXED_PER_UNIT, null,
                                new BigDecimal("100.00"), false, true))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/accounting/hotels/{hotelId}/tourist-tax-rules", hotelId)
                .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                .content(json(new com.sirius.sirius.dto.TouristTaxRuleDtos.Request(touristRateId, TaxStatus.RESIDENT,
                        com.sirius.sirius.store.entity.billing.TouristTaxRuleEntity.TouristQuantityBasis.ADULTS,
                        d1.minusDays(10), d4.plusDays(30), null, true))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/facility-prices").header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new FacilityPriceRequest(breakfastFacilityId, new BigDecimal("300.00"), d1.minusDays(10), d4.plusDays(30)))))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/facilities/hotel/{hotelId}", hotelId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());

        for (var rateAndPrice : new long[][] {{rateRoId, 2000}, {rateBbId, 2500}}) {
            long listId = id(mvc.perform(post("/api/price-lists").header("Authorization", auth(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json(new PriceListRequest(hotelId, "List " + rateAndPrice[0], null, "UAH", true))))
                    .andExpect(status().isCreated()).andReturn());
            mvc.perform(put("/api/price-lists/{id}/items", listId).header("Authorization", auth(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json(new PriceListItemRequest(accommodationFacilityId, BigDecimal.valueOf(rateAndPrice[1])))))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/rates/{id}/price-lists", rateAndPrice[0]).header("Authorization", auth(adminToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json(new RatePriceListRequest(listId, d1.minusDays(10), d4.plusDays(30)))))
                    .andExpect(status().isCreated());
        }

        serviceComponentId = id(mvc.perform(post("/api/service-components").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ServiceComponentRequest(rateRoId, null, accommodationFacilityId,
                                com.sirius.sirius.store.enums.ComponentPriceSource.FACILITY_PRICE,
                                com.sirius.sirius.store.enums.ComponentQuantityBasis.PER_NIGHT,
                                BigDecimal.ONE, false, 0, true))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/service-components").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ServiceComponentRequest(rateBbId, null, accommodationFacilityId,
                                com.sirius.sirius.store.enums.ComponentPriceSource.FACILITY_PRICE,
                                com.sirius.sirius.store.enums.ComponentQuantityBasis.PER_NIGHT,
                                BigDecimal.ONE, false, 0, true))))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/service-components/rate/{rateId}", rateRoId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
    }
    @Test
    @Order(7)
    void profilesCompaniesAndDocuments() throws Exception {
        MvcResult pr1 = mvc.perform(post("/api/profiles").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ProfileRequest("Ivan", "Test", "P", "+380991110001", "p1"+run+"@test.com", Gender.MALE,
                                LocalDate.of(1990,1,1), null, "addr", "reg", "vip", true, false, hotelId))))
                .andExpect(status().isCreated()).andReturn();
        profile1Id = id(pr1);
        profile2Id = id(mvc.perform(post("/api/profiles").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ProfileRequest("Olena", "Guest", null, "+380991110002", "p2"+run+"@test.com", Gender.FEMALE,
                                LocalDate.of(1992,2,2), null, "addr", "reg", null, false, false, hotelId))))
                .andExpect(status().isCreated()).andReturn());
        profile3Id = id(mvc.perform(post("/api/profiles").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ProfileRequest("Taras", "Balance", null, "+380991110003", "p3"+run+"@test.com", Gender.MALE,
                                LocalDate.of(1988,3,3), null, "addr", "reg", null, false, false, hotelId))))
                .andExpect(status().isCreated()).andReturn());

        mvc.perform(get("/api/profiles/{id}", profile1Id).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/profiles/vip-or-blacklisted").header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/profiles/search").param("hotelId", String.valueOf(hotelId)).param("query", "Ivan")
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());

        guestDocumentId = id(mvc.perform(post("/api/guest-documents/profile/{profileId}", profile1Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documentType\":\"PASSPORT\",\"documentNumber\":\"AA"+run+"\",\"issueDate\":\"2020-01-01\",\"expiryDate\":\"2030-01-01\",\"issuingAuthority\":\"UA\",\"recordNumber\":\"R"+run+"\"}"))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(get("/api/guest-documents/{id}", guestDocumentId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/guest-documents").header("Authorization", auth(adminToken))).andExpect(status().isOk());

        companyId = id(mvc.perform(post("/api/companies").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new CompanyRequest(legalEntityId))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(get("/api/companies/{id}", companyId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/companies").header("Authorization", auth(adminToken))).andExpect(status().isOk());
    }
    @Test
    @Order(8)
    void reservations_crudCommentsBreakfastLifecycle() throws Exception {
        ReservationRequest create = new ReservationRequest(room101Id, rateRoId, categoryStdId, profile1Id, false, Set.of(profile1Id),
                LocalDateTime.of(d1, LocalTime.of(14, 0)), LocalDateTime.of(d2, LocalTime.of(12, 0)),
                1, 0, TaxStatus.RESIDENT, "EXT-" + run, "HTTP", null, null, "Ivan Test", null, null, false, false, false, false);
        MvcResult rres = mvc.perform(post("/api/reservations").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(create)))
                .andExpect(status().isCreated()).andReturn();
        reservation1Id = id(rres);

        mvc.perform(get("/api/reservations/{id}", reservation1Id).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations").header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations/status/RESERVED").header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations/check-in").param("date", d1.toString()).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations/check-out").param("date", d2.toString()).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations/date").param("date", d1.toString()).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations/date-range").param("startDate", d1.toString()).param("endDate", d2.toString()).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations/{id}/history", reservation1Id).header("Authorization", auth(adminToken))).andExpect(status().isOk());

        commentId = id(mvc.perform(post("/api/reservations/{id}/comments", reservation1Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ReservationCommentRequest("test comment"))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(get("/api/reservations/{id}/comments", reservation1Id).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(put("/api/reservations/{id}/comments/{cid}", reservation1Id, commentId).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ReservationCommentRequest("updated")))).andExpect(status().isOk());
        mvc.perform(delete("/api/reservations/{id}/comments/{cid}", reservation1Id, commentId).header("Authorization", auth(adminToken))).andExpect(status().isNoContent());

        mvc.perform(get("/api/reservations/{id}/included-breakfasts", reservation1Id).header("Authorization", auth(adminToken))).andExpect(status().isOk());

        ReservationRequest update = new ReservationRequest(room101Id, rateRoId, categoryStdId, profile1Id, false, Set.of(profile1Id),
                LocalDateTime.of(d1, LocalTime.of(14, 0)), LocalDateTime.of(d2.plusDays(1), LocalTime.of(12, 0)),
                1, 0, TaxStatus.RESIDENT, "EXT-" + run, "HTTP", null, null, "Ivan Test", null, null, false, false, false, false);
        mvc.perform(put("/api/reservations/{id}", reservation1Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(update))).andExpect(status().isOk());

        mvc.perform(patch("/api/reservations/{id}/guests", reservation1Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ReservationGuestsRequest(profile1Id, Set.of(profile1Id, profile2Id)))))
                .andExpect(status().isOk());
    }
    @Test
    @Order(9)
    void reservation_secondForFinanceAndLifecycle() throws Exception {
        ReservationRequest create = new ReservationRequest(room201Id, rateBbId, categorySupId, profile2Id, false, Set.of(profile2Id),
                LocalDateTime.of(d3, LocalTime.of(14, 0)), LocalDateTime.of(d4, LocalTime.of(12, 0)),
                1, 0, TaxStatus.RESIDENT, "EXT2-" + run, "HTTP", null, null, "Olena Guest", null, null, false, false, false, false);
        MvcResult r2res = mvc.perform(post("/api/reservations").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(create)))
                .andExpect(status().isCreated()).andReturn();
        reservation2Id = id(r2res);
    }

    @Test
    @Order(10)
    void foliosAccrualsPaymentsAndCorrections() throws Exception {
        FolioRequest folioReq = new FolioRequest(hotelId, reservation1Id, profile1Id, profile1Id, legalEntityId);
        folioId = id(mvc.perform(post("/api/folios").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(folioReq)))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(get("/api/folios/{id}", folioId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/folios/reservation/{id}", reservation1Id).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/folios/hotel/{hotelId}", hotelId).header("Authorization", auth(adminToken))).andExpect(status().isOk());

        MvcResult unassigned = mvc.perform(get("/api/accruals/reservation/{id}/unassigned", reservation1Id)
                        .header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andReturn();
        List<Long> unassignedIds = new java.util.ArrayList<>();
        objectMapper.readTree(unassigned.getResponse().getContentAsString()).forEach(node -> unassignedIds.add(node.get("id").asLong()));
        if (!unassignedIds.isEmpty()) {
            mvc.perform(put("/api/folios/{id}/accruals", folioId).header("Authorization", auth(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content(json(unassignedIds)))
                    .andExpect(status().isOk());
        }

        AccrualRequest accrualReq = new AccrualRequest(breakfastFacilityId, reservation1Id, profile1Id, folioId, d1, BigDecimal.ONE, "accrual-" + run);
        accrualId = id(mvc.perform(post("/api/accruals").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(accrualReq)))
                .andExpect(status().isCreated()).andReturn());
        assertThat(id(mvc.perform(post("/api/accruals").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(accrualReq)))
                .andExpect(status().isCreated()).andReturn())).isEqualTo(accrualId);
        mvc.perform(post("/api/accruals").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new AccrualRequest(
                                breakfastFacilityId, reservation1Id, profile1Id, folioId, d1,
                                new BigDecimal("2"), accrualReq.idempotencyKey()))))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/accruals/{id}", accrualId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/accruals/folio/{id}", folioId).header("Authorization", auth(adminToken))).andExpect(status().isOk());

        PaymentRequest payReq = new PaymentRequest(folioId, PaymentMethod.CASH, new BigDecimal("500.00"), "test payment", "pay-" + run);
        paymentId = id(mvc.perform(post("/api/payments").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(payReq)))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(get("/api/payments/{id}", paymentId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/payments/folio/{id}", folioId).header("Authorization", auth(adminToken))).andExpect(status().isOk());

        mvc.perform(post("/api/payments/{id}/refund", paymentId).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new PaymentRefundRequest(new BigDecimal("100.00"), "partial", "ref-" + run))))
                .andExpect(status().isOk());
    }
    @Test
    @Order(11)
    void balanceAccounts_depositAndRead() throws Exception {
        balanceAccountId = id(mvc.perform(post("/api/balance-accounts/profile/{profileId}/hotel/{hotelId}", profile3Id, hotelId)
                        .header("Authorization", auth(adminToken)))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/balance-accounts/profile/{profileId}/hotel/{hotelId}/deposit", profile3Id, hotelId)
                        .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000.00,\"description\":\"advance\",\"idempotencyKey\":\"bal-"+run+"\",\"paymentMethod\":\"CASH\",\"legalEntityId\":"+legalEntityId+"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/balance-accounts/profile/{profileId}/hotel/{hotelId}", profile3Id, hotelId)
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/balance-accounts/{id}/transactions", balanceAccountId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    @Order(12)
    void groupBooking_createSearchAndRead() throws Exception {
        Long groupRoomId = id(mvc.perform(post("/api/rooms").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new RoomRequest("301-" + run.substring(0,4), 3, RoomStatus.INSPECTED, RoomView.CITY, hotelId, categoryStdId))))
                .andExpect(status().isCreated()).andReturn());
        GroupBookingRoomRequest roomReq = new GroupBookingRoomRequest(groupRoomId, rateRoId, categoryStdId, profile2Id, Set.of(profile2Id),
                1, 0, false, "Olena Guest", LocalDateTime.of(d1.plusDays(10), LocalTime.of(14,0)), LocalDateTime.of(d1.plusDays(12), LocalTime.of(12,0)),
                TaxStatus.RESIDENT, null, null, "HTTP", "group note");
        GroupBookingCreateRequest gbReq = new GroupBookingCreateRequest(hotelId, "Group " + run, "Org", "+380501112233", "org"+run+"@t.com",
                LocalDateTime.of(d1.plusDays(10), LocalTime.of(14,0)), LocalDateTime.of(d1.plusDays(12), LocalTime.of(12,0)),
                "notes", "GEXT-"+run, "HTTP", null, null, rateRoId, null, 1, 0, TaxStatus.RESIDENT, List.of(roomReq));
        MvcResult gb = mvc.perform(post("/api/group-bookings").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(gbReq)))
                .andExpect(status().isCreated()).andReturn();
        groupBookingId = objectMapper.readTree(gb.getResponse().getContentAsString()).get("group").get("id").asLong();
        mvc.perform(get("/api/group-bookings/{id}", groupBookingId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/group-bookings/search").param("hotelId", String.valueOf(hotelId)).param("page","0").param("size","20")
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/group-bookings/{id}/accruals", groupBookingId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/group-bookings/{id}/folios", groupBookingId).header("Authorization", auth(adminToken))).andExpect(status().isOk());
    }
    @Test
    @Order(13)
    void housekeeping_generateAndGetPlan() throws Exception {
        HousekeepingPlanGenerateRequest req = new HousekeepingPlanGenerateRequest(hotelId, d1, 2);
        MvcResult plan = mvc.perform(post("/api/housekeeping/plans/generate").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(req)))
                .andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/housekeeping/plans").param("hotelId", String.valueOf(hotelId)).param("date", d1.toString())
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());

        var root = objectMapper.readTree(plan.getResponse().getContentAsString());
        if (root.has("tasks") && root.get("tasks").isArray() && root.get("tasks").size() > 0) {
            housekeepingTaskId = root.get("tasks").get(0).get("id").asLong();
            mvc.perform(patch("/api/housekeeping/tasks/{taskId}", housekeepingTaskId).header("Authorization", auth(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"attendantNumber\":1,\"status\":\"IN_PROGRESS\",\"notes\":\"test\"}"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @Order(14)
    void hotelGrid_andCashOperationsReports() throws Exception {
        mvc.perform(get("/api/hotel-grid").param("startDate", d1.minusDays(1).toString()).param("endDate", d4.plusDays(5).toString())
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());

        mvc.perform(get("/api/cash-operations").param("hotelId", String.valueOf(hotelId))
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mvc.perform(get("/api/cash-reports/operations").param("hotelId", String.valueOf(hotelId))
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());
    }

    @Test
    @Order(15)
    void reportDocuments_generateAndPreview() throws Exception {
        ReportDocumentRequest req = new ReportDocumentRequest(hotelId, "Sirius Test", "Test Report", d1.toString(), d4.toString(),
                List.of("Col1", "Col2"), List.of(List.of("A", "B")));
        mvc.perform(post("/api/reports/documents").param("format", "PDF").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(req)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/reports/documents/preview").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(req)))
                .andExpect(status().isOk());
    }

    @Test
    @Order(16)
    void reservationLifecycle_checkInCheckOutCancelNoShow() throws Exception {
        // reservation1: ensure room is ready for check-in, then check-in, settle any outstanding balance, then check-out
        mvc.perform(patch("/api/rooms/{id}/cleanliness", room101Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clean\":true}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/reservations/{id}/check-in", reservation1Id).header("Authorization", auth(adminToken)))
                .andExpect(status().isNoContent());

        MvcResult unassigned = mvc.perform(get("/api/accruals/reservation/{id}/unassigned", reservation1Id)
                        .header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andReturn();
        var unassignedIds = new java.util.ArrayList<Long>();
        objectMapper.readTree(unassigned.getResponse().getContentAsString())
                .forEach(node -> unassignedIds.add(node.get("id").asLong()));
        if (!unassignedIds.isEmpty()) {
            mvc.perform(put("/api/folios/{id}/accruals", folioId).header("Authorization", auth(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content(json(unassignedIds)))
                    .andExpect(status().isOk());
        }

        MvcResult folioRes = mvc.perform(get("/api/folios/{id}", folioId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andReturn();
        BigDecimal balance = new BigDecimal(objectMapper.readTree(folioRes.getResponse().getContentAsString())
                .path("balance").asText("0"));
        if (balance.compareTo(BigDecimal.ZERO) > 0) {
            PaymentRequest settle = new PaymentRequest(folioId, PaymentMethod.CASH, balance,
                    "settle before checkout", "settle-" + run);
            mvc.perform(post("/api/payments").header("Authorization", auth(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content(json(settle)))
                    .andExpect(status().isCreated());
        }

        mvc.perform(patch("/api/reservations/{id}/check-out", reservation1Id).header("Authorization", auth(adminToken)))
                .andExpect(status().isNoContent());

        // reservation2: cancel
        mvc.perform(patch("/api/reservations/{id}/cancel", reservation2Id).header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(new ReservationCancelRequest(ReservationCancellationReason.GUEST_REQUEST))))
                .andExpect(status().isNoContent());
    }

    @Test
    @Order(17)
    void cashRegister_closeShiftAndZReport() throws Exception {
        // get current expected balance via x-report
        MvcResult x = mvc.perform(get("/api/cash-registers/{id}/shifts/{sid}/x-report", cashRegisterId, shiftId)
                        .header("Authorization", auth(adminToken)))
                .andExpect(status().isOk()).andReturn();
        var root = objectMapper.readTree(x.getResponse().getContentAsString());
        BigDecimal expected = new BigDecimal(root.path("shift").path("currentCash").asText("0"));
        mvc.perform(post("/api/cash-registers/{id}/shifts/{sid}/z-report", cashRegisterId, shiftId)
                        .header("Authorization", auth(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new CashShiftCloseRequest(expected))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reportType").value("Z"));
    }

    @Test
    @Order(18)
    void adminUsers_listAndCreate() throws Exception {
        mvc.perform(get("/api/admin/users").header("Authorization", auth(adminToken))).andExpect(status().isOk());
        String email = "employee" + run + "@test.com";
        MvcResult created = mvc.perform(post("/api/admin/users").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Emp "+run+"\",\"email\":\""+email+"\",\"password\":\"Password12345!\",\"hotelId\":"+hotelId+",\"role\":\"RECEPTIONIST\"}"))
                .andExpect(status().isCreated()).andReturn();
        long userId = id(created);
        mvc.perform(put("/api/admin/users/{userId}/hotel/{hotelId}", userId, hotelId).header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
    }
}
