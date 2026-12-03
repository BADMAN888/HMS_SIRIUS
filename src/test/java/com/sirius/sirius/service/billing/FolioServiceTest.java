package com.sirius.sirius.service.billing;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.FolioStatusHistoryEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FolioServiceTest {

    private FolioRepository folioRepository;
    private FolioStatusHistoryRepository folioStatusHistoryRepository;
    private FolioService service;
    private FolioEntity folio;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        folioRepository = mock(FolioRepository.class);
        folioStatusHistoryRepository = mock(FolioStatusHistoryRepository.class);

        HotelEntity hotel = new HotelEntity();
        hotel.setId(10L);

        user = new UserEntity();
        user.setId(1L);
        user.setEmail("admin@sirius.test");
        user.setRole(Role.ADMIN);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", List.of())
        );

        folio = new FolioEntity();
        folio.setId(100L);
        folio.setHotel(hotel);
        folio.setStatus(FolioStatus.OPEN);
        folio.setTotalAmount(new BigDecimal("1000.00"));
        folio.setPaidAmount(new BigDecimal("1000.00")); // zero balance

        when(folioRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(folio));
        when(folioRepository.findById(100L)).thenReturn(Optional.of(folio));
        when(folioRepository.save(any(FolioEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        when(hotelAccess.canAccessFolio(100L)).thenReturn(true);

        service = new FolioService(
                folioRepository,
                mock(HotelRepository.class),
                mock(ReservationRepository.class),
                mock(CustomerRepository.class),
                mock(AccrualRepository.class),
                folioStatusHistoryRepository,
                mock(FolioMapper.class),
                mock(LegalEntityRepository.class),
                mock(com.sirius.sirius.store.repository.PaymentRepository.class),
                hotelAccess,
                Clock.systemUTC(),
                new com.sirius.sirius.security.CurrentUser()
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void closeFolioSuccessWhenZeroBalance() {
        service.close(100L);

        assertEquals(FolioStatus.CLOSED, folio.getStatus());
        assertNotNull(folio.getClosedAt());
        verify(folioRepository).save(folio);
        verify(folioStatusHistoryRepository).save(any(FolioStatusHistoryEntity.class));
    }

    @Test
    void closeFolioFailsWhenBalanceIsNotZero() {
        folio.setPaidAmount(new BigDecimal("800.00")); // balance is 200.00 (outstanding)

        ConflictException ex = assertThrows(ConflictException.class, () -> service.close(100L));
        assertTrue(ex.getMessage().contains("Cannot close a folio with an outstanding balance"));
        assertEquals(FolioStatus.OPEN, folio.getStatus());
    }

    @Test
    void closeFolioFailsWhenAlreadyClosed() {
        folio.setStatus(FolioStatus.CLOSED);

        ConflictException ex = assertThrows(ConflictException.class, () -> service.close(100L));
        assertTrue(ex.getMessage().contains("A closed folio cannot be modified"));
    }
}
