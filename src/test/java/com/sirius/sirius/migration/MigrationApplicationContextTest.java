package com.sirius.sirius.migration;

import com.sirius.sirius.dto.PaymentRequest;
import com.sirius.sirius.dto.PaymentResponse;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.service.billing.CashRegisterService;
import com.sirius.sirius.service.billing.PaymentService;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.FolioDocumentEntity;
import com.sirius.sirius.store.repository.FolioDocumentRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Transactional;
import com.sirius.sirius.dto.LedgerDtos;
import com.sirius.sirius.dto.FolioDocumentRequest;
import com.sirius.sirius.dto.TaxInvoiceDraftDtos;
import com.sirius.sirius.service.billing.LedgerService;
import com.sirius.sirius.service.billing.FolioDocumentService;
import com.sirius.sirius.service.billing.TaxInvoiceDraftService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.enums.OrganizationalLegalForm;
import com.sirius.sirius.store.enums.TaxType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.RoomView;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.PaymentRepository;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.RoomCategoryRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.docker.compose.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate",
        "security.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@Testcontainers(disabledWithoutDocker = true)
class MigrationApplicationContextTest {

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("sirius_migrations")
            .withUsername("sirius")
            .withPassword("sirius");
    private static final String schema = "migration_test_" + UUID.randomUUID().toString().replace("-", "");
    private static boolean schemaCreated;

    @BeforeAll
    static void createEmptySchema() throws SQLException {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                 var statement = connection.createStatement()) {
                statement.execute("create schema " + schema);
                schemaCreated = true;
            }
        } catch (SQLException exception) {
            throw exception;
        }
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl() + "?currentSchema=" + schema);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.schemas", () -> schema);
        registry.add("spring.flyway.default-schema", () -> schema);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> schema);
    }

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private HotelRepository hotelRepository;

    @Autowired
    private FolioRepository folioRepository;

    @Autowired
    private FolioDocumentRepository folioDocumentRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired private LedgerService ledger;
    @Autowired private FolioDocumentService documents;
    @Autowired private TaxInvoiceDraftService taxDrafts;
    @Autowired private com.sirius.sirius.service.billing.CompanyFinanceService companyFinance;
    @Autowired private com.sirius.sirius.service.CompanyService companyService;
    @Autowired private com.sirius.sirius.service.CompanyDirectoryService companyDirectory;
    @Autowired private com.sirius.sirius.service.LegalEntityBankAccountService companyBanks;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private RoomCategoryRepository roomCategoryRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RateRepository rateRepository;

    @MockitoBean
    private CashRegisterService cashRegisterService;

    @MockitoBean
    private HotelAccessService hotelAccess;

    @Test
    void appliesAllMigrationsToAnEmptySchemaAndValidatesHibernateMappings() {
        assertThat(flyway.info().all())
                .filteredOn(info -> info.getVersion() != null)
                .extracting(info -> info.getVersion().getVersion())
                .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "26", "27", "28", "29", "30", "31", "32", "33", "34", "35", "36", "37");
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from " + schema + ".flyway_schema_history where success = true", Integer.class))
                .isEqualTo(37);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_constraint c "
                        + "join pg_class t on t.oid = c.conrelid "
                        + "join pg_namespace n on n.oid = t.relnamespace "
                        + "where n.nspname = ? and t.relname = 'profiles' and c.contype = 'c' "
                        + "and pg_get_constraintdef(c.oid) ilike '%gender%' "
                        + "and pg_get_constraintdef(c.oid) not ilike '%HELICOPTER%'",
                Integer.class, schema))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_constraint c "
                        + "join pg_class t on t.oid = c.conrelid "
                        + "join pg_namespace n on n.oid = t.relnamespace "
                        + "where n.nspname = ? and t.relname = 'profiles' and c.contype = 'c' "
                        + "and pg_get_constraintdef(c.oid) ilike '%nationality%'",
                Integer.class, schema))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_constraint where connamespace = ?::regnamespace "
                        + "and conname = 'uk_guest_document_hotel_type_number_hash'",
                Integer.class, schema))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select character_maximum_length from information_schema.columns "
                        + "where table_schema = ? and table_name = 'guest_documents' "
                        + "and column_name = 'document_number_hash'",
                Integer.class, schema))
                .isEqualTo(64);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from information_schema.tables where table_schema = ? and table_type = 'BASE TABLE'",
                Integer.class, schema))
                .isGreaterThan(0);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_indexes where schemaname = ? and indexname like 'idx_%'",
                Integer.class, schema))
                .isGreaterThanOrEqualTo(27);
    }

    @Test
    @Transactional
    void issuedDocumentAndPaymentsProduceBalancedJournalAndVatDraft() {
        when(hotelAccess.canAccessHotel(anyLong())).thenReturn(true);
        var hotel=new HotelEntity();hotel.setHotelName("Ledger "+UUID.randomUUID().toString().substring(0,8));
        entityManager.persist(hotel);
        var seller=new LegalEntityEntity();seller.setFullName("Seller");seller.setShortName("Seller");
        seller.setEdrpou(String.format("%08d", java.util.concurrent.ThreadLocalRandom.current().nextInt(100000000)));
        seller.setOrganizationalLegalForm(OrganizationalLegalForm.LLC);entityManager.persist(seller);
        hotel.getLegalEntities().add(seller);entityManager.flush();
        Long h=hotel.getId(), e=seller.getId();
        var receivable=ledger.createAccount(h,e,new LedgerDtos.AccountRequest("361","Дебітори",true));
        var revenue=ledger.createAccount(h,e,new LedgerDtos.AccountRequest("703","Дохід",true));
        var tax=ledger.createAccount(h,e,new LedgerDtos.AccountRequest("641","ПДВ",true));
        var cash=ledger.createAccount(h,e,new LedgerDtos.AccountRequest("301","Каса",true));
        ledger.saveSettings(h,e,new LedgerDtos.SettingsRequest(receivable.id(),revenue.id(),tax.id(),true,null,true,
                cash.id(),null,null,null,null));
        var folio=new FolioEntity();folio.setHotel(hotel);folio.setServiceProvider(seller);
        folio.setStatus(FolioStatus.OPEN);folio.setTotalAmount(new BigDecimal("120"));folio.setPaidAmount(BigDecimal.ZERO);
        entityManager.persist(folio);
        var accrual=AccrualEntity.builder().hotel(hotel).folio(folio).name("Room").unitPrice(new BigDecimal("120"))
                .quantity(BigDecimal.ONE).amount(new BigDecimal("120")).netAmount(new BigDecimal("100"))
                .taxAmount(new BigDecimal("20")).serviceDate(java.time.LocalDate.now()).build();
        accrual.getTaxes().add(documentTax(accrual));
        entityManager.persist(accrual);entityManager.flush();
        Long folioId=folio.getId();entityManager.clear();
        var document=documents.issue(new FolioDocumentRequest(folioId,"Buyer",null,null));
        entityManager.flush();
        entityManager.clear();
        var draft=taxDrafts.create(new TaxInvoiceDraftDtos.Request(document.id(),"1",java.time.LocalDate.now(),
                "123456789012",null,java.util.List.of(new TaxInvoiceDraftDtos.Code(0,"55.10"))));
        assertThat(draft.documentId()).isEqualTo(document.id());
        var payment=PaymentEntity.builder().folio(entityManager.find(FolioEntity.class,folioId))
                .method(PaymentMethod.CASH).amount(new BigDecimal("120")).paidAt(LocalDateTime.now()).build();
        entityManager.persist(payment);ledger.postPayment(payment);entityManager.flush();
        assertThat(ledger.journal(h)).hasSize(2);
        var balances=ledger.trialBalance(h,e,null,null);
        assertThat(balances.stream().map(LedgerDtos.Balance::debit).reduce(BigDecimal.ZERO,BigDecimal::add))
                .isEqualByComparingTo(balances.stream().map(LedgerDtos.Balance::credit).reduce(BigDecimal.ZERO,BigDecimal::add));
    }

    @Test
    @Transactional
    void companyTransfersRespectLimitAndKeepReservationHistory() {
        when(hotelAccess.canAccessHotel(anyLong())).thenReturn(true);
        when(hotelAccess.isAdmin()).thenReturn(true);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var hotel = new HotelEntity(); hotel.setHotelName("Company " + suffix); entityManager.persist(hotel);
        var provider = new LegalEntityEntity(); provider.setFullName("Provider"); provider.setShortName("Provider");
        provider.setEdrpou(String.format("%08d", java.util.concurrent.ThreadLocalRandom.current().nextInt(100000000)));
        provider.setOrganizationalLegalForm(OrganizationalLegalForm.LLC); entityManager.persist(provider);
        hotel.getLegalEntities().add(provider);
        var operator = new LegalEntityEntity(); operator.setFullName("Operator"); operator.setShortName("Operator");
        operator.setEdrpou(String.format("%08d", java.util.concurrent.ThreadLocalRandom.current().nextInt(100000000)));
        operator.setOrganizationalLegalForm(OrganizationalLegalForm.LLC); entityManager.persist(operator);
        var company = new CompanyEntity(); company.setLegalEntity(operator); entityManager.persist(company);
        var category = new RoomCategoryEntity(); category.setName("Standard"); category.setHotel(hotel); entityManager.persist(category);
        var room = new RoomEntity(); room.setRoomNumber("1"); room.setFloor(1); room.setStatus(RoomStatus.INSPECTED);
        room.setRoomView(RoomView.CITY); room.setHotel(hotel); room.setCategory(category); entityManager.persist(room);
        var rate = new RateEntity(); rate.setName("Rate"); rate.setCurrency("UAH"); rate.setActive(true);
        rate.setCategory(category); entityManager.persist(rate);
        var reservation = com.sirius.sirius.store.entity.reservation.ReservationEntity.builder()
                .confirmationNumber(suffix).room(room).paymentCategory(category).rate(rate).operatorCompany(company)
                .checkIn(LocalDateTime.of(2035, 1, 1, 14, 0)).checkOut(LocalDateTime.of(2035, 1, 3, 12, 0))
                .adults(1).children(0).status(com.sirius.sirius.store.enums.ReservationStatus.RESERVED)
                .createdAt(LocalDateTime.now()).build();
        entityManager.persist(reservation); entityManager.flush();
        Long h = hotel.getId(), c = company.getId();
        companyFinance.save(c, h, new com.sirius.sirius.dto.CompanyFinanceDtos.SettingsRequest(new BigDecimal("100"), true, provider.getId()));
        var first = AccrualEntity.builder().hotel(hotel).reservation(reservation).name("First")
                .unitPrice(new BigDecimal("60")).quantity(BigDecimal.ONE).amount(new BigDecimal("60"))
                .serviceDate(java.time.LocalDate.of(2035,1,1)).build();
        entityManager.persist(first); entityManager.flush();
        companyFinance.routeNew(java.util.List.of(first));
        companyFinance.routeNew(java.util.List.of(first));
        var settings = companyFinance.settings(c, h);
        assertThat(settings.balance()).isEqualByComparingTo("60");
        assertThat(settings.availableCredit()).isEqualByComparingTo("40");
        assertThat(first.getReservation().getId()).isEqualTo(reservation.getId());
        companyFinance.transfer(c, h, java.util.List.of(first.getId()), true);
        assertThat(companyFinance.settings(c, h).balance()).isEqualByComparingTo("0");
        companyFinance.transfer(c, h, java.util.List.of(first.getId()), false);
        assertThat(companyFinance.transferHistory(c,h)).hasSize(3);
        assertThat(companyFinance.bookings(c,h,org.springframework.data.domain.PageRequest.of(0,10)).getTotalElements()).isEqualTo(1);
        var second = AccrualEntity.builder().hotel(hotel).reservation(reservation).name("Second")
                .unitPrice(new BigDecimal("50")).quantity(BigDecimal.ONE).amount(new BigDecimal("50"))
                .serviceDate(java.time.LocalDate.of(2035,1,2)).build();
        entityManager.persist(second); entityManager.flush();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> companyFinance.routeNew(java.util.List.of(second)))
                .isInstanceOf(com.sirius.sirius.exception.ConflictException.class);
    }

    @Test
    @Transactional
    void companyDirectoryAndHotelTermsRemainIndependent() {
        when(hotelAccess.canAccessHotel(anyLong())).thenReturn(true);
        when(hotelAccess.isAdmin()).thenReturn(true);
        var firstHotel = new HotelEntity(); firstHotel.setHotelName("First company hotel"); entityManager.persist(firstHotel);
        var secondHotel = new HotelEntity(); secondHotel.setHotelName("Second company hotel"); entityManager.persist(secondHotel);
        var provider = new LegalEntityEntity(); provider.setFullName("Provider"); provider.setShortName("Provider");
        provider.setEdrpou("75431829"); provider.setOrganizationalLegalForm(OrganizationalLegalForm.LLC); entityManager.persist(provider);
        firstHotel.getLegalEntities().add(provider); secondHotel.getLegalEntities().add(provider);
        var legal = new LegalEntityEntity(); legal.setFullName("Company legal"); legal.setShortName("Company");
        legal.setEdrpou("75431830"); legal.setOrganizationalLegalForm(OrganizationalLegalForm.LLC); entityManager.persist(legal);
        entityManager.flush();
        Long id = companyService.create(new com.sirius.sirius.dto.CompanyRequest(legal.getId())).id();
        companyService.updateCard(id, new com.sirius.sirius.dto.CompanyFinanceDtos.CardUpdate(
                "Note", "Commercial", com.sirius.sirius.store.enums.CompanyType.PARTNER, "https://example.com", "uk"));
        assertThat(companyService.findById(id).legalEntity().fullName()).isEqualTo("Company legal");
        var first = companyDirectory.saveContact(id, null, firstHotel.getId(),
                new com.sirius.sirius.dto.CompanyDirectoryDtos.ContactRequest(null, "First", "Contact", "Manager", null, null, true, true));
        var second = companyDirectory.saveContact(id, null, firstHotel.getId(),
                new com.sirius.sirius.dto.CompanyDirectoryDtos.ContactRequest(null, "Second", "Contact", null, null, null, true, true));
        assertThat(companyDirectory.contacts(id)).hasSize(2).filteredOn(c -> c.primaryContact()).extracting(c -> c.id()).containsExactly(second.id());
        companyDirectory.saveContact(id, first.id(), firstHotel.getId(),
                new com.sirius.sirius.dto.CompanyDirectoryDtos.ContactRequest(first.profileId(), "First", "Contact", "Manager", null, null, false, false));
        companyFinance.save(id, firstHotel.getId(), new com.sirius.sirius.dto.CompanyFinanceDtos.SettingsRequest(
                new BigDecimal("100"), false, provider.getId(), true, new BigDecimal("25"), true, 14, PaymentMethod.BANK_TRANSFER));
        companyFinance.save(id, secondHotel.getId(), new com.sirius.sirius.dto.CompanyFinanceDtos.SettingsRequest(
                new BigDecimal("200"), false, provider.getId(), false, BigDecimal.ZERO, false, 30, null));
        assertThat(companyFinance.settings(id, firstHotel.getId()).prepaymentPercentage()).isEqualByComparingTo("25");
        assertThat(companyFinance.settings(id, secondHotel.getId()).creditLimit()).isEqualByComparingTo("200");
        companyBanks.create(legal.getId(), new com.sirius.sirius.dto.BankAccountRequest(
                "UA213223130000026007233566001", "Bank", "UAH", true, "UNJSUAUK", "First", true));
        var bank2 = companyBanks.create(legal.getId(), new com.sirius.sirius.dto.BankAccountRequest(
                "GB82WEST12345698765432", "Bank", "GBP", true, null, "Second", true));
        assertThat(companyBanks.list(legal.getId())).hasSize(2).filteredOn(a -> a.primary()).extracting(a -> a.id()).containsExactly(bank2.id());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> companyBanks.create(legal.getId(),
                new com.sirius.sirius.dto.BankAccountRequest("UA123", "Bank", "UAH", true)))
                .isInstanceOf(com.sirius.sirius.exception.ValidationException.class);
        companyService.deactivate(id);
        entityManager.flush(); entityManager.clear();
        assertThat(companyService.findById(id).active()).isFalse();
        assertThat(companyDirectory.contacts(id)).hasSize(2);
        assertThat(companyBanks.list(legal.getId())).hasSize(2);
    }

    private com.sirius.sirius.store.entity.billing.AccrualTaxEntity documentTax(AccrualEntity accrual) {
        return com.sirius.sirius.store.entity.billing.AccrualTaxEntity.builder().accrual(accrual).taxName("ПДВ")
                .taxType(TaxType.VAT).calculationMethod(TaxCalculationMethod.PERCENTAGE).rate(new BigDecimal("20"))
                .baseAmount(new BigDecimal("100")).taxAmount(new BigDecimal("20")).build();
    }

    @Test
    @Transactional
    void documentSnapshotLinesSurviveReload() {
        var hotel = new HotelEntity();
        hotel.setHotelName("Document " + UUID.randomUUID().toString().substring(0, 8));
        hotel = hotelRepository.saveAndFlush(hotel);
        var folio = new FolioEntity();
        folio.setHotel(hotel);
        folio.setStatus(FolioStatus.OPEN);
        folio.setTotalAmount(new BigDecimal("240.00"));
        folio.setPaidAmount(BigDecimal.ZERO);
        folio = folioRepository.saveAndFlush(folio);
        var document = new FolioDocumentEntity();
        document.setHotelId(hotel.getId());
        document.setFolioId(folio.getId());
        document.setSellerName("Seller");
        document.setSellerEdrpou("12345678");
        document.setBuyerName("Buyer");
        document.setIssuedAt(LocalDateTime.now());
        document.setStatus("ISSUED");
        document.setNetAmount(new BigDecimal("200"));
        document.setTaxAmount(new BigDecimal("40"));
        document.setTotalAmount(new BigDecimal("240"));
        for (String name : new String[]{"First", "Second"}) {
            var line = new FolioDocumentEntity.Line();
            line.setName(name);
            line.setServiceDate(java.time.LocalDate.now());
            line.setQuantity(BigDecimal.ONE);
            line.setUnitPrice(new BigDecimal("120"));
            line.setNetAmount(new BigDecimal("100"));
            line.setTaxAmount(new BigDecimal("20"));
            line.setAmount(new BigDecimal("120"));
            document.getLines().add(line);
        }
        Long id = folioDocumentRepository.saveAndFlush(document).getId();
        entityManager.clear();
        var reloaded = folioDocumentRepository.findById(id).orElseThrow();
        assertThat(reloaded.getLines()).extracting(FolioDocumentEntity.Line::getName)
                .containsExactly("First", "Second");
        assertThat(reloaded.getTotalAmount()).isEqualByComparingTo("240");
    }

    @Test
    void reservationOverlapQueryCanUseCompositeRoomDateIndex() {
        jdbcTemplate.execute("set enable_seqscan = off");
        try {
            String sql = "EXPLAIN SELECT 1 FROM " + schema + ".reservations r "
                    + "WHERE r.room_id = 1 AND r.status NOT IN ('CANCELLED', 'COMPLETED', 'NO_SHOW') "
                    + "AND r.check_in < TIMESTAMP '2030-02-02 00:00:00' "
                    + "AND r.check_out > TIMESTAMP '2030-02-01 00:00:00'";
            String plan = String.join("\n", jdbcTemplate.queryForList(sql, String.class));
            assertThat(plan).contains("idx_reservations_room_checkin_checkout");
        } finally {
            jdbcTemplate.execute("reset enable_seqscan");
        }
    }

    @Test
    void concurrentJdbcInsertsCannotOverlapAnActiveReservation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        HotelEntity hotel = new HotelEntity();
        hotel.setHotelName("Overlap " + suffix);
        hotel = hotelRepository.saveAndFlush(hotel);

        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setName("Cat" + suffix);
        category.setCountOfBeds(2);
        category.setHotel(hotel);
        category = roomCategoryRepository.saveAndFlush(category);

        RoomEntity room = new RoomEntity();
        room.setRoomNumber("1");
        room.setFloor(1);
        room.setStatus(RoomStatus.INSPECTED);
        room.setRoomView(RoomView.CITY);
        room.setHotel(hotel);
        room.setCategory(category);
        room = roomRepository.saveAndFlush(room);

        RateEntity rate = new RateEntity();
        rate.setName("Rate " + suffix);
        rate.setCurrency("UAH");
        rate.setActive(true);
        rate.setCategory(category);
        rate = rateRepository.saveAndFlush(rate);

        Long roomId = room.getId();
        Long categoryId = category.getId();
        Long rateId = rate.getId();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> insertOverlappingReservation(
                    roomId, categoryId, rateId, suffix + "-a", ready, start));
            var second = executor.submit(() -> insertOverlappingReservation(
                    roomId, categoryId, rateId, suffix + "-b", ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat((first.get(15, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(15, TimeUnit.SECONDS) ? 1 : 0))
                    .isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject("select count(*) from " + schema
                    + ".reservations where room_id = ? and status = 'RESERVED'", Integer.class, roomId))
                    .isEqualTo(1);
        }
    }

    private boolean insertOverlappingReservation(Long roomId, Long categoryId, Long rateId,
                                                 String confirmation, CountDownLatch ready,
                                                 CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent test did not start");
        String sql = "insert into " + schema + ".reservations "
                + "(adults, children, room_locked, check_in, check_out, created_at, payment_category_id, "
                + "rate_id, room_id, status, tax_status, confirmation_number) "
                + "values (2, 0, false, ?, ?, ?, ?, ?, ?, 'RESERVED', 'RESIDENT', ?)";
        try {
            jdbcTemplate.update(sql,
                    Timestamp.valueOf(LocalDateTime.of(2032, 5, 1, 14, 0)),
                    Timestamp.valueOf(LocalDateTime.of(2032, 5, 4, 12, 0)),
                    Timestamp.valueOf(LocalDateTime.now()), categoryId, rateId, roomId, confirmation);
            return true;
        } catch (DataIntegrityViolationException exception) {
            assertThat(sqlState(exception)).isEqualTo("23P01");
            return false;
        }
    }

    private String sqlState(Throwable exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof SQLException sqlException) return sqlException.getSQLState();
            cause = cause.getCause();
        }
        return null;
    }

    @Test
    void concurrentRequestsWithSameIdempotencyKeyCreateOnePayment() throws Exception {
        HotelEntity hotel = new HotelEntity();
        hotel.setHotelName("Idempotency " + UUID.randomUUID().toString().substring(0, 8));
        hotel = hotelRepository.saveAndFlush(hotel);

        FolioEntity folio = new FolioEntity();
        folio.setHotel(hotel);
        folio.setStatus(FolioStatus.OPEN);
        folio.setTotalAmount(new BigDecimal("500.00"));
        folio.setPaidAmount(BigDecimal.ZERO);
        folio = folioRepository.saveAndFlush(folio);
        Long folioId = folio.getId();
        when(hotelAccess.canAccessFolio(anyLong())).thenReturn(true);

        PaymentRequest request = new PaymentRequest(folioId, PaymentMethod.CASH,
                new BigDecimal("100.00"), "Concurrent payment", "concurrent-key-" + UUID.randomUUID());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> createAfterStart(ready, start, request));
            var second = executor.submit(() -> createAfterStart(ready, start, request));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            PaymentResponse firstResponse = first.get(15, TimeUnit.SECONDS);
            PaymentResponse secondResponse = second.get(15, TimeUnit.SECONDS);
            assertThat(firstResponse.id()).isEqualTo(secondResponse.id());
            assertThat(paymentRepository.findAllByFolioId(folioId)).hasSize(1);
        }
    }

    private PaymentResponse createAfterStart(CountDownLatch ready, CountDownLatch start,
                                             PaymentRequest request) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent test did not start");
        return paymentService.create(request);
    }

    @AfterAll
    static void dropTemporarySchema() throws Exception {
        if (!schemaCreated) return;
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("drop schema if exists " + schema + " cascade");
        }
    }
}
