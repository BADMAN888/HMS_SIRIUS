package com.sirius.sirius.service;

import com.sirius.sirius.dto.CompanyDirectoryDtos.*;
import com.sirius.sirius.exception.*;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import com.sirius.sirius.store.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class CompanyDirectoryService {
    private final CompanyService companyService;
    private final CompanyRepository companies;
    private final CompanyContactRepository contacts;
    private final ProfileRepository profiles;
    private final HotelRepository hotels;
    private final HotelAccessService access;
    private final CompanyHistoryService audit;

    private CompanyEntity company(Long id, boolean lock) {
        companyService.findById(id);
        return (lock ? companies.findByIdForUpdate(id) : companies.findById(id))
                .orElseThrow(() -> new NotFoundException("Компанію не знайдено"));
    }
    @Transactional(readOnly=true)
    public List<Contact> contacts(Long id) {
        company(id, false);
        return contacts.findAllByCompanyIdOrderByPrimaryContactDescIdAsc(id).stream().map(this::contact).toList();
    }
    public Contact saveContact(Long id, Long contactId, Long hotelId, ContactRequest r) {
        var company = company(id, true);
        if (hotelId == null || !access.canAccessHotel(hotelId)) throw new ForbiddenException("Оберіть доступний готель");
        var hotel = hotels.findById(hotelId).orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        var row = contactId == null ? new CompanyContactEntity() : contacts.findByIdAndCompanyId(contactId, id)
                .orElseThrow(() -> new NotFoundException("Контакт не знайдено"));
        ProfileEntity profile;
        if (row.getProfile() != null) {
            profile = row.getProfile();
            if (r.profileId() != null && !r.profileId().equals(profile.getId())) throw new ConflictException("Профіль контакту змінити неможливо");
            if (profile.getHotel() == null || !profile.getHotel().getId().equals(hotelId))
                throw new ForbiddenException("Редагуйте контакт у готелі його профілю");
        } else if (r.profileId() != null) {
            profile = profiles.findById(r.profileId()).orElseThrow(() -> new NotFoundException("Профіль не знайдено"));
            if (profile.getHotel() == null || !profile.getHotel().getId().equals(hotelId))
                throw new ForbiddenException("Профіль належить іншому готелю");
            if (contacts.findByCompanyIdAndProfileId(id, profile.getId()).isPresent())
                throw new ConflictException("Цей профіль уже додано");
        } else {
            profile = new ProfileEntity(); profile.setHotel(hotel);
        }
        if (r.profileId() == null || contactId != null) {
            if (r.firstName() == null || r.firstName().isBlank() || r.lastName() == null || r.lastName().isBlank())
                throw new ValidationException("Вкажіть ім’я та прізвище");
            profile.setFirstName(r.firstName().trim()); profile.setLastName(r.lastName().trim());
            profile.setPhoneNumber(blank(r.phone())); profile.setEmail(blank(r.email())); profiles.save(profile);
        }
        if (r.primaryContact() && !r.active()) throw new ValidationException("Основний контакт має бути активним");
        if (r.primaryContact()) {
            contacts.findByCompanyIdAndPrimaryContactTrueAndActiveTrue(id)
                    .filter(old -> !Objects.equals(old.getId(), row.getId())).ifPresent(old -> { old.setPrimaryContact(false); contacts.flush(); });
        }
        row.setCompany(company); row.setProfile(profile); row.setPosition(blank(r.position()));
        row.setPrimaryContact(r.primaryContact()); row.setActive(r.active());
        var saved = contacts.save(row); audit.record(company, "contact:" + saved.getId(), null, "updated");
        return contact(saved);
    }
    private Contact contact(CompanyContactEntity c) {
        var p = c.getProfile();
        return new Contact(c.getId(), p.getId(), p.getHotel() == null ? null : p.getHotel().getId(), p.getFirstName(), p.getLastName(), c.getPosition(),
                p.getPhoneNumber(), p.getEmail(), c.isPrimaryContact(), c.isActive());
    }
    private String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
