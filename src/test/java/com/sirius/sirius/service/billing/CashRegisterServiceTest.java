package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.CashServiceOperationRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.billing.CashOperationEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterShiftEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.CashShiftStatus;
import com.sirius.sirius.store.enums.CashOperationType;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CashRegisterServiceTest {
    private CashRegisterShiftRepository shifts;
    private CashOperationRepository operations;
    private CashRegisterRepository registers;
    private CashRegisterReportRepository reports;
    private CashRegisterService service;
    private CashRegisterShiftEntity shift;
    private CashRegisterEntity register;

    @BeforeEach
    void setUp() {
        shifts = mock(CashRegisterShiftRepository.class);
        operations = mock(CashOperationRepository.class);
        registers = mock(CashRegisterRepository.class);
        register = new CashRegisterEntity(); register.setId(10L); register.setName("Каса А");
        HotelEntity hotel = new HotelEntity(); hotel.setId(5L); hotel.setHotelName("Готель"); register.setHotel(hotel);
        LegalEntityEntity legal = new LegalEntityEntity(); legal.setId(20L); legal.setFullName("Компанія А"); legal.setShortName("А"); legal.setEdrpou("12345678");
        register.setLegalEntity(legal);
        UserEntity cashier = new UserEntity(); cashier.setId(30L); cashier.setEmail("cashier@example.test"); cashier.setRole(Role.RECEPTIONIST);
        shift = new CashRegisterShiftEntity(); shift.setId(40L); shift.setCashRegister(register); shift.setOpeningBalance(new BigDecimal("100.00")); shift.setOpenedBy(cashier); shift.setStatus(CashShiftStatus.OPEN);
        when(shifts.findByIdForUpdate(40L)).thenReturn(Optional.of(shift));
        when(shifts.findByIdWithCashRegister(40L)).thenReturn(Optional.of(shift));
        when(operations.findAllByShiftIdOrderByOperationDateDescIdDesc(40L)).thenReturn(List.of());
        when(operations.save(any(CashOperationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        reports = mock(CashRegisterReportRepository.class);
        when(reports.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(shifts.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        com.sirius.sirius.security.HotelAccessService hotelAccess = mock(com.sirius.sirius.security.HotelAccessService.class);
        when(hotelAccess.canAccessCashRegister(any())).thenReturn(true);
        when(hotelAccess.canAccessHotel(any())).thenReturn(true);
        when(hotelAccess.canSearchCashOperations(any(), any())).thenReturn(true);
        service = new CashRegisterService(registers, shifts, operations,
                reports, mock(HotelRepository.class),
                mock(LegalEntityRepository.class), Clock.systemUTC(),
                new CashRegisterMapper(), new CashOperationMapper(),
                new CashReportSnapshotBuilder(new ObjectMapper()),
                new com.sirius.sirius.security.CurrentUser(), hotelAccess);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(cashier, "", List.of()));
    }

    @Test
    void balanceDepositIsRecordedWithMethodAndRegisterLegalEntity() {
        when(registers.findByHotel_IdAndLegalEntity_Id(5L, 20L)).thenReturn(Optional.of(register));
        when(shifts.findCurrentForUpdate(10L, CashShiftStatus.OPEN)).thenReturn(Optional.of(shift));

        CashOperationEntity operation = service.recordBalanceDeposit(5L, 20L,
                com.sirius.sirius.store.enums.PaymentMethod.CARD,
                new BigDecimal("35.00"), "Поповнення балансу");

        assertEquals(com.sirius.sirius.store.enums.CashOperationType.BALANCE_DEPOSIT, operation.getOperationType());
        assertEquals(com.sirius.sirius.store.enums.PaymentMethod.CARD, operation.getPaymentMethod());
        assertEquals(register, operation.getCashRegister());
        assertEquals(register.getLegalEntity(), operation.getLegalEntity());
    }

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test
    void serviceInIsRecordedAgainstTheShiftLegalEntity() {
        var saved = service.serviceOperation(10L, 40L, true,
                new CashServiceOperationRequest(new BigDecimal("25.50"), null));

        assertEquals("А", saved.legalEntityShortName());
        assertEquals(new BigDecimal("25.50"), saved.amount());
        assertNull(saved.description());
        verify(operations).save(argThat(operation -> operation.getLegalEntity() == register.getLegalEntity()
                && operation.getCashRegister() == register));
    }

    @Test
    void readingOperationsDoesNotUseWriteLockAndSupportsEmptyShift() {
        assertTrue(service.shiftOperations(10L, 40L).isEmpty());
        verify(shifts).findByIdWithCashRegister(40L);
        verify(shifts, never()).findByIdForUpdate(40L);
    }

    @Test
    void serviceOutCannotExceedAvailableCash() {
        assertThrows(ConflictException.class, () -> service.serviceOperation(10L, 40L, false,
                new CashServiceOperationRequest(new BigDecimal("100.01"), "Видача")));
        verify(operations, never()).save(any(CashOperationEntity.class));
    }

    @Test
    void cashRefundCannotExceedAvailableCash() {
        FolioEntity folio = new FolioEntity();
        folio.setHotel(register.getHotel());
        folio.setServiceProvider(register.getLegalEntity());
        PaymentEntity original = new PaymentEntity();
        PaymentEntity refund = new PaymentEntity();
        refund.setId(99L);
        refund.setFolio(folio);
        refund.setMethod(PaymentMethod.CASH);
        refund.setAmount(new BigDecimal("100.01"));
        refund.setReversalOf(original);
        when(operations.findByPaymentId(99L)).thenReturn(Optional.empty());
        when(registers.findByHotel_IdAndLegalEntity_Id(5L, 20L)).thenReturn(Optional.of(register));
        when(shifts.findCurrentForUpdate(10L, CashShiftStatus.OPEN)).thenReturn(Optional.of(shift));

        ConflictException error = assertThrows(ConflictException.class, () -> service.recordPayment(refund));

        assertEquals("Недостатньо готівки в касі для повернення", error.getMessage());
        verify(operations, never()).save(any(CashOperationEntity.class));
        verify(operations, times(1)).findByPaymentId(99L);
    }

    @Test
    void paymentDoesNotOpenShiftWhenAutoOpenIsDisabled() {
        ReflectionTestUtils.setField(service, "autoOpenShift", false);
        FolioEntity folio = new FolioEntity();
        folio.setHotel(register.getHotel());
        folio.setServiceProvider(register.getLegalEntity());
        PaymentEntity payment = new PaymentEntity();
        payment.setId(100L);
        payment.setFolio(folio);
        payment.setMethod(PaymentMethod.CARD);
        payment.setAmount(new BigDecimal("10.00"));
        when(operations.findByPaymentId(100L)).thenReturn(Optional.empty());
        when(registers.findByHotel_IdAndLegalEntity_Id(5L, 20L)).thenReturn(Optional.of(register));
        when(registers.findByIdForUpdate(10L)).thenReturn(Optional.of(register));
        when(shifts.findCurrentForUpdate(10L, CashShiftStatus.OPEN)).thenReturn(Optional.empty());

        ConflictException error = assertThrows(ConflictException.class, () -> service.recordPayment(payment));

        assertEquals("Касова зміна не відкрита", error.getMessage());
        verify(shifts, never()).save(any(CashRegisterShiftEntity.class));
    }

    @Test
    void xReportStoresSnapshotWithoutClosingTheShift() {
        var report = service.xReport(10L, 40L);

        assertEquals(CashShiftStatus.OPEN, shift.getStatus());
        assertTrue(report.snapshot().contains("expectedCash"));
        verify(reports).save(argThat(saved -> saved.getReportType().name().equals("X")));
    }

    @Test
    void zReportClosesShiftAndPersistsCashDifference() {
        var report = service.closeShift(10L, 40L,
                new com.sirius.sirius.dto.CashShiftCloseRequest(new BigDecimal("80.00")));

        assertEquals(CashShiftStatus.CLOSED, shift.getStatus());
        assertEquals(new BigDecimal("100.00"), shift.getClosingBalanceExpected());
        assertEquals(new BigDecimal("-20.00"), shift.getDifference());
        assertTrue(report.snapshot().contains("actualCash"));
        verify(reports).save(argThat(saved -> saved.getReportType().name().equals("Z")));
    }

    @Test
    void shiftSummaryKeepsCardAndBankTotalsGrossAndReportsRefundsSeparately() {
        CashOperationEntity cardPayment = operation(CashOperationType.PAYMENT, PaymentMethod.CARD, "80.00");
        CashOperationEntity cardRefund = operation(CashOperationType.REFUND, PaymentMethod.CARD, "20.00");
        CashOperationEntity bankPayment = operation(CashOperationType.PAYMENT, PaymentMethod.BANK_TRANSFER, "60.00");
        CashOperationEntity bankRefund = operation(CashOperationType.REFUND, PaymentMethod.BANK_TRANSFER, "10.00");
        when(registers.findById(10L)).thenReturn(Optional.of(register));
        when(shifts.findFirstByCashRegisterIdOrderByOpenedAtDesc(10L)).thenReturn(Optional.of(shift));
        when(operations.findAllByShiftIdOrderByOperationDateDescIdDesc(40L))
                .thenReturn(List.of(cardPayment, cardRefund, bankPayment, bankRefund));

        var result = service.currentShift(10L);

        assertEquals(new BigDecimal("80.00"), result.cardPayments());
        assertEquals(new BigDecimal("20.00"), result.cardRefunds());
        assertEquals(new BigDecimal("60.00"), result.bankTransferPayments());
        assertEquals(new BigDecimal("10.00"), result.bankRefunds());
        verify(operations, times(1)).findAllByShiftIdOrderByOperationDateDescIdDesc(40L);
    }

    private CashOperationEntity operation(CashOperationType type, PaymentMethod method, String amount) {
        CashOperationEntity operation = new CashOperationEntity();
        operation.setOperationType(type);
        operation.setPaymentMethod(method);
        operation.setAmount(new BigDecimal(amount));
        return operation;
    }

    @Test
    void closedShiftRejectsNewServiceOperations() {
        shift.setStatus(CashShiftStatus.CLOSED);
        assertThrows(ConflictException.class, () -> service.serviceOperation(10L, 40L, true,
                new CashServiceOperationRequest(new BigDecimal("1.00"), "Внесення")));
        verify(operations, never()).save(any(CashOperationEntity.class));
    }
}
