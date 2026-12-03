
package com.sirius.sirius.service.profile;

import com.sirius.sirius.dto.GuestDocumentRequest;
import com.sirius.sirius.dto.GuestDocumentResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.GuestDocumentMapper;
import com.sirius.sirius.store.entity.reservation.GuestDocumentEntity;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import com.sirius.sirius.store.repository.GuestDocumentRepository;
import com.sirius.sirius.store.repository.ProfileRepository;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.security.DocumentNumberCrypto;
import com.sirius.sirius.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GuestDocumentService {

    private final GuestDocumentRepository guestDocumentRepository;
    private final ProfileRepository profileRepository;
    private final GuestDocumentMapper guestDocumentMapper;
    private final HotelAccessService hotelAccess;
    private final DocumentNumberCrypto documentNumberCrypto;

    public GuestDocumentResponse getById(Long id) {
        GuestDocumentEntity document = findDocument(id);
        ensureProfileAccess(document.getProfile());

        return guestDocumentMapper.toResponse(document);
    }

    public List<GuestDocumentResponse> getAll() {
        Long hotelId = hotelAccess.currentHotelId();
        List<GuestDocumentEntity> documents = hotelAccess.isAdmin()
                ? guestDocumentRepository.findAll()
                : hotelId == null ? List.of() : guestDocumentRepository.findAllByProfile_Hotel_Id(hotelId);
        return documents.stream()
                .map(guestDocumentMapper::toResponse)
                .toList();
    }

    @Transactional
    public GuestDocumentResponse create(
            Long profileId,
            GuestDocumentRequest request
    ) {
        ProfileEntity profile = profileRepository.findById(profileId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Profile with id: " + profileId + " not found"
                        )
                );
        if (!hotelAccess.canAccessProfile(profileId)) {
            throw new ForbiddenException("No access to guest profile");
        }
        ensureProfileAccess(profile);
        validateDates(request);
        validateUniqueDocument(request, profile.getHotel() == null ? null : profile.getHotel().getId(), null);

        GuestDocumentEntity document =
                guestDocumentMapper.toEntity(request);

        document.setProfile(profile);
        document.setHotel(profile.getHotel());
        document.setDocumentNumberHash(documentNumberCrypto.hash(request.documentNumber()));
        profile.getGuestDocuments().add(document);

        GuestDocumentEntity savedDocument =
                guestDocumentRepository.save(document);

        return guestDocumentMapper.toResponse(savedDocument);
    }

    @Transactional
    public GuestDocumentResponse update(
            Long id,
            GuestDocumentRequest request
    ) {
        validateDates(request);

        GuestDocumentEntity document = findDocument(id);
        ensureProfileAccess(document.getProfile());

        Long hotelId = document.getProfile().getHotel() == null ? null : document.getProfile().getHotel().getId();
        validateUniqueDocument(request, hotelId, document);

        guestDocumentMapper.updateEntity(request, document);
        document.setHotel(document.getProfile().getHotel());
        document.setDocumentNumberHash(documentNumberCrypto.hash(request.documentNumber()));

        GuestDocumentEntity updatedDocument =
                guestDocumentRepository.save(document);

        return guestDocumentMapper.toResponse(updatedDocument);
    }

    @Transactional
    public void delete(Long id) {
        GuestDocumentEntity document = findDocument(id);
        ensureProfileAccess(document.getProfile());

        guestDocumentRepository.delete(document);
    }

    private GuestDocumentEntity findDocument(Long id) {
        if (!hotelAccess.canAccessGuestDocument(id)) {
            throw new ForbiddenException("No access to guest document");
        }
        return guestDocumentRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Guest document with id: " + id + " not found"
                        )
                );
    }

    private void ensureProfileAccess(ProfileEntity profile) {
        if (!hotelAccess.isAdmin() && (profile.getHotel() == null
                || !hotelAccess.canAccessHotel(profile.getHotel().getId()))) {
            throw new ForbiddenException("Немає доступу до документів гостя цього готелю");
        }
    }

    private void validateDates(GuestDocumentRequest request) {
        if (request.issueDate() != null
                && request.expiryDate() != null
                && request.issueDate().isAfter(request.expiryDate())) {

            throw new ValidationException(
                    "Document issue date cannot be after expiry date"
            );
        }
    }

    private void validateUniqueDocument(
            GuestDocumentRequest request,
            Long hotelId,
            GuestDocumentEntity existingDocument
    ) {
        if (hotelId == null) return;
        boolean documentExists;

        if (existingDocument == null) {
            documentExists =
                    guestDocumentRepository
                            .existsByHotel_IdAndDocumentTypeAndDocumentNumberHash(
                                    hotelId,
                                    request.documentType(),
                                    documentNumberCrypto.hash(request.documentNumber())
                            );
        } else {
            documentExists =
                    guestDocumentRepository
                            .existsByHotel_IdAndDocumentTypeAndDocumentNumberHashAndIdNot(
                                    hotelId,
                                    request.documentType(),
                                    documentNumberCrypto.hash(request.documentNumber()),
                                    existingDocument.getId()
                            );
        }

        if (documentExists) {
            throw new ConflictException(
                    "Guest document with type "
                            + request.documentType()
                            + " already exists"
            );
        }
    }
}
