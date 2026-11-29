package com.sirius.sirius.service.billing;

import com.sirius.sirius.mappers.BalanceAccountMapper;
import com.sirius.sirius.mappers.BalanceTransactionMapper;
import com.sirius.sirius.store.entity.billing.BalanceAccountEntity;
import com.sirius.sirius.store.entity.billing.BalanceTransactionEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.BalanceAccountStatus;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BalanceAccountDepositIdempotencyTest {
    @AfterEach
    void clearSecurityContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void depositCreatesCashOperationAndReplayDoesNotCreditAgain() {
        BalanceAccountRepository accounts = mock(BalanceAccountRepository.class);
        BalanceTransactionRepository transactions = mock(BalanceTransactionRepository.class);
        CashRegisterService cashRegister = mock(CashRegisterService.class);
        BalanceAccountEntity account = new BalanceAccountEntity();
        account.setId(7L);
        account.setHotel(new HotelEntity());
        account.getHotel().setId(3L);
        account.setBalance(new BigDecimal("0.00"));
        account.setStatus(BalanceAccountStatus.ACTIVE);
        when(accounts.findByIdForUpdate(7L)).thenReturn(Optional.of(account));
        when(accounts.save(any())).thenAnswer(call -> call.getArgument(0));
        AtomicReference<BalanceTransactionEntity> saved = new AtomicReference<>();
        when(transactions.findByIdempotencyKey("deposit-1"))
                .thenAnswer(call -> Optional.ofNullable(saved.get()));
        when(transactions.save(any())).thenAnswer(call -> {
            BalanceTransactionEntity transaction = call.getArgument(0);
            saved.set(transaction);
            return transaction;
        });
        BalanceAccountService service = new BalanceAccountService(accounts, transactions,
                mock(ProfileRepository.class), mock(HotelRepository.class), mock(FolioRepository.class),
                mock(PaymentRepository.class), cashRegister, mock(BalanceAccountMapper.class),
                mock(BalanceTransactionMapper.class), Clock.systemUTC(),
                new com.sirius.sirius.security.CurrentUser());

        service.deposit(7L, new BigDecimal("50.00"), "Поповнення", "deposit-1", PaymentMethod.CASH, 9L);
        service.deposit(7L, new BigDecimal("50.00"), "Поповнення", "deposit-1", PaymentMethod.CASH, 9L);

        assertEquals(new BigDecimal("50.00"), account.getBalance());
        assertEquals("deposit-1", saved.get().getIdempotencyKey());
        verify(cashRegister, times(1)).recordBalanceDeposit(3L, 9L, PaymentMethod.CASH,
                new BigDecimal("50.00"), "Поповнення");
        verify(transactions, times(1)).save(any(BalanceTransactionEntity.class));
    }
}
