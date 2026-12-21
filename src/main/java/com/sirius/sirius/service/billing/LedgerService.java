package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.LedgerDtos.*;
import com.sirius.sirius.exception.*;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class LedgerService {
    private final LedgerAccountRepository accounts;
    private final LedgerSettingsRepository settings;
    private final JournalEntryRepository entries;
    private final JournalLineRepository lines;
    private final LegalEntityRepository entities;
    private final HotelAccessService hotelAccess;
    private final FolioDocumentRepository documents;
    private final Clock clock;
    public boolean isDocumentPosted(Long id) { return entries.findByDocumentId(id).isPresent(); }

    public List<Account> accounts(Long hotelId, Long entityId) {
        scope(hotelId, entityId);
        return accounts.findAllByLegalEntityIdOrderByCodeAsc(entityId).stream().map(this::account).toList();
    }
    @Transactional
    public Account createAccount(Long hotelId, Long entityId, AccountRequest request) {
        lock(hotelId, entityId);
        String code = request.code().trim();
        if (accounts.existsByLegalEntityIdAndCode(entityId, code)) throw new ConflictException("Код рахунку вже існує");
        var a = new LedgerAccountEntity();
        a.setLegalEntityId(entityId); a.setCode(code); a.setName(request.name().trim()); a.setActive(request.active());
        return account(accounts.save(a));
    }
    @Transactional
    public Account updateAccount(Long hotelId, Long entityId, Long id, AccountRequest request) {
        lock(hotelId, entityId);
        var a = accountFor(entityId, id);
        if (!a.getCode().equals(request.code().trim())) throw new ValidationException("Код наявного рахунку не змінюється");
        a.setName(request.name().trim()); a.setActive(request.active());
        return account(accounts.save(a));
    }
    public Settings settings(Long hotelId, Long entityId) {
        scope(hotelId, entityId);
        return settings.findById(entityId).map(this::settingsResponse).orElse(null);
    }
    @Transactional
    public Settings saveSettings(Long hotelId, Long entityId, SettingsRequest request) {
        lock(hotelId, entityId);
        activeAccount(entityId, request.receivableAccountId());
        activeAccount(entityId, request.revenueAccountId());
        if (request.taxAccountId() != null) activeAccount(entityId, request.taxAccountId());
        for (Long id : Arrays.asList(request.cashAccountId(), request.cardAccountId(), request.bankAccountId(), request.balanceAccountId(), request.advanceAccountId())) {
            if (id != null) {
                activeAccount(entityId, id);
                if (id.equals(request.receivableAccountId())) throw new ValidationException("Рахунок оплати має відрізнятися від дебіторського");
            }
        }
        if (Objects.equals(request.receivableAccountId(), request.revenueAccountId())
                || Objects.equals(request.receivableAccountId(), request.taxAccountId())
                || Objects.equals(request.revenueAccountId(), request.taxAccountId()))
            throw new ValidationException("Вкажіть різні рахунки для кожної ролі");
        var s = settings.findById(entityId).orElseGet(LedgerSettingsEntity::new);
        if (s.getClosedThrough() != null && (request.closedThrough() == null || request.closedThrough().isBefore(s.getClosedThrough())))
            throw new ValidationException("Закритий період не можна відкрити через налаштування");
        s.setLegalEntityId(entityId); s.setReceivableAccountId(request.receivableAccountId());
        s.setRevenueAccountId(request.revenueAccountId()); s.setTaxAccountId(request.taxAccountId());
        s.setAutomaticPosting(request.automaticPosting()); s.setClosedThrough(request.closedThrough());
        s.setAutomaticPayments(request.automaticPayments()); s.setCashAccountId(request.cashAccountId());
        s.setCardAccountId(request.cardAccountId()); s.setBankAccountId(request.bankAccountId()); s.setBalanceAccountId(request.balanceAccountId());
        s.setAdvanceAccountId(request.advanceAccountId());
        return settingsResponse(settings.save(s));
    }
    public List<Entry> journal(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        return entries.findAllByHotelIdOrderByEntryDateDescIdDesc(hotelId).stream().map(this::response).toList();
    }
    @Transactional
    public Entry post(Long hotelId, EntryRequest request) {
        lock(hotelId, request.legalEntityId());
        return response(create(hotelId, request.legalEntityId(), request.entryDate(), request.description(),
                null, null, request.lines()));
    }
    @Transactional
    public Entry reverse(Long id, String reason) {
        return reverse(id, reason, false);
    }
    private Entry reverse(Long id, String reason, boolean businessOperation) {
        var original = entries.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Проводку не знайдено"));
        lock(original.getHotelId(), original.getLegalEntityId());
        if (!businessOperation && (original.getDocumentId() != null || original.getPaymentId() != null))
            throw new ConflictException("Сторнуйте вихідний документ або оплату");
        if (original.getReversalOfId() != null || entries.existsByReversalOfId(id))
            throw new ConflictException("Проводку вже сторновано або вона є сторно");
        var reversed = lines.findAllByEntryIdOrderByIdAsc(id).stream()
                .map(l -> new LineRequest(l.getAccountId(), l.getCredit(), l.getDebit())).toList();
        return response(create(original.getHotelId(), original.getLegalEntityId(), LocalDate.now(clock),
                "Сторно #" + id + ": " + reason, null, id, reversed, false));
    }
    @Transactional
    public void postDocument(FolioDocumentEntity doc, boolean automaticOnly) {
        Long entityId = doc.getSellerId();
        if (entityId == null) {
            if (automaticOnly) return;
            throw new ValidationException("У старому документі не зафіксовано юридичну особу");
        }
        if (automaticOnly && settings.findById(entityId).map(s -> !s.isAutomaticPosting()).orElse(true)) return;
        lock(doc.getHotelId(), entityId);
        var s = settings.findById(entityId).orElse(null);
        if (automaticOnly && (s == null || !s.isAutomaticPosting())) return;
        if (s == null) throw new ValidationException("Налаштуйте рахунки проведень");
        if (!"ISSUED".equals(doc.getStatus())) throw new ConflictException("Документ анульовано");
        if (entries.findByDocumentId(doc.getId()).isPresent()) {
            if (automaticOnly) return;
            throw new ConflictException("Документ уже проведено");
        }
        var posting = new ArrayList<LineRequest>();
        posting.add(new LineRequest(s.getReceivableAccountId(), doc.getTotalAmount(), BigDecimal.ZERO));
        if (doc.getNetAmount().signum() > 0) posting.add(new LineRequest(s.getRevenueAccountId(), BigDecimal.ZERO, doc.getNetAmount()));
        if (doc.getTaxAmount().signum() > 0) {
            if (s.getTaxAccountId() == null) throw new ValidationException("Не вказано рахунок податків");
            posting.add(new LineRequest(s.getTaxAccountId(), BigDecimal.ZERO, doc.getTaxAmount()));
        }
        create(doc.getHotelId(), entityId, doc.getIssuedAt().toLocalDate(), "Виписка #" + doc.getId(),
                doc.getId(), null, posting);
    }
    @Transactional
    public Entry postExistingDocument(Long id) {
        var doc = documents.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Документ не знайдено"));
        postDocument(doc, false);
        return response(entries.findByDocumentId(id).orElseThrow());
    }
    @Transactional
    public void postPayment(PaymentEntity payment) {
        if (payment.getId() == null || entries.findByPaymentId(payment.getId()).isPresent()) return;
        Long hotelId = payment.getFolio().getHotel().getId();
        Long entityId;
        Long debitAccount;
        Long creditAccount;
        BigDecimal amount = payment.getAmount().abs();
        if (payment.getReversalOf() != null) {
            var original = entries.findByPaymentId(payment.getReversalOf().getId()).orElse(null);
            if (original == null) return;
            entityId = original.getLegalEntityId();
            lock(hotelId, entityId);
            if (entries.existsByReversalOfId(original.getId())) throw new ConflictException("Проводку оплати вже сторновано");
            var originalLines = lines.findAllByEntryIdOrderByIdAsc(original.getId());
            if (originalLines.size() != 2) throw new ConflictException("Некоректна проводка оплати");
            debitAccount = originalLines.get(1).getAccountId();
            creditAccount = originalLines.get(0).getAccountId();
        } else {
            var seller = payment.getFolio().getServiceProvider();
            if (seller == null) return;
            entityId = seller.getId();
            var configured = settings.findById(entityId).orElse(null);
            if (configured == null || !configured.isAutomaticPayments()) return;
            lock(hotelId, entityId);
            var s = settings.findById(entityId).orElseThrow();
            debitAccount = switch (payment.getMethod()) {
                case CASH -> s.getCashAccountId();
                case CARD -> s.getCardAccountId();
                case BANK_TRANSFER -> s.getBankAccountId();
                case BALANCE -> s.getBalanceAccountId();
            };
            creditAccount = s.getReceivableAccountId();
            if (debitAccount == null) throw new ValidationException("Не налаштовано рахунок для методу оплати");
        }
        if (amount.signum() == 0) return;
        var e = create(hotelId, entityId, payment.getPaidAt().toLocalDate(),
                (payment.getReversalOf() == null ? "Оплата #" : "Повернення #") + payment.getId(),
                null, null, List.of(new LineRequest(debitAccount, amount, BigDecimal.ZERO),
                        new LineRequest(creditAccount, BigDecimal.ZERO, amount)), payment.getReversalOf() == null);
        e.setPaymentId(payment.getId());
        entries.save(e);
    }
    @Transactional
    public void transferPaymentToAdvance(PaymentEntity payment) {
        if (payment.getReversalOf() == null || entries.findByPaymentId(payment.getId()).isPresent()) return;
        var original = entries.findByPaymentId(payment.getReversalOf().getId()).orElse(null);
        if (original == null) return;
        Long entityId = original.getLegalEntityId(), hotelId = original.getHotelId();
        lock(hotelId, entityId);
        if (entries.existsByReversalOfId(original.getId())) throw new ConflictException("Проводку оплати вже сторновано");
        var s = settings.findById(entityId).orElseThrow();
        if (s.getAdvanceAccountId() == null) throw new ValidationException("Не вказано рахунок авансів");
        var originalLines = lines.findAllByEntryIdOrderByIdAsc(original.getId());
        if (originalLines.size() != 2) throw new ConflictException("Некоректна проводка оплати");
        Long receivable = originalLines.get(1).getAccountId();
        if (receivable.equals(s.getAdvanceAccountId())) throw new ValidationException("Рахунок авансів має відрізнятися");
        BigDecimal amount = payment.getAmount().abs();
        var e = create(hotelId, entityId, payment.getPaidAt().toLocalDate(), "Перенесення на аванс #" + payment.getId(),
                null, null, List.of(new LineRequest(receivable, amount, BigDecimal.ZERO),
                        new LineRequest(s.getAdvanceAccountId(), BigDecimal.ZERO, amount)), false);
        e.setPaymentId(payment.getId());
        entries.save(e);
    }
    @Transactional
    public void reverseDocument(Long id, String reason) {
        entries.findByDocumentId(id).ifPresent(e -> {
            if (!entries.existsByReversalOfId(e.getId())) reverse(e.getId(), reason, true);
        });
    }
    public List<Balance> trialBalance(Long hotelId, Long entityId, LocalDate from, LocalDate to) {
        scope(hotelId, entityId);
        if (from != null && to != null && from.isAfter(to)) throw new ValidationException("Некоректний період");
        Map<Long, JournalLineRepository.AccountTotals> totals = new HashMap<>();
        for (var t : lines.totals(hotelId, entityId, from == null ? LocalDate.of(1, 1, 1) : from,
                to == null ? LocalDate.of(9999, 12, 31) : to)) totals.put(t.getAccountId(), t);
        return accounts.findAllByLegalEntityIdOrderByCodeAsc(entityId).stream().map(a -> {
            var t = totals.get(a.getId());
            return new Balance(a.getId(), a.getCode(), a.getName(), t == null ? BigDecimal.ZERO : t.getDebit(),
                    t == null ? BigDecimal.ZERO : t.getCredit());
        }).toList();
    }
    private JournalEntryEntity create(Long hotelId, Long entityId, LocalDate date, String description,
                                      Long documentId, Long reversalId, List<LineRequest> rows) {
        return create(hotelId, entityId, date, description, documentId, reversalId, rows, true);
    }
    private JournalEntryEntity create(Long hotelId, Long entityId, LocalDate date, String description,
                                      Long documentId, Long reversalId, List<LineRequest> rows, boolean requireActive) {
        var closed = settings.findById(entityId).map(LedgerSettingsEntity::getClosedThrough).orElse(null);
        if (closed != null && !date.isAfter(closed)) throw new ConflictException("Період проведення закрито");
        BigDecimal debit = BigDecimal.ZERO, credit = BigDecimal.ZERO;
        for (var l : rows) {
            if (requireActive) activeAccount(entityId, l.accountId()); else accountFor(entityId, l.accountId());
            if (l.debit() == null || l.credit() == null || l.debit().scale() > 2 || l.credit().scale() > 2
                    || l.debit().signum() < 0 || l.credit().signum() < 0
                    || (l.debit().signum() > 0) == (l.credit().signum() > 0))
                throw new ValidationException("Кожен рядок повинен мати лише дебет або кредит");
            debit = debit.add(l.debit()); credit = credit.add(l.credit());
        }
        if (rows.size() < 2 || debit.signum() == 0 || debit.compareTo(credit) != 0)
            throw new ValidationException("Дебет і кредит повинні збігатися");
        var e = new JournalEntryEntity();
        e.setHotelId(hotelId); e.setLegalEntityId(entityId); e.setEntryDate(date);
        e.setDescription(description.length() > 500 ? description.substring(0, 500) : description);
        e.setDocumentId(documentId); e.setReversalOfId(reversalId);
        e = entries.save(e);
        for (var row : rows) {
            var l = new JournalLineEntity(); l.setEntryId(e.getId()); l.setAccountId(row.accountId());
            l.setDebit(row.debit()); l.setCredit(row.credit()); lines.save(l);
        }
        return e;
    }
    private void scope(Long hotelId, Long entityId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        if (!entities.existsByIdAndHotels_Id(entityId, hotelId)) throw new NotFoundException("Юридична особа не належить готелю");
    }
    private void lock(Long hotelId, Long entityId) {
        scope(hotelId, entityId);
        entities.findByIdForUpdate(entityId).orElseThrow(() -> new NotFoundException("Юридичну особу не знайдено"));
    }
    private LedgerAccountEntity accountFor(Long entityId, Long id) {
        return accounts.findById(id).filter(a -> a.getLegalEntityId().equals(entityId))
                .orElseThrow(() -> new NotFoundException("Бухгалтерський рахунок не знайдено"));
    }
    private void activeAccount(Long entityId, Long id) {
        if (!accountFor(entityId, id).isActive()) throw new ValidationException("Бухгалтерський рахунок неактивний");
    }
    private Account account(LedgerAccountEntity a) { return new Account(a.getId(), a.getLegalEntityId(), a.getCode(), a.getName(), a.isActive()); }
    private Settings settingsResponse(LedgerSettingsEntity s) {
        return new Settings(s.getLegalEntityId(), s.getReceivableAccountId(), s.getRevenueAccountId(),
                s.getTaxAccountId(), s.isAutomaticPosting(), s.getClosedThrough(), s.isAutomaticPayments(),
                s.getCashAccountId(), s.getCardAccountId(), s.getBankAccountId(), s.getBalanceAccountId(), s.getAdvanceAccountId());
    }
    private Entry response(JournalEntryEntity e) {
        var rows = lines.findAllByEntryIdOrderByIdAsc(e.getId()).stream().map(l -> {
            var a = accountFor(e.getLegalEntityId(), l.getAccountId());
            return new Line(a.getId(), a.getCode(), l.getDebit(), l.getCredit());
        }).toList();
        return new Entry(e.getId(), e.getHotelId(), e.getLegalEntityId(), e.getEntryDate(), e.getDescription(),
                e.getDocumentId(), e.getPaymentId(), e.getReversalOfId(), rows);
    }
}
