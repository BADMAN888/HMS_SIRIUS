package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.CashOperationResponse;
import com.sirius.sirius.dto.CashOperationsReportResponse;
import com.sirius.sirius.dto.CashRegisterReportResponse;
import com.sirius.sirius.dto.CashRegisterRequest;
import com.sirius.sirius.dto.CashRegisterResponse;
import com.sirius.sirius.dto.CashServiceOperationRequest;
import com.sirius.sirius.dto.CashShiftCloseRequest;
import com.sirius.sirius.dto.CashShiftOpenRequest;
import com.sirius.sirius.dto.CashShiftResponse;
import com.sirius.sirius.dto.CashLegalEntityTotalsResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.billing.CashOperationEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterReportEntity;
import com.sirius.sirius.store.entity.billing.CashRegisterShiftEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.CashOperationType;
import com.sirius.sirius.store.enums.CashReportType;
import com.sirius.sirius.store.enums.CashShiftStatus;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.repository.CashOperationRepository;
import com.sirius.sirius.store.repository.CashRegisterReportRepository;
import com.sirius.sirius.store.repository.CashRegisterRepository;
import com.sirius.sirius.store.repository.CashRegisterShiftRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class CashRegisterService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final CashRegisterRepository registers;
    private final CashRegisterShiftRepository shifts;
    private final CashOperationRepository operations;
    private final CashRegisterReportRepository reports;
    private final HotelRepository hotels;
    private final LegalEntityRepository legalEntities;
    private final Clock clock;
    private final CashRegisterMapper registerMapper;
    private final CashOperationMapper operationMapper;
    private final CashReportSnapshotBuilder snapshotBuilder;
    private final CurrentUser currentUserProvider;
    private final HotelAccessService hotelAccess;

    @Value("${app.cash.auto-open-shift:true}")
    private boolean autoOpenShift;

    @Transactional(readOnly = true)
    public List<CashRegisterResponse> list(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        return registers.findAllByHotelIdOrderById(hotelId).stream()
                .map(registerMapper::toRegisterResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CashRegisterResponse getRegister(Long registerId) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        return registerMapper.toRegisterResponse(register(registerId));
    }

    public CashRegisterResponse create(CashRegisterRequest request) {
        HotelEntity hotel = hotels.findById(request.hotelId())
                .orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        LegalEntityEntity legalEntity = legalEntities.findById(request.legalEntityId())
                .orElseThrow(() -> new NotFoundException("Юридичну особу не знайдено"));
        validateRegisterCreation(hotel, legalEntity);

        CashRegisterEntity register = new CashRegisterEntity();
        register.setHotel(hotel);
        register.setLegalEntity(legalEntity);
        register.setName(request.name());
        if (request.currency() != null) {
            register.setCurrency(request.currency());
        }
        return registerMapper.toRegisterResponse(registers.save(register));
    }

    @Transactional(readOnly = true)
    public CashShiftResponse currentShift(Long registerId) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        register(registerId);
        return shifts.findFirstByCashRegisterIdOrderByOpenedAtDesc(registerId)
                .map(this::shiftDto)
                .orElse(null);
    }

    public CashShiftResponse openShift(Long registerId, CashShiftOpenRequest request) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        CashRegisterEntity register = registers.findByIdForUpdate(registerId)
                .orElseThrow(() -> new NotFoundException("Касу не знайдено"));
        validateCanOpenShift(register);
        if (shiftAlreadyOpen(registerId)) {
            throw new ConflictException("У касі вже відкрита зміна");
        }
        return shiftDto(shifts.save(createShift(register, request.openingBalance())));
    }

    public CashOperationResponse serviceOperation(
            Long registerId,
            Long shiftId,
            boolean incoming,
            CashServiceOperationRequest request
    ) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        CashRegisterShiftEntity shift = openShiftForUpdate(registerId, shiftId);
        if (!incoming && currentCash(shift).compareTo(request.amount()) < 0) {
            throw new ConflictException("Недостатньо готівки в касі для цієї видачі");
        }
        CashOperationType type = incoming ? CashOperationType.SERVICE_IN : CashOperationType.SERVICE_OUT;
        CashOperationEntity saved = operations.save(operation(
                shift, type, PaymentMethod.CASH, request.amount(), request.description(), null, null));
        return operationMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CashOperationResponse> shiftOperations(Long registerId, Long shiftId) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        ensureShift(registerId, shiftId);
        return operations.findAllByShiftIdOrderByOperationDateDescIdDesc(shiftId).stream()
                .map(operationMapper::toResponse)
                .toList();
    }

    public CashRegisterReportResponse xReport(Long registerId, Long shiftId) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        CashRegisterShiftEntity shift = openShiftForUpdate(registerId, shiftId);
        List<CashOperationEntity> items = operations.findAllByShiftIdOrderByOperationDateDescIdDesc(shiftId);
        CashShiftResponse summary = shiftDto(shift, items);
        CashRegisterResponse registerResponse = registerMapper.toRegisterResponse(shift.getCashRegister());
        List<CashOperationResponse> operationResponses = mapOperations(items);
        String snapshot = snapshotBuilder.build(registerResponse, summary, operationResponses, now());
        CashRegisterReportEntity report = saveReport(shift, CashReportType.X, snapshot);
        return reportResponse(report, summary, registerResponse, operationResponses, CashReportType.X, snapshot);
    }

    public CashRegisterReportResponse closeShift(
            Long registerId,
            Long shiftId,
            CashShiftCloseRequest request
    ) {
        if (!hotelAccess.canAccessCashRegister(registerId)) throw new ForbiddenException("No access to cash register");
        CashRegisterShiftEntity shift = openShiftForUpdate(registerId, shiftId);
        List<CashOperationEntity> items = operations.findAllByShiftIdOrderByOperationDateDescIdDesc(shiftId);
        LocalDateTime closedAt = closeShiftState(shift, items, request.actualBalance());
        CashRegisterShiftEntity saved = shifts.saveAndFlush(shift);
        CashShiftResponse summary = shiftDto(saved, items);
        CashRegisterResponse registerResponse = registerMapper.toRegisterResponse(saved.getCashRegister());
        List<CashOperationResponse> operationResponses = mapOperations(items);
        String snapshot = snapshotBuilder.build(registerResponse, summary, operationResponses, closedAt);
        CashRegisterReportEntity report = saveReport(saved, CashReportType.Z, snapshot);
        return reportResponse(report, summary, registerResponse, operationResponses, CashReportType.Z, snapshot);
    }

    @Transactional(readOnly = true)
    public CashOperationsReportResponse search(
            Long hotelId,
            Long legalEntityId,
            Long registerId,
            Long cashierId,
            CashOperationType type,
            PaymentMethod method,
            Long shiftId,
            LocalDateTime from,
            LocalDateTime to
    ) {
        Long scopedHotelId = hotelAccess.isAdmin() ? hotelId : hotelAccess.currentHotelId();
        if (!hotelAccess.isAdmin() && hotelId != null && !hotelId.equals(scopedHotelId)) {
            throw new ForbiddenException("No access to cash operations");
        }
        if (!hotelAccess.canSearchCashOperations(scopedHotelId, registerId)) throw new ForbiddenException("No access to cash operations");
        validateSearchRange(from, to);
        List<CashOperationEntity> found = operations.search(
                scopedHotelId, legalEntityId, registerId, cashierId, type, method, shiftId, from, to);
        List<CashLegalEntityTotalsResponse> totals = groupByLegalEntity(found).values().stream()
                .map(registerMapper::toLegalEntityTotals)
                .toList();
        return new CashOperationsReportResponse(from, to, mapOperations(found), totals);
    }

    public CashOperationEntity recordPayment(PaymentEntity payment) {
        if (payment.getMethod() == PaymentMethod.BALANCE) {
            return null;
        }
        Optional<CashOperationEntity> existing = operations.findByPaymentId(payment.getId());
        if (existing.isPresent()) {
            return existing.get();
        }
        FolioEntity folio = payment.getFolio();
        LegalEntityEntity legalEntity = resolvePaymentLegalEntity(folio);
        CashRegisterEntity register = findRegister(folio, legalEntity);
        CashRegisterShiftEntity shift = findOrOpenPaymentShift(register.getId());
        CashOperationType type = payment.getReversalOf() == null
                ? CashOperationType.PAYMENT
                : CashOperationType.REFUND;
        validateRefundCash(shift, payment, type);
        return operations.save(operation(
                shift, type, payment.getMethod(), payment.getAmount(), payment.getDescription(),
                payment, payment.getReversalOf()));
    }

    public CashOperationEntity recordBalanceDeposit(
            Long hotelId,
            Long legalEntityId,
            PaymentMethod method,
            BigDecimal amount,
            String description
    ) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        validateDepositMethod(method);
        CashRegisterEntity register = registers.findByHotel_IdAndLegalEntity_Id(hotelId, legalEntityId)
                .orElseThrow(() -> new ConflictException("Для юридичної особи не створена каса"));
        validateCanOpenShift(register);
        CashRegisterShiftEntity shift = shifts.findCurrentForUpdate(register.getId(), CashShiftStatus.OPEN)
                .orElseGet(() -> openShiftForPayment(register.getId()));
        CashOperationEntity deposit = operation(
                shift, CashOperationType.BALANCE_DEPOSIT, method, amount, description, null, null);
        return operations.save(deposit);
    }

    private void validateRegisterCreation(HotelEntity hotel, LegalEntityEntity legalEntity) {
        if (!hotel.getLegalEntities().contains(legalEntity)) {
            throw new ValidationException("Юридична особа не прив'язана до цього готелю");
        }
        if (!legalEntity.isActive()) {
            throw new ValidationException("Не можна створити касу для неактивної юридичної особи");
        }
        if (registers.existsByHotel_IdAndLegalEntity_Id(hotel.getId(), legalEntity.getId())) {
            throw new ConflictException("Каса для цієї юридичної особи вже існує");
        }
    }

    private void validateCanOpenShift(CashRegisterEntity register) {
        if (!register.isActive() || !register.getLegalEntity().isActive()) {
            throw new ConflictException("Каса або юридична особа неактивна");
        }
    }

    private boolean shiftAlreadyOpen(Long registerId) {
        return shifts.findFirstByCashRegisterIdAndStatusOrderByOpenedAtDesc(
                registerId, CashShiftStatus.OPEN).isPresent();
    }

    private CashRegisterShiftEntity createShift(CashRegisterEntity register, BigDecimal openingBalance) {
        CashRegisterShiftEntity shift = new CashRegisterShiftEntity();
        shift.setCashRegister(register);
        shift.setOpenedBy(requireCashier());
        shift.setOpenedAt(now());
        shift.setOpeningBalance(openingBalance);
        shift.setStatus(CashShiftStatus.OPEN);
        return shift;
    }

    private LocalDateTime closeShiftState(
            CashRegisterShiftEntity shift,
            List<CashOperationEntity> items,
            BigDecimal actualBalance
    ) {
        BigDecimal expected = currentCash(shift, items);
        LocalDateTime closedAt = now();
        shift.setClosingBalanceExpected(expected);
        shift.setClosingBalanceActual(actualBalance);
        shift.setDifference(actualBalance.subtract(expected));
        shift.setClosedBy(requireCashier());
        shift.setClosedAt(closedAt);
        shift.setStatus(CashShiftStatus.CLOSED);
        return closedAt;
    }

    private void validateSearchRange(LocalDateTime from, LocalDateTime to) {
        if (from != null && to != null && !to.isAfter(from)) {
            throw new ValidationException("Кінцева дата має бути пізніше початкової");
        }
    }

    private Map<Long, List<CashOperationEntity>> groupByLegalEntity(List<CashOperationEntity> operations) {
        Map<Long, List<CashOperationEntity>> grouped = new LinkedHashMap<>();
        for (CashOperationEntity operation : operations) {
            grouped.computeIfAbsent(operation.getLegalEntity().getId(), ignored -> new ArrayList<>())
                    .add(operation);
        }
        return grouped;
    }

    private List<CashOperationResponse> mapOperations(List<CashOperationEntity> operations) {
        return operations.stream().map(operationMapper::toResponse).toList();
    }

    private CashRegisterReportResponse reportResponse(
            CashRegisterReportEntity report,
            CashShiftResponse summary,
            CashRegisterResponse register,
            List<CashOperationResponse> operationResponses,
            CashReportType type,
            String snapshot
    ) {
        return new CashRegisterReportResponse(
                report.getId(), type, report.getCreatedAt(), snapshot, summary, register, operationResponses);
    }

    private LegalEntityEntity resolvePaymentLegalEntity(FolioEntity folio) {
        LegalEntityEntity legalEntity = folio == null ? null : folio.getServiceProvider();
        if (legalEntity == null) {
            throw new ConflictException("Не визначено юридичну особу рахунку. Вкажіть постачальника послуг перед оплатою.");
        }
        if (!legalEntity.isActive()) {
            throw new ConflictException("Юридична особа рахунку неактивна");
        }
        return legalEntity;
    }

    private CashRegisterEntity findRegister(FolioEntity folio, LegalEntityEntity legalEntity) {
        return registers.findByHotel_IdAndLegalEntity_Id(folio.getHotel().getId(), legalEntity.getId())
                .orElseThrow(() -> new ConflictException("Для юридичної особи не створена каса"));
    }

    private CashRegisterShiftEntity findOrOpenPaymentShift(Long registerId) {
        return shifts.findCurrentForUpdate(registerId, CashShiftStatus.OPEN)
                .orElseGet(() -> openShiftForPayment(registerId));
    }

    private void validateRefundCash(CashRegisterShiftEntity shift, PaymentEntity payment, CashOperationType type) {
        if (type == CashOperationType.REFUND
                && payment.getMethod() == PaymentMethod.CASH
                && currentCash(shift).compareTo(payment.getAmount().abs()) < 0) {
            throw new ConflictException("Недостатньо готівки в касі для повернення");
        }
    }

    private void validateDepositMethod(PaymentMethod method) {
        if (method == null || method == PaymentMethod.BALANCE) {
            throw new ValidationException("Deposit payment method must be CASH, CARD or BANK_TRANSFER");
        }
    }

    private CashRegisterShiftEntity openShiftForPayment(Long registerId) {
        CashRegisterEntity register = registers.findByIdForUpdate(registerId)
                .orElseThrow(() -> new NotFoundException("Касу не знайдено"));
        validateCanOpenShift(register);
        return shifts.findCurrentForUpdate(registerId, CashShiftStatus.OPEN)
                .orElseGet(() -> createPaymentShift(register));
    }

    private CashRegisterShiftEntity createPaymentShift(CashRegisterEntity register) {
        if (!autoOpenShift) {
            throw new ConflictException("Касова зміна не відкрита");
        }
        return shifts.save(createShift(register, ZERO));
    }

    private CashOperationEntity operation(
            CashRegisterShiftEntity shift,
            CashOperationType type,
            PaymentMethod method,
            BigDecimal amount,
            String description,
            PaymentEntity payment,
            PaymentEntity reversal
    ) {
        CashOperationEntity operation = new CashOperationEntity();
        operation.setCashRegister(shift.getCashRegister());
        operation.setShift(shift);
        operation.setLegalEntity(shift.getCashRegister().getLegalEntity());
        operation.setOperationType(type);
        operation.setPaymentMethod(method);
        operation.setAmount(amount.abs());
        operation.setDescription(description);
        operation.setOperationDate(now());
        operation.setPayment(payment);
        operation.setFolio(payment == null ? null : payment.getFolio());
        operation.setReservation(payment == null || payment.getFolio() == null
                ? null
                : payment.getFolio().getReservation());
        operation.setPerformedBy(requireCashier());
        if (reversal != null) {
            operations.findByPaymentId(reversal.getId()).ifPresent(operation::setReversalOf);
        }
        return operation;
    }

    private CashRegisterShiftEntity openShiftForUpdate(Long registerId, Long shiftId) {
        CashRegisterShiftEntity shift = shifts.findByIdForUpdate(shiftId)
                .orElseThrow(() -> new NotFoundException("Зміну не знайдено"));
        validateShiftBelongsToRegister(shift, registerId);
        if (shift.getStatus() != CashShiftStatus.OPEN) {
            throw new ConflictException("Касова зміна вже закрита");
        }
        return shift;
    }

    private CashRegisterShiftEntity ensureShift(Long registerId, Long shiftId) {
        CashRegisterShiftEntity shift = shifts.findByIdWithCashRegister(shiftId)
                .orElseThrow(() -> new NotFoundException("Зміну не знайдено"));
        validateShiftBelongsToRegister(shift, registerId);
        return shift;
    }

    private void validateShiftBelongsToRegister(CashRegisterShiftEntity shift, Long registerId) {
        if (!shift.getCashRegister().getId().equals(registerId)) {
            throw new ValidationException("Зміна не належить цій касі");
        }
    }

    private CashRegisterEntity register(Long id) {
        return registers.findById(id).orElseThrow(() -> new NotFoundException("Касу не знайдено"));
    }

    private BigDecimal currentCash(CashRegisterShiftEntity shift) {
        List<CashOperationEntity> items = operations.findAllByShiftIdOrderByOperationDateDescIdDesc(shift.getId());
        return currentCash(shift, items);
    }

    private BigDecimal currentCash(CashRegisterShiftEntity shift, List<CashOperationEntity> items) {
        BigDecimal total = shift.getOpeningBalance();
        for (CashOperationEntity operation : items) {
            if (operation.getPaymentMethod() != PaymentMethod.CASH) {
                continue;
            }
            total = cashAfterOperation(total, operation);
        }
        return total;
    }

    private BigDecimal cashAfterOperation(BigDecimal total, CashOperationEntity operation) {
        return switch (operation.getOperationType()) {
            case PAYMENT, SERVICE_IN, BALANCE_DEPOSIT -> total.add(operation.getAmount());
            case REFUND, SERVICE_OUT -> total.subtract(operation.getAmount());
        };
    }

    private CashShiftResponse shiftDto(CashRegisterShiftEntity shift) {
        List<CashOperationEntity> items = operations.findAllByShiftIdOrderByOperationDateDescIdDesc(shift.getId());
        return shiftDto(shift, items);
    }

    private CashShiftResponse shiftDto(CashRegisterShiftEntity shift, List<CashOperationEntity> items) {
        BigDecimal currentCash = currentCash(shift, items);
        return registerMapper.toShiftResponse(shift, items, currentCash);
    }

    private CashRegisterReportEntity saveReport(
            CashRegisterShiftEntity shift,
            CashReportType type,
            String snapshot
    ) {
        CashRegisterReportEntity report = new CashRegisterReportEntity();
        report.setShift(shift);
        report.setReportType(type);
        report.setSnapshot(snapshot);
        report.setGeneratedBy(requireCashier());
        return reports.save(report);
    }

    private UserEntity requireCashier() {
        UserEntity user = currentUserProvider.getOrNull();
        if (user != null) {
            return user;
        }
        throw new ConflictException("Потрібна авторизація касира");
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
