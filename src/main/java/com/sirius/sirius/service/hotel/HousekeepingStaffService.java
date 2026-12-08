package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.HousekeepingStaffRequest;
import com.sirius.sirius.dto.HousekeepingStaffResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingStaffEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingTaskEntity;
import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.HousekeepingStaffRepository;
import com.sirius.sirius.store.repository.HousekeepingTaskRepository;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HousekeepingStaffService {

    private final HousekeepingStaffRepository staffRepository;
    private final HousekeepingTaskRepository taskRepository;
    private final HotelRepository hotelRepository;
    private final UserRepository userRepository;
    private final HotelAccessService hotelAccess;

    @Transactional
    public List<HousekeepingStaffResponse> getStaff(Long hotelId, LocalDate date) {
        if (!hotelAccess.canAccessHousekeeping(hotelId)) {
            throw new ForbiddenException("Немає доступу до працівників Housekeeping цього готелю");
        }
        syncHotelHousekeepingUsers(hotelId);
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        List<HousekeepingStaffEntity> staffList = staffRepository.findAllByHotelIdOrderByFullNameAsc(hotelId);
        List<HousekeepingTaskEntity> dayTasks = taskRepository.findAllByPlan_Hotel_IdAndPlan_ServiceDate(hotelId, targetDate);

        Map<Long, List<HousekeepingTaskEntity>> tasksByStaff = dayTasks.stream()
                .filter(t -> t.getAssignedStaff() != null)
                .collect(Collectors.groupingBy(t -> t.getAssignedStaff().getId()));

        return staffList.stream()
                .map(staff -> toResponse(staff, tasksByStaff.getOrDefault(staff.getId(), List.of())))
                .toList();
    }

    private void syncHotelHousekeepingUsers(Long hotelId) {
        HotelEntity hotel = hotelRepository.findById(hotelId).orElse(null);
        if (hotel == null) return;
        List<UserEntity> hotelUsers = userRepository.findAllByHotel_Id(hotelId);
        for (UserEntity user : hotelUsers) {
            if (!user.isEnabled()) continue;
            boolean isHousekeeping = user.getRole() == Role.HOUSEKEEPING
                    || (user.getPermissions() != null && user.getPermissions().contains(Permission.HOUSEKEEPING_ACCESS));
            if (!isHousekeeping) continue;
            staffRepository.findByHotelIdAndUserId(hotelId, user.getId()).orElseGet(() -> {
                HousekeepingStaffEntity created = new HousekeepingStaffEntity();
                created.setHotel(hotel);
                created.setUser(user);
                created.setFullName(user.getFullName());
                created.setAvailable(true);
                created.setActive(true);
                return staffRepository.save(created);
            });
        }
    }

    @Transactional
    public HousekeepingStaffResponse createStaff(Long hotelId, HousekeepingStaffRequest request) {
        requireManageStaffAccess(hotelId);
        HotelEntity hotel = hotelRepository.findById(hotelId)
                .orElseThrow(() -> new NotFoundException("Готель не знайдено: " + hotelId));

        UserEntity linkedUser = resolveLinkedUser(hotelId, request.userId(), null);

        HousekeepingStaffEntity staff = new HousekeepingStaffEntity();
        staff.setHotel(hotel);
        staff.setUser(linkedUser);
        staff.setFullName(request.fullName().trim());
        staff.setPhone(blankToNull(request.phone()));
        staff.setAvailable(request.available() == null || request.available());
        staff.setActive(request.active() == null || request.active());
        staff.setNotes(blankToNull(request.notes()));
        return toResponse(staffRepository.save(staff), List.of());
    }

    @Transactional
    public HousekeepingStaffResponse updateStaff(Long hotelId, Long staffId, HousekeepingStaffRequest request) {
        requireManageStaffAccess(hotelId);
        HousekeepingStaffEntity staff = staffRepository.findById(staffId)
                .orElseThrow(() -> new NotFoundException("Працівника Housekeeping не знайдено: " + staffId));
        if (!staff.getHotel().getId().equals(hotelId)) {
            throw new ForbiddenException("Працівник належить іншому готелю");
        }

        UserEntity linkedUser = resolveLinkedUser(hotelId, request.userId(), staffId);
        staff.setUser(linkedUser);
        staff.setFullName(request.fullName().trim());
        staff.setPhone(blankToNull(request.phone()));
        if (request.available() != null) staff.setAvailable(request.available());
        if (request.active() != null) staff.setActive(request.active());
        staff.setNotes(blankToNull(request.notes()));

        HousekeepingStaffEntity saved = staffRepository.save(staff);
        List<HousekeepingTaskEntity> tasks = taskRepository.findAllByAssignedStaffIdAndPlan_ServiceDate(saved.getId(), LocalDate.now());
        return toResponse(saved, tasks);
    }

    @Transactional
    public HousekeepingStaffResponse setAvailability(Long hotelId, Long staffId, boolean available) {
        requireManageStaffAccess(hotelId);
        HousekeepingStaffEntity staff = staffRepository.findById(staffId)
                .orElseThrow(() -> new NotFoundException("Працівника Housekeeping не знайдено: " + staffId));
        if (!staff.getHotel().getId().equals(hotelId)) {
            throw new ForbiddenException("Працівник належить іншому готелю");
        }
        staff.setAvailable(available);
        HousekeepingStaffEntity saved = staffRepository.save(staff);
        List<HousekeepingTaskEntity> tasks = taskRepository.findAllByAssignedStaffIdAndPlan_ServiceDate(saved.getId(), LocalDate.now());
        return toResponse(saved, tasks);
    }

    private UserEntity resolveLinkedUser(Long hotelId, Long userId, Long currentStaffId) {
        if (userId == null) return null;
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Користувача не знайдено: " + userId));
        if (user.getRole() != Role.ADMIN && (user.getHotel() == null || !user.getHotel().getId().equals(hotelId))) {
            throw new ForbiddenException("Користувач не належить цьому готелю");
        }
        staffRepository.findByHotelIdAndUserId(hotelId, userId)
                .filter(existing -> !existing.getId().equals(currentStaffId))
                .ifPresent(existing -> {
                    throw new ConflictException("Цей користувач уже прив'язаний до іншого працівника готелю");
                });
        return user;
    }

    private void requireManageStaffAccess(Long hotelId) {
        if (!hotelAccess.canAccessHousekeeping(hotelId) || !hotelAccess.canManageStaffOrSettings(hotelId)) {
            throw new ForbiddenException("Недостатньо прав для керування працівниками Housekeeping");
        }
    }

    private HousekeepingStaffResponse toResponse(HousekeepingStaffEntity staff, List<HousekeepingTaskEntity> dayTasks) {
        long activeCount = dayTasks.stream()
                .filter(t -> t.getStatus() == HousekeepingTaskStatus.PENDING || t.getStatus() == HousekeepingTaskStatus.IN_PROGRESS)
                .count();
        long completedCount = dayTasks.stream()
                .filter(t -> t.getStatus() == HousekeepingTaskStatus.CLEANED || t.getStatus() == HousekeepingTaskStatus.INSPECTED)
                .count();
        int workloadMinutes = dayTasks.stream()
                .filter(t -> t.getStatus() != HousekeepingTaskStatus.SKIPPED)
                .mapToInt(HousekeepingTaskEntity::getEstimatedMinutes)
                .sum();

        return new HousekeepingStaffResponse(
                staff.getId(),
                staff.getHotel().getId(),
                staff.getUser() == null ? null : staff.getUser().getId(),
                staff.getUser() == null ? null : staff.getUser().getEmail(),
                staff.getFullName(),
                staff.getPhone(),
                staff.isAvailable(),
                staff.isActive(),
                staff.getNotes(),
                activeCount,
                completedCount,
                workloadMinutes
        );
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
