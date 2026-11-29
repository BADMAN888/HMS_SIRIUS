package com.sirius.sirius.migration;

import com.sirius.sirius.dto.PaymentRequest;
import com.sirius.sirius.dto.PaymentResponse;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.service.billing.CashRegisterService;
import com.sirius.sirius.service.billing.PaymentService;
import com.sirius.sirius.store.entity.billing.FolioEntity;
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
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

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
class MigrationApplicationContextTest {

    private static final String databaseUrl = System.getenv().getOrDefault(
            "MIGRATION_TEST_DATABASE_URL", "jdbc:postgresql://localhost:5433/sirius_test");
    private static final String databaseUsername = System.getenv().getOrDefault(
            "MIGRATION_TEST_DATABASE_USERNAME", "HMS_sirius");
    private static final String databasePassword = System.getenv().getOrDefault(
            "MIGRATION_TEST_DATABASE_PASSWORD", "HMS_sirius_test");
    private static final String schema = "migration_test_" + UUID.randomUUID().toString().replace("-", "");
    private static boolean schemaCreated;

    @BeforeAll
    static void createEmptySchema() throws SQLException {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            try (var connection = DriverManager.getConnection(databaseUrl, databaseUsername, databasePassword);
                 var statement = connection.createStatement()) {
                statement.execute("create schema " + schema);
                schemaCreated = true;
            }
        } catch (SQLException exception) {
            if (exception.getSQLState() != null && exception.getSQLState().startsWith("08")) {
                Assumptions.abort("PostgreSQL for migration integration tests is not reachable at " + databaseUrl);
            }
            throw exception;
        }
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> databaseUrl + "?currentSchema=" + schema);
        registry.add("spring.datasource.username", () -> databaseUsername);
        registry.add("spring.datasource.password", () -> databasePassword);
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
                .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12");
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from " + schema + ".flyway_schema_history where success = true", Integer.class))
                .isEqualTo(12);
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
        room.setStatus(RoomStatus.AVAILABLE);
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
        try (var connection = DriverManager.getConnection(databaseUrl, databaseUsername, databasePassword);
             var statement = connection.createStatement()) {
            statement.execute("drop schema if exists " + schema + " cascade");
        }
    }
}
