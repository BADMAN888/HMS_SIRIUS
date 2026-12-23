package com.sirius.sirius.service;

import com.sirius.sirius.dto.BankAccountRequest;
import com.sirius.sirius.dto.BankAccountResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.LegalEntityBankAccount;
import com.sirius.sirius.store.repository.LegalEntityBankAccountRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Currency;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LegalEntityBankAccountService {
    private final LegalEntityBankAccountRepository accounts;
    private final LegalEntityRepository entities;
    private final LegalEntityService legalEntities;
    private final HotelAccessService hotelAccess;

    public List<BankAccountResponse> list(Long entityId) {
        legalEntities.findById(entityId);
        return accounts.findAllByLegalEntityIdOrderByIdAsc(entityId).stream().map(this::response).toList();
    }

    @Transactional
    public BankAccountResponse create(Long entityId, BankAccountRequest request) {
        requireAdmin();
        var entity = entities.findByIdForUpdate(entityId).orElseThrow(() -> new NotFoundException("Юридичну особу не знайдено"));
        var account = new LegalEntityBankAccount();
        account.setLegalEntity(entity);
        apply(account, entityId, request);
        return response(accounts.save(account));
    }

    @Transactional
    public BankAccountResponse update(Long entityId, Long id, BankAccountRequest request) {
        requireAdmin();
        entities.findByIdForUpdate(entityId).orElseThrow(() -> new NotFoundException("Юридичну особу не знайдено"));
        var account = accounts.findByIdAndLegalEntityId(id, entityId)
                .orElseThrow(() -> new NotFoundException("Банківський рахунок не знайдено"));
        apply(account, entityId, request);
        return response(accounts.save(account));
    }

    private void requireAdmin() {
        if (!hotelAccess.isAdmin()) throw new ForbiddenException("No access");
    }

    private void apply(LegalEntityBankAccount account, Long entityId, BankAccountRequest request) {
        String iban = request.iban().replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        if (!validIban(iban))
            throw new ValidationException("Некоректний формат IBAN");
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Некоректний код валюти");
        }
        boolean duplicate = account.getId() == null
                ? accounts.existsByLegalEntityIdAndIban(entityId, iban)
                : accounts.existsByLegalEntityIdAndIbanAndIdNot(entityId, iban, account.getId());
        if (duplicate) throw new ConflictException("Цей IBAN уже додано");
        account.setIban(iban);
        account.setBankName(request.bankName().trim());
        account.setCurrency(currency);
        String swift = request.swift() == null || request.swift().isBlank() ? null : request.swift().trim().toUpperCase(Locale.ROOT);
        if (swift != null && !swift.matches("[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?"))
            throw new ValidationException("Некоректний SWIFT/BIC");
        boolean primary = request.primary() == null ? account.isPrimary() : request.primary();
        if (primary && !request.active()) throw new ValidationException("Основний рахунок має бути активним");
        if (primary) {
            accounts.findAllByLegalEntityIdOrderByIdAsc(entityId).stream()
                    .filter(a -> a.isPrimary() && !java.util.Objects.equals(a.getId(), account.getId()))
                    .forEach(a -> a.setPrimary(false));
            accounts.flush();
        }
        account.setSwift(swift); account.setAccountName(request.accountName());
        account.setPrimary(primary); account.setActive(request.active());
    }

    private BankAccountResponse response(LegalEntityBankAccount account) {
        return new BankAccountResponse(account.getId(), account.getLegalEntity().getId(), account.getIban(),
                account.getBankName(), account.getCurrency(), account.isActive(), account.getSwift(), account.getAccountName(), account.isPrimary());
    }

    static boolean validIban(String iban) {
        if (iban == null || !iban.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}")) return false;
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        int remainder = 0;
        for (char c : rearranged.toCharArray()) {
            int value = Character.isDigit(c) ? c - '0' : c - 'A' + 10;
            remainder = (remainder * (value >= 10 ? 100 : 10) + value) % 97;
        }
        return remainder == 1;
    }
}
