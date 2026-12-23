package com.sirius.sirius.service;

import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.repository.CompanyHistoryRepository;
import com.sirius.sirius.store.repository.CompanyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor
public class CompanyHistoryService {
    private final CompanyHistoryRepository history;
    private final CompanyRepository companies;
    private final CurrentUser currentUser;
    private final Clock clock;

    public void record(CompanyEntity company, String field, Object before, Object after) {
        String oldValue = before == null ? null : before.toString();
        String newValue = after == null ? null : after.toString();
        if (Objects.equals(oldValue, newValue)) return;
        var user = currentUser.getOrNull();
        var now = LocalDateTime.now(clock);
        company.setUpdatedBy(user); company.setUpdatedAt(now);
        var row = new CompanyHistoryEntity();
        row.setCompany(company); row.setUser(user);
        row.setUserName(user == null ? "system" : user.getFullName());
        row.setField(field); row.setOldValue(oldValue); row.setNewValue(newValue); row.setChangedAt(now);
        history.save(row);
    }
    public Optional<CompanyHistoryEntity> latestEdit(Long companyId) {
        return history.findFirstByCompanyIdAndFieldNotOrderByChangedAtDescIdDesc(companyId, "created");
    }

    public Map<String, Object> snapshot(LegalEntityEntity e) {
        var values = new LinkedHashMap<String, Object>();
        values.put("fullName", e.getFullName()); values.put("shortName", e.getShortName());
        values.put("edrpou", e.getEdrpou()); values.put("address", e.getAddress());
        values.put("country", e.getCountry()); values.put("registrationDate", e.getRegistrationDate());
        values.put("organizationalLegalForm", e.getOrganizationalLegalForm());
        values.put("vatPayer", e.isVatPayer()); values.put("excisePayer", e.isExcisePayer());
        return values;
    }
    public void legalChanged(Long legalId, Map<String, Object> before, LegalEntityEntity after) {
        companies.findByLegalEntityId(legalId).ifPresent(company -> {
            var current = snapshot(after);
            current.forEach((field, value) -> record(company, field, before.get(field), value));
        });
    }
}
