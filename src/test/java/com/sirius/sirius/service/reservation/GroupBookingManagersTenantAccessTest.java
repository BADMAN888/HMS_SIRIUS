package com.sirius.sirius.service.reservation;

import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.*;
import com.sirius.sirius.service.reservation.ReservationService;
import com.sirius.sirius.service.reservation.ReservationLifecycleService;
import com.sirius.sirius.service.reservation.ReservationCommentService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class GroupBookingManagersTenantAccessTest {

    @Test
    void hotelUserGetsOnlyNonAdminUsersAssignedToThatHotel() {
        HotelAccessService access = mock(HotelAccessService.class);
        UserRepository users = mock(UserRepository.class);
        when(access.isAdmin()).thenReturn(false);
        when(access.currentHotelId()).thenReturn(1L);
        UserEntity manager = user(10L, "Hotel manager", Role.USER, 1L);
        when(users.findAllByHotel_IdAndRoleNot(1L, Role.ADMIN)).thenReturn(List.of(manager));
        GroupBookingService service = service(access, users);

        var result = service.getManagers(null);

        assertEquals(List.of(10L), result.stream().map(user -> user.id()).toList());
        verify(users).findAllByHotel_IdAndRoleNot(1L, Role.ADMIN);
        verify(users, never()).findAll();
        verify(users, never()).findAllByRole(Role.ADMIN);
    }

    @Test
    void adminMayAlsoSeeAdminUsers() {
        HotelAccessService access = mock(HotelAccessService.class);
        UserRepository users = mock(UserRepository.class);
        when(access.isAdmin()).thenReturn(true);
        UserEntity manager = user(10L, "Hotel manager", Role.USER, 1L);
        UserEntity admin = user(11L, "Administrator", Role.ADMIN, null);
        when(users.findAllByHotel_IdAndRoleNot(1L, Role.ADMIN)).thenReturn(List.of(manager));
        when(users.findAllByRole(Role.ADMIN)).thenReturn(List.of(admin));
        GroupBookingService service = service(access, users);

        var result = service.getManagers(1L);

        assertEquals(List.of(10L, 11L), result.stream().map(user -> user.id()).toList());
        verify(users, never()).findAll();
    }

    private GroupBookingService service(HotelAccessService access, UserRepository users) {
        return new GroupBookingService(mock(GroupBookingRepository.class), mock(HotelRepository.class),
                mock(ReservationRepository.class), mock(ProfileRepository.class), mock(FolioRepository.class),
                mock(ReservationService.class), mock(ReservationLifecycleService.class),
                mock(ReservationCommentService.class), access, users, mock(CompanyRepository.class),
                mock(RateRepository.class), mock(RoomRepository.class), mock(RoomUnavailabilityRepository.class),
                mock(RoomMapper.class), mock(FolioMapper.class), mock(AccrualRepository.class), mock(com.sirius.sirius.store.repository.PaymentRepository.class), mock(com.sirius.sirius.store.repository.FolioStatusHistoryRepository.class));
    }

    private UserEntity user(Long id, String name, Role role, Long hotelId) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setFullName(name);
        user.setEmail(name.replace(' ', '.') + "@example.test");
        user.setRole(role);
        if (hotelId != null) {
            HotelEntity hotel = new HotelEntity();
            hotel.setId(hotelId);
            user.setHotel(hotel);
        }
        return user;
    }
}
