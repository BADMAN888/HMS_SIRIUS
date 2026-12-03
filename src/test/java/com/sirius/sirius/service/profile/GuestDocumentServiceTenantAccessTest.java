package com.sirius.sirius.service.profile;

import com.sirius.sirius.dto.GuestDocumentRequest;
import com.sirius.sirius.dto.GuestDocumentResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.mappers.GuestDocumentMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.security.DocumentNumberCrypto;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.GuestDocumentEntity;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import com.sirius.sirius.store.enums.DocumentType;
import com.sirius.sirius.store.repository.GuestDocumentRepository;
import com.sirius.sirius.store.repository.ProfileRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;

class GuestDocumentServiceTenantAccessTest {

    @Test
    void unauthorizedCreateChecksProfileAccessBeforeDocumentUniqueness() {
        GuestDocumentRepository documents = mock(GuestDocumentRepository.class);
        ProfileRepository profiles = mock(ProfileRepository.class);
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        GuestDocumentService service = new GuestDocumentService(documents, profiles,
                mock(GuestDocumentMapper.class), hotelAccess, crypto());
        HotelEntity hotel = new HotelEntity();
        hotel.setId(22L);
        ProfileEntity profile = new ProfileEntity();
        profile.setHotel(hotel);
        when(profiles.findById(11L)).thenReturn(Optional.of(profile));
        when(hotelAccess.isAdmin()).thenReturn(false);
        when(hotelAccess.canAccessHotel(22L)).thenReturn(false);

        assertThrows(ForbiddenException.class, () -> service.create(11L,
                new GuestDocumentRequest(DocumentType.PASSPORT, "already-used", null, null, null, null)));

        verify(profiles).findById(11L);
        verify(documents, never()).existsByHotel_IdAndDocumentTypeAndDocumentNumberHash(any(), any(), anyString());
    }

    @Test
    void sameDocumentIsAllowedAcrossHotelsButRejectedWithinOneHotel() {
        GuestDocumentRepository documents = mock(GuestDocumentRepository.class);
        ProfileRepository profiles = mock(ProfileRepository.class);
        GuestDocumentMapper mapper = mock(GuestDocumentMapper.class);
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        GuestDocumentService service = new GuestDocumentService(documents, profiles, mapper, hotelAccess, crypto());
        ProfileEntity hotelAProfile = profileAtHotel(1L);
        ProfileEntity hotelBProfile = profileAtHotel(2L);
        when(profiles.findById(10L)).thenReturn(java.util.Optional.of(hotelAProfile));
        when(profiles.findById(20L)).thenReturn(java.util.Optional.of(hotelBProfile));
        when(hotelAccess.isAdmin()).thenReturn(true);
        when(hotelAccess.canAccessProfile(10L)).thenReturn(true);
        when(hotelAccess.canAccessProfile(20L)).thenReturn(true);
        when(documents.existsByHotel_IdAndDocumentTypeAndDocumentNumberHash(anyLong(), any(), anyString()))
                .thenAnswer(call -> call.getArgument(0, Long.class) == 1L);
        GuestDocumentEntity entity = new GuestDocumentEntity();
        when(mapper.toEntity(any())).thenReturn(entity);
        when(documents.save(any())).thenAnswer(call -> call.getArgument(0));
        when(mapper.toResponse(any())).thenReturn(new GuestDocumentResponse(1L, DocumentType.PASSPORT,
                "same-number", null, null, null, null));
        GuestDocumentRequest request = new GuestDocumentRequest(DocumentType.PASSPORT,
                "same-number", null, null, null, null);

        assertNotNull(service.create(20L, request));
        assertThrows(com.sirius.sirius.exception.ConflictException.class, () -> service.create(10L, request));

        String numberHash = crypto().hash("same-number");
        verify(documents).existsByHotel_IdAndDocumentTypeAndDocumentNumberHash(2L, DocumentType.PASSPORT, numberHash);
        verify(documents).existsByHotel_IdAndDocumentTypeAndDocumentNumberHash(1L, DocumentType.PASSPORT, numberHash);
    }

    private DocumentNumberCrypto crypto() {
        return new DocumentNumberCrypto("test", "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "",
                "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg=");
    }

    private ProfileEntity profileAtHotel(Long hotelId) {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(hotelId);
        ProfileEntity profile = new ProfileEntity();
        profile.setHotel(hotel);
        return profile;
    }
}
