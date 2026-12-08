package com.sirius.sirius.security;

import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.dto.AccrualRequest;
import com.sirius.sirius.dto.PackageAccrualRequest;
import com.sirius.sirius.dto.FolioRequest;
import com.sirius.sirius.dto.CashRegisterRequest;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component("hotelAccess")
public class HotelAccessService {

    private final ReservationRepository reservations;
    private final RoomRepository rooms;
    private final RoomCategoryRepository categories;
    private final RateRepository rates;
    private final FacilityRepository facilities;
    private final FolioRepository folios;
    private final AccrualRepository accruals;
    private final PaymentRepository payments;
    private final BalanceAccountRepository accounts;
    private final CashRegisterRepository cashRegisters;
    private final ProfileRepository profiles;
    private final GuestDocumentRepository guestDocuments;
    private final GroupBookingRepository groupBookings;
    private final RoomUnavailabilityRepository roomUnavailabilities;
    private final PriceListRepository priceLists;
    private final CurrentUser currentUser;

    public HotelAccessService(
            ReservationRepository reservations,
            RoomRepository rooms,
            RoomCategoryRepository categories,
            RateRepository rates,
            FacilityRepository facilities,
            FolioRepository folios,
            AccrualRepository accruals,
            PaymentRepository payments,
            BalanceAccountRepository accounts,
            CashRegisterRepository cashRegisters,
            ProfileRepository profiles,
            GuestDocumentRepository guestDocuments,
            GroupBookingRepository groupBookings,
            RoomUnavailabilityRepository roomUnavailabilities,
            CurrentUser currentUser
    ) {
        this(
                reservations,
                rooms,
                categories,
                rates,
                facilities,
                folios,
                accruals,
                payments,
                accounts,
                cashRegisters,
                profiles,
                guestDocuments,
                groupBookings,
                roomUnavailabilities,
                null,
                currentUser
        );
    }

    @Autowired
    public HotelAccessService(
            ReservationRepository reservations,
            RoomRepository rooms,
            RoomCategoryRepository categories,
            RateRepository rates,
            FacilityRepository facilities,
            FolioRepository folios,
            AccrualRepository accruals,
            PaymentRepository payments,
            BalanceAccountRepository accounts,
            CashRegisterRepository cashRegisters,
            ProfileRepository profiles,
            GuestDocumentRepository guestDocuments,
            GroupBookingRepository groupBookings,
            RoomUnavailabilityRepository roomUnavailabilities,
            PriceListRepository priceLists,
            CurrentUser currentUser
    ) {
        this.reservations = reservations;
        this.rooms = rooms;
        this.categories = categories;
        this.rates = rates;
        this.facilities = facilities;
        this.folios = folios;
        this.accruals = accruals;
        this.payments = payments;
        this.accounts = accounts;
        this.cashRegisters = cashRegisters;
        this.profiles = profiles;
        this.guestDocuments = guestDocuments;
        this.groupBookings = groupBookings;
        this.roomUnavailabilities = roomUnavailabilities;
        this.priceLists = priceLists;
        this.currentUser = currentUser;
    }

    public boolean isAdmin() {
        UserEntity user = currentUser.getOrNull();
        return user != null && user.getRole() == Role.ADMIN;
    }

    public boolean isHotelAdmin() {
        UserEntity user = currentUser.getOrNull();
        return user != null && user.getRole() == Role.HOTEL_ADMIN;
    }

    public boolean isStaff() {
        UserEntity user = currentUser.getOrNull();
        return user != null && user.getRole() != null && user.getRole() != Role.VIEWER;
    }

    public boolean hasPermission(Permission permission) {
        UserEntity user = currentUser.getOrNull();
        if (user == null || permission == null) return false;
        if (user.getRole() == Role.ADMIN) return true;
        if (user.getPermissions() != null && !user.getPermissions().isEmpty()) {
            return user.getPermissions().contains(permission);
        }
        return Permission.defaultForRole(user.getRole()).contains(permission);
    }

    public boolean canManageUsers() {
        return isAdmin() || isHotelAdmin() || hasPermission(Permission.USERS_MANAGE);
    }

    public boolean canManageHotelSettings(Long hotelId) {
        return canAccessHotel(hotelId) && (isAdmin() || isHotelAdmin() || isManager() || hasPermission(Permission.HOTEL_SETTINGS_MANAGE));
    }

    public boolean isManager() {
        UserEntity user = currentUser.getOrNull();
        return user != null && user.getRole() == Role.MANAGER;
    }

    public boolean isAccountant() {
        UserEntity user = currentUser.getOrNull();
        return user != null && user.getRole() == Role.ACCOUNTANT;
    }

    public boolean canAccessHousekeeping(Long hotelId) {
        return canAccessHotel(hotelId) && (isAdmin() || hasPermission(Permission.HOUSEKEEPING_ACCESS));
    }

    public boolean canManageStaffOrSettings(Long hotelId) {
        return canAccessHotel(hotelId) && (isAdmin() || isHotelAdmin() || isManager()
                || hasPermission(Permission.HOTEL_SETTINGS_MANAGE)
                || hasPermission(Permission.USERS_MANAGE));
    }

    public boolean canInspectHousekeeping(Long hotelId) {
        UserEntity user = currentUser.getOrNull();
        if (user == null || !canAccessHotel(hotelId)) return false;
        if (isAdmin() || isHotelAdmin() || isManager()) return true;
        if (user.getRole() == Role.HOUSEKEEPING) return false;
        return hasPermission(Permission.HOTEL_SETTINGS_MANAGE)
                || hasPermission(Permission.RESERVATIONS_MANAGE)
                || user.getRole() == Role.RECEPTIONIST;
    }

    public boolean canViewAudit(Long hotelId) {
        if (isAdmin()) return true;
        if (hotelId == null) return false;
        return canAccessHotel(hotelId) && (isAdmin() || isHotelAdmin() || isManager() || hasPermission(Permission.AUDIT_VIEW));
    }

    public boolean canAccessHotel(Long hotelId) {
        if (hotelId == null) return false;
        UserEntity user = currentUser.getOrNull();
        return user != null && (user.getRole() == Role.ADMIN
                || user.getHotel() != null && hotelId.equals(user.getHotel().getId()));
    }

    public boolean hasAssignedHotel() {
        UserEntity user = currentUser.getOrNull();
        return user != null && (user.getRole() == Role.ADMIN || user.getHotel() != null);
    }

    public boolean canManageHotelUsers(Long hotelId) {
        return canAccessHotel(hotelId) && canManageUsers();
    }

    public boolean canCreateReservation(ReservationRequest request) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        boolean profilesMatch = request != null
                && (request.guestIds() == null || request.guestIds().stream().allMatch(this::canAccessProfile))
                && (request.primaryGuestId() == null || canAccessProfile(request.primaryGuestId()));
        return request != null && hotelId != null && profilesMatch
                && rooms.existsByIdAndHotelId(request.roomId(), hotelId)
                && rates.existsByIdAndCategory_Hotel_Id(request.rateId(), hotelId)
                && categories.existsByIdAndHotelId(request.paymentCategoryId(), hotelId);
    }

    public boolean canUpdateReservation(Long reservationId, ReservationRequest request) {
        return canAccessReservation(reservationId) && canCreateReservation(request);
    }

    public boolean canCreateAccrual(AccrualRequest request) {
        if (isAdmin()) return true;
        return request != null && canAccessFacility(request.facilityId())
                && (request.reservationId() == null || canAccessReservation(request.reservationId()))
                && (request.folioId() == null || canAccessFolio(request.folioId()));
    }

    public boolean canCreatePackageAccrual(PackageAccrualRequest request) {
        if (isAdmin()) return true;
        return request != null && canAccessFacility(request.facilityId())
                && (request.reservationId() == null || canAccessReservation(request.reservationId()))
                && (request.folioId() == null || canAccessFolio(request.folioId()));
    }

    public boolean canCreateFolio(FolioRequest request) {
        if (isAdmin()) return true;
        return request != null && canAccessHotel(request.hotelId())
                && (request.reservationId() == null || canAccessReservation(request.reservationId()));
    }

    public boolean canCreateCashRegister(CashRegisterRequest request) {
        return request != null && canAccessHotel(request.hotelId());
    }

    public boolean canSearchCashOperations(Long hotelId, Long registerId) {
        if (isAdmin()) return true;
        if (hotelId != null) return canAccessHotel(hotelId);
        return registerId != null && canAccessCashRegister(registerId);
    }

    public boolean canAccessReservation(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && reservations.existsByIdAndRoom_Hotel_Id(id, hotelId);
    }

    public boolean canAccessRoom(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && rooms.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessCategory(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && categories.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessRate(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && rates.existsByIdAndCategory_Hotel_Id(id, hotelId);
    }

    public boolean canAccessFacility(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && facilities.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessPriceList(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && priceLists.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessFolio(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && folios.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessAccrual(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && accruals.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessPayment(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && payments.existsByIdAndFolio_Hotel_Id(id, hotelId);
    }

    public boolean canAccessAccount(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && accounts.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessCashRegister(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && cashRegisters.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessProfile(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && profiles.existsByIdAndHotelId(id, hotelId);
    }

    public boolean canAccessGuestDocument(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && guestDocuments.existsByIdAndProfile_Hotel_Id(id, hotelId);
    }

    public boolean canAccessGroupBooking(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && groupBookings.existsByIdAndHotel_Id(id, hotelId);
    }

    public boolean canAccessRoomUnavailability(Long id) {
        if (isAdmin()) return true;
        Long hotelId = currentHotelId();
        return hotelId != null && roomUnavailabilities.existsByIdAndRoom_Hotel_Id(id, hotelId);
    }

    public Long currentHotelId() {
        UserEntity user = currentUser.getOrNull();
        if (user == null) return null;
        if (user.getRole() == Role.ADMIN) return null;
        return user.getHotel() == null ? null : user.getHotel().getId();
    }

}
