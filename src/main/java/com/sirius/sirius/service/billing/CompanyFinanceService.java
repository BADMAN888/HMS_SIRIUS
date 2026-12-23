package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.CompanyFinanceDtos.*;
import com.sirius.sirius.exception.*;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.service.CompanyHistoryService;
import com.sirius.sirius.service.CompanyService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.repository.*;
import com.sirius.sirius.store.enums.FolioStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class CompanyFinanceService {
    private final CompanyRepository companies;
    private final CompanyService companyService;
    private final CompanyHotelSettingsRepository settings;
    private final HotelRepository hotels;
    private final LegalEntityRepository legal;
    private final FolioRepository folios;
    private final AccrualRepository accruals;
    private final FolioDocumentRepository documents;
    private final CompanyTransferRepository transfers;
    private final CompanyHistoryRepository history;
    private final ReservationRepository reservations;
    private final GroupBookingRepository groups;
    private final HotelAccessService access;
    private final CompanyHistoryService audit;
    private final Clock clock;

    private CompanyEntity require(Long companyId, Long hotelId) {
        if (!access.canAccessHotel(hotelId)) throw new ForbiddenException("Немає доступу до готелю");
        companyService.findById(companyId);
        return companies.findById(companyId).orElseThrow(() -> new NotFoundException("Компанію не знайдено"));
    }
    private FolioEntity openFolio(Long companyId, Long hotelId) {
        return folios.findFirstByCompanyIdAndHotelIdAndStatusOrderByIdDesc(companyId, hotelId, FolioStatus.OPEN).orElse(null);
    }
    @Transactional(readOnly = true)
    public Settings settings(Long companyId, Long hotelId) {
        require(companyId, hotelId);
        var config = settings.findByCompanyIdAndHotelId(companyId, hotelId).orElse(null);
        var folio = openFolio(companyId, hotelId);
        BigDecimal limit = config == null ? BigDecimal.ZERO : config.getCreditLimit();
        BigDecimal balance = folio == null ? BigDecimal.ZERO : folio.getBalance();
        return new Settings(hotelId, limit, config != null && config.isAutoTransfer(),
                config == null || config.getProvider() == null ? null : config.getProvider().getId(),
                folio == null ? null : folio.getId(), balance, limit.subtract(balance.max(BigDecimal.ZERO)).max(BigDecimal.ZERO),
                config != null && config.isPrepaymentRequired(), config == null ? BigDecimal.ZERO : config.getPrepaymentPercentage(),
                config == null || config.isInvoiceAllowed(), config == null ? 0 : config.getPaymentTermDays(),
                config == null ? null : config.getPaymentMethod());
    }
    public Settings save(Long companyId, Long hotelId, SettingsRequest request) {
        var company = require(companyId, hotelId);
        var hotel = hotels.findByIdForUpdate(hotelId).orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        var provider = legal.findById(request.providerId()).orElseThrow(() -> new NotFoundException("Постачальника не знайдено"));
        if (!provider.isActive() || !legal.existsByIdAndHotels_Id(provider.getId(), hotelId))
            throw new ValidationException("Оберіть активного постачальника готелю");
        var config = settings.lock(companyId, hotelId).orElseGet(CompanyHotelSettings::new);
        var folio = openFolio(companyId, hotelId);
        if (folio != null) {
            folio = folios.findByIdForUpdate(folio.getId()).orElseThrow();
            if (request.creditLimit().compareTo(folio.getBalance().max(BigDecimal.ZERO)) < 0)
                throw new ConflictException("Ліміт менший за поточну заборгованість");
            if (folio.getServiceProvider() != null && !folio.getServiceProvider().getId().equals(provider.getId()))
                throw new ConflictException("Постачальника відкритого рахунку змінити неможливо");
        }
        audit.record(company, "creditLimit:" + hotelId, config.getId() == null ? null : config.getCreditLimit(), request.creditLimit());
        audit.record(company, "autoTransfer:" + hotelId, config.getId() == null ? null : config.isAutoTransfer(), request.autoTransfer());
        audit.record(company, "provider:" + hotelId, config.getProvider() == null ? null : config.getProvider().getId(), provider.getId());
        audit.record(company, "prepaymentRequired:" + hotelId, config.getId() == null ? null : config.isPrepaymentRequired(), request.prepaymentRequired());
        audit.record(company, "prepaymentPercentage:" + hotelId, config.getId() == null ? null : config.getPrepaymentPercentage(), request.prepaymentPercentage());
        audit.record(company, "invoiceAllowed:" + hotelId, config.getId() == null ? null : config.isInvoiceAllowed(), request.invoiceAllowed());
        audit.record(company, "paymentTermDays:" + hotelId, config.getId() == null ? null : config.getPaymentTermDays(), request.paymentTermDays());
        audit.record(company, "paymentMethod:" + hotelId, config.getPaymentMethod(), request.paymentMethod());
        config.setCompany(company); config.setHotel(hotel);  config.setCreditLimit(request.creditLimit());
        config.setAutoTransfer(request.autoTransfer()); config.setProvider(provider);
        if (request.prepaymentRequired() != null) config.setPrepaymentRequired(request.prepaymentRequired());
        if (request.prepaymentPercentage() != null) config.setPrepaymentPercentage(request.prepaymentPercentage());
        if (request.invoiceAllowed() != null) config.setInvoiceAllowed(request.invoiceAllowed());
        if (request.paymentTermDays() != null) config.setPaymentTermDays(request.paymentTermDays());
        config.setPaymentMethod(request.paymentMethod());
        settings.save(config);
        return settings(companyId, hotelId);
    }
    public Long open(Long companyId, Long hotelId) {
        var company = require(companyId, hotelId);
        var config = lockedSettings(companyId, hotelId);
        if (!company.isActive()) throw new ConflictException("Компанія закрита");
        return target(company, config).getId();
    }
    private CompanyHotelSettings lockedSettings(Long companyId, Long hotelId) {
        return settings.lock(companyId, hotelId).orElseThrow(() -> new ConflictException("Спочатку налаштуйте рахунок компанії"));
    }
    private FolioEntity target(CompanyEntity company, CompanyHotelSettings config) {
        Long hotelId = config.getHotel().getId();
        var existing = openFolio(company.getId(), hotelId);
        if (existing != null) return folios.findByIdForUpdate(existing.getId()).orElseThrow();
        if (config.getProvider() == null) throw new ConflictException("Оберіть постачальника готелю");
        var folio = FolioEntity.builder().hotel(config.getHotel()).company(company).recipient(company).payer(company)
                .serviceProvider(config.getProvider()).status(FolioStatus.OPEN)
                .totalAmount(BigDecimal.ZERO).paidAmount(BigDecimal.ZERO).build();
        return folios.save(folio);
    }
    public void validateDirect(FolioEntity folio, BigDecimal amount) {
        if (folio == null || folio.getCompany() == null) return;
        var company = folio.getCompany();
        if (!company.isActive()) throw new ConflictException("Компанія закрита");
        var config = settings.findByCompanyIdAndHotelId(company.getId(), folio.getHotel().getId())
                .orElseThrow(() -> new ConflictException("Спочатку налаштуйте рахунок компанії"));
        if (folio.getBalance().add(amount).max(BigDecimal.ZERO).compareTo(config.getCreditLimit()) > 0)
            throw new ConflictException("Перевищено кредитний ліміт компанії");
        editable(folio);
    }
    public void routeNew(List<AccrualEntity> rows) {
        for (var row : rows) {
            var r = row.getReservation();
            if (r == null || r.getOperatorCompany() == null || !r.getOperatorCompany().isActive() || !row.isActive()) continue;
            Long companyId = r.getOperatorCompany().getId(), hotelId = row.getHotel().getId();
            var config = settings.lock(companyId, hotelId).orElse(null);
            if (config == null || !config.isAutoTransfer()) continue;
            if (r.getRate() != null && !"UAH".equals(r.getRate().getCurrency()))
                throw new ConflictException("Рахунок компанії підтримує UAH");
            move(row, r.getOperatorCompany(), config, true);
        }
    }
    public void transfer(Long companyId, Long hotelId, List<Long> ids, boolean returning) {
        var company = require(companyId, hotelId);
        var config = lockedSettings(companyId, hotelId);
        for (Long id : ids.stream().distinct().sorted().toList()) {
            var row = accruals.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Нарахування не знайдено"));
            if (!row.getHotel().getId().equals(hotelId) || row.getReservation() == null ||
                    row.getReservation().getOperatorCompany() == null ||
                    !row.getReservation().getOperatorCompany().getId().equals(companyId) || !row.isActive())
                throw new ConflictException("Нарахування не належить активному бронюванню цієї компанії");
            if (returning) returnToGuest(row, company); else {
                if (!company.isActive()) throw new ConflictException("Компанія закрита");
                if (row.getReservation().getRate() != null && !"UAH".equals(row.getReservation().getRate().getCurrency()))
                    throw new ConflictException("Рахунок компанії підтримує UAH");
                move(row, company, config, false);
            }
        }
    }
    private void editable(FolioEntity folio) {
        if (folio != null && (folio.getStatus() != FolioStatus.OPEN || documents.existsByFolioIdAndStatus(folio.getId(), "ISSUED")))
            throw new ConflictException("Рахунок закритий або має випущений документ");
    }
    private void move(AccrualEntity row, CompanyEntity company, CompanyHotelSettings config, boolean automatic) {
        var target = target(company, config);
        var from = row.getFolio();
        if (from != null && from.getId().equals(target.getId())) return;
        if (from != null && from.getCompany() != null) throw new ConflictException("Нарахування вже на рахунку компанії");
        if (from != null) from = folios.findByIdForUpdate(from.getId()).orElseThrow();
        editable(from); editable(target);
        BigDecimal projected = target.getBalance().add(row.getAmount()).max(BigDecimal.ZERO);
        if (projected.compareTo(config.getCreditLimit()) > 0)
            throw new ConflictException("Перевищено кредитний ліміт компанії");
        if (from != null) {
            if (from.getBalance().compareTo(row.getAmount()) < 0)
                throw new ConflictException("Перенесення створить переплату на вихідному рахунку");
            from.setTotalAmount(from.getTotalAmount().subtract(row.getAmount()));
        }
        target.setTotalAmount(target.getTotalAmount().add(row.getAmount()));
        row.setFolio(target); accruals.save(row);
        log(row, company, from, target, automatic, false);
    }
    private void returnToGuest(AccrualEntity row, CompanyEntity company) {
        var from = row.getFolio();
        if (from == null || from.getCompany() == null || !from.getCompany().getId().equals(company.getId()))
            throw new ConflictException("Нарахування не на рахунку компанії");
        from = folios.findByIdForUpdate(from.getId()).orElseThrow();
        editable(from);
        var original = transfers.findFirstByAccrualIdAndCompanyIdAndReturnedFalseOrderByIdDesc(row.getId(), company.getId())
                .orElseThrow(() -> new ConflictException("Історію перенесення не знайдено"));
        var to = original.getFromFolio();
        if (to != null) { to = folios.findByIdForUpdate(to.getId()).orElseThrow(); editable(to); }
        if (from.getBalance().compareTo(row.getAmount()) < 0)
            throw new ConflictException("Повернення створить переплату на рахунку компанії");
        from.setTotalAmount(from.getTotalAmount().subtract(row.getAmount()));
        if (to != null) to.setTotalAmount(to.getTotalAmount().add(row.getAmount()));
        row.setFolio(to); accruals.save(row); log(row, company, from, to, false, true);
    }
    private void log(AccrualEntity row, CompanyEntity company, FolioEntity from, FolioEntity to, boolean auto, boolean returned) {
        var log = new CompanyTransferEntity(); log.setAccrual(row); log.setCompany(company);
        log.setFromFolio(from); log.setToFolio(to); log.setAutomatic(auto); log.setReturned(returned);
        log.setTransferredAt(LocalDateTime.now(clock)); transfers.save(log);
    }
    @Transactional(readOnly = true)
    public List<History> history(Long companyId, Long hotelId) {
        require(companyId, hotelId);
        return history.findAllByCompanyIdOrderByChangedAtDescIdDesc(companyId).stream()
                .map(h -> new History(h.getId(), h.getUserName(), h.getField(), h.getOldValue(), h.getNewValue(), h.getChangedAt())).toList();
    }
    @Transactional(readOnly = true)
    public List<Transfer> transferHistory(Long companyId, Long hotelId) {
        require(companyId, hotelId);
        return transfers.findAllByCompanyIdOrderByTransferredAtDescIdDesc(companyId).stream()
                .filter(t -> t.getAccrual().getHotel().getId().equals(hotelId))
                .map(t -> new Transfer(t.getId(), t.getAccrual().getId(),
                        t.getAccrual().getReservation() == null ? null : t.getAccrual().getReservation().getId(),
                        t.getFromFolio() == null ? null : t.getFromFolio().getId(),
                        t.getToFolio() == null ? null : t.getToFolio().getId(),
                        t.getTransferredAt(), t.isAutomatic(), t.isReturned())).toList();
    }
    @Transactional(readOnly = true)
    public List<Account> accounts(Long companyId, Long hotelId) {
        require(companyId, hotelId);
        return folios.findAllByCompanyIdAndHotelIdOrderByIdDesc(companyId, hotelId).stream()
                .map(f -> new Account(f.getId(), f.getStatus().name(), f.getTotalAmount(), f.getPaidAmount(),
                        f.getBalance(), f.getCreatedAt())).toList();
    }
    @Transactional(readOnly = true)
    public List<Group> groups(Long companyId, Long hotelId) {
        require(companyId, hotelId);
        return groups.findAllByOperatorCompanyIdAndHotelIdOrderByCheckInDesc(companyId, hotelId).stream()
                .map(g -> new Group(g.getId(), g.getReference(), g.getGroupName(), g.getCheckIn(), g.getCheckOut())).toList();
    }
    @Transactional(readOnly = true)
    public Page<Charge> charges(Long companyId, Long hotelId, Pageable pageable) {
        require(companyId, hotelId);
        return accruals.findAllByReservation_OperatorCompany_IdAndHotel_IdAndReversedFalseAndReversalOfIsNull(companyId, hotelId, pageable)
                .map(a -> new Charge(a.getId(), a.getReservation().getId(), a.getFolio() == null ? null : a.getFolio().getId(),
                        a.getName(), a.getServiceDate(), a.getAmount()));
    }
    @Transactional(readOnly = true)
    public Page<Booking> bookings(Long companyId, Long hotelId, Pageable pageable) {
        require(companyId, hotelId);
        return reservations.findAllByOperatorCompanyIdAndRoom_Hotel_Id(companyId, hotelId, pageable)
                .map(r -> new Booking(r.getId(), r.getConfirmationNumber(), hotelId, r.getCheckIn(), r.getCheckOut(),
                        r.getStatus(), r.getGroupBooking() == null ? null : r.getGroupBooking().getId(),
                        r.getGroupBooking() == null ? null : r.getGroupBooking().getGroupName()));
    }
}
