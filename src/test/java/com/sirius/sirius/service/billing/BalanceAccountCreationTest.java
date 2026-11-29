package com.sirius.sirius.service.billing;

import com.sirius.sirius.controller.BalanceAccountController;
import com.sirius.sirius.dto.BalanceAccountResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.BalanceAccountMapper;
import com.sirius.sirius.mappers.BalanceTransactionMapper;
import com.sirius.sirius.store.entity.billing.BalanceAccountEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import com.sirius.sirius.store.enums.BalanceAccountStatus;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.repository.BalanceAccountRepository;
import com.sirius.sirius.store.repository.BalanceTransactionRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.PaymentRepository;
import com.sirius.sirius.store.repository.ProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BalanceAccountCreationTest {
    private static final Long PROFILE_ID = 11L;
    private static final Long HOTEL_ID = 22L;

    private BalanceAccountRepository accounts;
    private ProfileRepository profiles;
    private HotelRepository hotels;
    private CashRegisterService cashRegister;
    private BalanceAccountMapper accountMapper;
    private BalanceAccountService service;
    private ProfileEntity profile;
    private HotelEntity hotel;

    @BeforeEach
    void setUp() {
        accounts = mock(BalanceAccountRepository.class);
        profiles = mock(ProfileRepository.class);
        hotels = mock(HotelRepository.class);
        cashRegister = mock(CashRegisterService.class);
        accountMapper = mock(BalanceAccountMapper.class);
        profile = new ProfileEntity();
        profile.setId(PROFILE_ID);
        hotel = new HotelEntity();
        hotel.setId(HOTEL_ID);
        profile.setHotel(hotel);

        when(profiles.findByIdForUpdate(PROFILE_ID)).thenReturn(Optional.of(profile));
        when(hotels.findById(HOTEL_ID)).thenReturn(Optional.of(hotel));
        when(accounts.findAllByProfileIdAndHotelIdForUpdate(PROFILE_ID, HOTEL_ID)).thenReturn(List.of());
        when(accounts.save(any(BalanceAccountEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(accountMapper.toResponse(any(BalanceAccountEntity.class))).thenReturn(
                new BalanceAccountResponse(1L, PROFILE_ID, HOTEL_ID, BigDecimal.ZERO,
                        "UAH", BalanceAccountStatus.ACTIVE, null, null));

        service = new BalanceAccountService(
                accounts,
                mock(BalanceTransactionRepository.class),
                profiles,
                hotels,
                mock(FolioRepository.class),
                mock(PaymentRepository.class),
                cashRegister,
                accountMapper,
                mock(BalanceTransactionMapper.class),
                Clock.systemUTC(),
                new com.sirius.sirius.security.CurrentUser());
    }

    @Test
    void createNewCreatesAccountAndControllerReturnsCreated() {
        BalanceAccountController controller = new BalanceAccountController(service);

        var response = controller.createNew(PROFILE_ID, HOTEL_ID);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        verify(accounts).save(any(BalanceAccountEntity.class));
    }

    @Test
    void createNewRejectsExistingActiveAccount() {
        BalanceAccountEntity existing = activeAccount();
        when(accounts.findAllByProfileIdAndHotelIdForUpdate(PROFILE_ID, HOTEL_ID))
                .thenReturn(List.of(existing));

        ConflictException error = assertThrows(
                ConflictException.class,
                () -> service.createNew(PROFILE_ID, HOTEL_ID));

        assertEquals("Active balance account already exists", error.getMessage());
        verify(accounts, never()).save(any(BalanceAccountEntity.class));
    }

    @Test
    void getOrCreateReturnsCreatedWhenItCreatesTheAccount() {
        BalanceAccountController controller = new BalanceAccountController(service);

        var response = controller.getOrCreate(PROFILE_ID, HOTEL_ID);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        verify(accounts).save(any(BalanceAccountEntity.class));
    }

    @Test
    void getOrCreateReturnsOkWhenItReusesAnActiveAccount() {
        when(accounts.findAllByProfileIdAndHotelIdForUpdate(PROFILE_ID, HOTEL_ID))
                .thenReturn(List.of(activeAccount()));
        BalanceAccountController controller = new BalanceAccountController(service);

        var response = controller.getOrCreate(PROFILE_ID, HOTEL_ID);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(accounts, never()).save(any(BalanceAccountEntity.class));
    }

    @Test
    void getOrCreateRejectsProfileFromAnotherHotel() {
        profile.setHotel(otherHotel());

        assertProfileHotelMismatch(() -> service.getOrCreate(PROFILE_ID, HOTEL_ID));
        verify(accounts, never()).findAllByProfileIdAndHotelIdForUpdate(PROFILE_ID, HOTEL_ID);
    }

    @Test
    void createNewRejectsProfileFromAnotherHotel() {
        profile.setHotel(otherHotel());

        assertProfileHotelMismatch(() -> service.createNew(PROFILE_ID, HOTEL_ID));
        verify(accounts, never()).findAllByProfileIdAndHotelIdForUpdate(PROFILE_ID, HOTEL_ID);
    }

    @Test
    void depositRejectsProfileFromAnotherHotelBeforeChangingBalance() {
        profile.setHotel(otherHotel());

        assertProfileHotelMismatch(() -> service.deposit(
                PROFILE_ID, HOTEL_ID, new BigDecimal("25.00"), "Deposit", "deposit-1",
                PaymentMethod.CASH, 9L));
        verify(accounts, never()).findAllByProfileIdAndHotelIdForUpdate(PROFILE_ID, HOTEL_ID);
        verify(cashRegister, never()).recordBalanceDeposit(any(), any(), any(), any(), any());
    }

    private void assertProfileHotelMismatch(Runnable action) {
        ValidationException error = assertThrows(ValidationException.class, action::run);
        assertEquals("Profile does not belong to the requested hotel", error.getMessage());
    }

    private HotelEntity otherHotel() {
        HotelEntity other = new HotelEntity();
        other.setId(HOTEL_ID + 1);
        return other;
    }

    private BalanceAccountEntity activeAccount() {
        BalanceAccountEntity account = new BalanceAccountEntity();
        account.setId(5L);
        account.setStatus(BalanceAccountStatus.ACTIVE);
        return account;
    }
}
