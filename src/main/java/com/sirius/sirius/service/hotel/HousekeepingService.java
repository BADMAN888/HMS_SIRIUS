package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.HousekeepingDashboardResponse;
import com.sirius.sirius.dto.HousekeepingPlanGenerateRequest;
import com.sirius.sirius.dto.HousekeepingPlanResponse;
import com.sirius.sirius.dto.HousekeepingTaskInspectRequest;
import com.sirius.sirius.dto.HousekeepingTaskResponse;
import com.sirius.sirius.dto.HousekeepingTaskUpdateRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingPlanEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingStaffEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingTaskEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.hotel.RoomUnavailabilityEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.HousekeepingLogEventType;
import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import com.sirius.sirius.store.enums.HousekeepingTaskType;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.HousekeepingPlanRepository;
import com.sirius.sirius.store.repository.HousekeepingStaffRepository;
import com.sirius.sirius.store.repository.HousekeepingTaskRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HousekeepingService {

    private final HousekeepingPlanRepository planRepository;
    private final HousekeepingTaskRepository taskRepository;
    private final HousekeepingStaffRepository staffRepository;
    private final HotelRepository hotelRepository;
    private final RoomRepository roomRepository;
    private final ReservationRepository reservationRepository;
    private final RoomUnavailabilityRepository unavailabilityRepository;
    private final HousekeepingChecklistService checklistService;
    private final HousekeepingLogService logService;
    private final HotelAccessService hotelAccess;
    private final CurrentUser currentUser;

    public HousekeepingPlanResponse getPlan(Long hotelId, LocalDate date) {
        if (!hotelAccess.canAccessHousekeeping(hotelId)) {
            throw new ForbiddenException("Немає доступу до Housekeeping цього готелю");
        }
        return planRepository.findByHotelIdAndServiceDate(hotelId, date)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Housekeeping plan not found for selected date"));
    }

    public HousekeepingDashboardResponse getDashboard(Long hotelId, LocalDate date) {
        if (!hotelAccess.canAccessHousekeeping(hotelId)) {
            throw new ForbiddenException("Немає доступу до Housekeeping цього готелю");
        }
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dayStart = targetDate.atStartOfDay();
        LocalDateTime dayEnd = targetDate.plusDays(1).atStartOfDay();

        List<RoomEntity> rooms = roomRepository.findAllByHotelId(hotelId);
        List<RoomUnavailabilityEntity> repairs = unavailabilityRepository
                .findAllByRoom_Hotel_IdAndCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(
                        hotelId, dayEnd, dayStart
                );
        Set<Long> repairRoomIds = new HashSet<>();
        repairs.forEach(r -> repairRoomIds.add(r.getRoom().getId()));

        List<HousekeepingTaskEntity> tasks = taskRepository.findAllByPlan_Hotel_IdAndPlan_ServiceDate(hotelId, targetDate);
        Map<Long, HousekeepingTaskEntity> taskByRoomId = new HashMap<>();
        tasks.forEach(t -> taskByRoomId.put(t.getRoom().getId(), t));

        long totalRooms = rooms.size();
        long repairRooms = repairRoomIds.size();
        long dirtyRooms = 0;
        long cleaningRooms = 0;
        long awaitingInspectionRooms = 0;
        long readyRooms = 0;

        for (RoomEntity room : rooms) {
            if (repairRoomIds.contains(room.getId())) continue;
            HousekeepingTaskEntity task = taskByRoomId.get(room.getId());
            if (task != null) {
                if (task.getStatus() == HousekeepingTaskStatus.IN_PROGRESS) {
                    cleaningRooms++;
                    continue;
                }
                if (task.getStatus() == HousekeepingTaskStatus.CLEANED) {
                    awaitingInspectionRooms++;
                    continue;
                }
            }
            if (!room.isClean() || room.getStatus() == RoomStatus.DIRTY || room.getStatus() == RoomStatus.CLEANING) {
                if (room.getStatus() == RoomStatus.CLEANING) {
                    cleaningRooms++;
                } else {
                    dirtyRooms++;
                }
            } else {
                readyRooms++;
            }
        }

        long totalTasksToday = tasks.size();
        long completedTasksToday = tasks.stream()
                .filter(t -> t.getStatus() == HousekeepingTaskStatus.INSPECTED)
                .count();
        long overdueTasksToday = tasks.stream()
                .filter(t -> isOverdue(t, now))
                .count();

        List<HousekeepingTaskResponse> urgentTasks = tasks.stream()
                .filter(t -> t.getStatus() != HousekeepingTaskStatus.INSPECTED && t.getStatus() != HousekeepingTaskStatus.SKIPPED)
                .sorted(Comparator
                        .comparing((HousekeepingTaskEntity t) -> !isOverdue(t, now))
                        .thenComparingInt(HousekeepingTaskEntity::getPriority)
                        .thenComparing(t -> t.getDueAt() == null ? LocalDateTime.MAX : t.getDueAt())
                        .thenComparing(t -> t.getRoom().getRoomNumber()))
                .limit(10)
                .map(this::toTaskResponse)
                .toList();

        return new HousekeepingDashboardResponse(
                totalRooms,
                dirtyRooms,
                cleaningRooms,
                awaitingInspectionRooms,
                readyRooms,
                repairRooms,
                totalTasksToday,
                completedTasksToday,
                overdueTasksToday,
                urgentTasks
        );
    }

    @Transactional
    public HousekeepingPlanResponse generate(HousekeepingPlanGenerateRequest request) {
        if (!hotelAccess.canAccessHousekeeping(request.hotelId())) {
            throw new ForbiddenException("Немає доступу до Housekeeping цього готелю");
        }
        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() -> new NotFoundException("Hotel not found: " + request.hotelId()));

        LocalDateTime start = request.serviceDate().atStartOfDay();
        LocalDateTime end = request.serviceDate().plusDays(1).atStartOfDay();
        LocalDateTime now = LocalDateTime.now();

        List<RoomEntity> rooms = roomRepository.findAllByHotelId(request.hotelId());
        List<ReservationEntity> reservations = reservationRepository
                .findAllByRoom_Hotel_IdAndCheckInLessThanAndCheckOutGreaterThan(request.hotelId(), end, start)
                .stream()
                .filter(this::isHousekeepingRelevant)
                .toList();
        List<RoomUnavailabilityEntity> repairs = unavailabilityRepository
                .findAllByRoom_Hotel_IdAndCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(
                        request.hotelId(), end, start
                );

        Map<Long, List<ReservationEntity>> reservationsByRoom = new HashMap<>();
        reservations.forEach(reservation -> reservationsByRoom
                .computeIfAbsent(reservation.getRoom().getId(), ignored -> new ArrayList<>()).add(reservation));
        Set<Long> roomIdsInRepair = new HashSet<>();
        repairs.forEach(repair -> roomIdsInRepair.add(repair.getRoom().getId()));

        List<WorkItem> workItems = new ArrayList<>();
        for (RoomEntity room : rooms) {
            if (roomIdsInRepair.contains(room.getId())) continue;
            List<ReservationEntity> roomReservations = reservationsByRoom.getOrDefault(room.getId(), List.of());
            ReservationEntity departure = roomReservations.stream()
                    .filter(reservation -> reservation.getCheckOut().toLocalDate().equals(request.serviceDate()))
                    .max(Comparator.comparing(ReservationEntity::getCheckOut)).orElse(null);
            ReservationEntity arrival = roomReservations.stream()
                    .filter(reservation -> reservation.getCheckIn().toLocalDate().equals(request.serviceDate())
                            && reservation.getStatus() != ReservationStatus.COMPLETED
                            && (departure == null || !reservation.getId().equals(departure.getId())))
                    .min(Comparator.comparing(ReservationEntity::getCheckIn)).orElse(null);
            boolean stayover = roomReservations.stream().anyMatch(reservation ->
                    reservation.getStatus() == ReservationStatus.IN_HOUSE
                            && reservation.getCheckIn().toLocalDate().isBefore(request.serviceDate())
                            && reservation.getCheckOut().toLocalDate().isAfter(request.serviceDate()));

            if (departure != null && arrival != null) {
                int priority = computePriority(HousekeepingTaskType.TURNOVER, arrival, HousekeepingTaskStatus.PENDING, null, now);
                workItems.add(new WorkItem(room, departure, arrival, HousekeepingTaskType.TURNOVER, priority, 90, arrival.getCheckIn()));
            } else if (departure != null) {
                int priority = computePriority(HousekeepingTaskType.CHECKOUT, null, HousekeepingTaskStatus.PENDING, null, now);
                workItems.add(new WorkItem(room, departure, null, HousekeepingTaskType.CHECKOUT, priority, 70, departure.getCheckOut().plusHours(2)));
            } else if (arrival != null) {
                int priority = computePriority(HousekeepingTaskType.ARRIVAL, arrival, HousekeepingTaskStatus.PENDING, null, now);
                workItems.add(new WorkItem(room, null, arrival, HousekeepingTaskType.ARRIVAL, priority, 35, arrival.getCheckIn()));
            } else if (stayover) {
                ReservationEntity stay = roomReservations.stream()
                        .filter(reservation -> reservation.getStatus() == ReservationStatus.IN_HOUSE
                                && reservation.getCheckIn().toLocalDate().isBefore(request.serviceDate())
                                && reservation.getCheckOut().toLocalDate().isAfter(request.serviceDate()))
                        .findFirst().orElse(null);
                int priority = computePriority(HousekeepingTaskType.STAYOVER, null, HousekeepingTaskStatus.PENDING, null, now);
                workItems.add(new WorkItem(room, stay, null, HousekeepingTaskType.STAYOVER, priority, 30, request.serviceDate().atTime(16, 0)));
            } else if (!room.isClean() || room.getStatus() == RoomStatus.DIRTY || room.getStatus() == RoomStatus.CLEANING) {
                int priority = computePriority(HousekeepingTaskType.VACANT_DIRTY, null, HousekeepingTaskStatus.PENDING, null, now);
                workItems.add(new WorkItem(room, null, null, HousekeepingTaskType.VACANT_DIRTY, priority, 55, request.serviceDate().atTime(18, 0)));
            }
        }
        workItems.sort(Comparator.comparingInt(WorkItem::priority)
                .thenComparing(item -> item.room().getFloor() == null ? Integer.MAX_VALUE : item.room().getFloor())
                .thenComparing(item -> item.room().getRoomNumber()));

        HousekeepingPlanEntity plan = planRepository.findByHotelIdAndServiceDate(request.hotelId(), request.serviceDate())
                .orElseGet(() -> {
                    HousekeepingPlanEntity created = new HousekeepingPlanEntity();
                    created.setHotel(hotel);
                    created.setServiceDate(request.serviceDate());
                    created.setTasks(new ArrayList<>());
                    return created;
                });
        plan.setAttendantCount(request.attendantCount());

        List<HousekeepingStaffEntity> availableStaff = staffRepository
                .findAllByHotelIdAndActiveTrueOrderByFullNameAsc(hotel.getId())
                .stream()
                .filter(HousekeepingStaffEntity::isAvailable)
                .toList();

        Map<Long, Integer> staffMinutes = new HashMap<>();
        availableStaff.forEach(s -> staffMinutes.put(s.getId(), 0));

        Map<Long, HousekeepingTaskEntity> existingByRoom = new HashMap<>();
        for (HousekeepingTaskEntity task : plan.getTasks()) {
            existingByRoom.put(task.getRoom().getId(), task);
            if (task.getAssignedStaff() != null && staffMinutes.containsKey(task.getAssignedStaff().getId())) {
                staffMinutes.merge(task.getAssignedStaff().getId(), task.getEstimatedMinutes(), Integer::sum);
            }
        }

        int[] workload = new int[request.attendantCount() + 1];
        Integer[] lastAssignedFloor = new Integer[request.attendantCount() + 1];
        for (HousekeepingTaskEntity task : plan.getTasks()) {
            if (task.getAttendantNumber() > request.attendantCount()) {
                task.setAttendantNumber(0);
                continue;
            }
            workload[task.getAttendantNumber()] += task.getEstimatedMinutes();
            lastAssignedFloor[task.getAttendantNumber()] = task.getRoom().getFloor();
        }
        for (HousekeepingTaskEntity task : plan.getTasks()) {
            if (task.getAttendantNumber() != 0) continue;
            int attendant = leastLoadedAttendant(workload, lastAssignedFloor, task.getRoom().getFloor());
            task.setAttendantNumber(attendant);
            workload[attendant] += task.getEstimatedMinutes();
            lastAssignedFloor[attendant] = task.getRoom().getFloor();
        }

        UserEntity actor = currentUser.getOrNull();
        Set<Long> currentTaskRoomIds = new HashSet<>();
        for (WorkItem item : workItems) {
            currentTaskRoomIds.add(item.room().getId());
            HousekeepingTaskEntity existing = existingByRoom.get(item.room().getId());
            if (existing == null) {
                HousekeepingTaskEntity task = new HousekeepingTaskEntity();
                task.setPlan(plan);
                task.setRoom(item.room());
                task.setStatus(HousekeepingTaskStatus.PENDING);
                int attendant = leastLoadedAttendant(workload, lastAssignedFloor, item.room().getFloor());
                task.setAttendantNumber(attendant);
                workload[attendant] += item.minutes();
                lastAssignedFloor[attendant] = item.room().getFloor();

                HousekeepingStaffEntity staff = pickLeastLoadedStaff(availableStaff, staffMinutes);
                if (staff != null) {
                    task.setAssignedStaff(staff);
                    staffMinutes.merge(staff.getId(), item.minutes(), Integer::sum);
                }

                task.setDepartureReservation(item.departure());
                task.setArrivalReservation(item.arrival());
                task.setTaskType(item.type());
                task.setPriority(item.priority());
                task.setEstimatedMinutes(item.minutes());
                task.setDueAt(item.dueAt());
                checklistService.initializeChecklist(task);
                plan.getTasks().add(task);

                HousekeepingPlanEntity savedPlan = planRepository.save(plan);
                HousekeepingTaskEntity savedTask = savedPlan.getTasks().stream()
                        .filter(t -> t.getRoom().getId().equals(item.room().getId()))
                        .findFirst()
                        .orElse(task);
                logService.record(hotel, savedTask, item.room(), staff, actor,
                        HousekeepingLogEventType.TASK_CREATED, null, item.type().name(),
                        "Автоматично сформовано завдання");
                if (staff != null) {
                    logService.record(hotel, savedTask, item.room(), staff, actor,
                            HousekeepingLogEventType.STAFF_ASSIGNED, null, staff.getFullName(), null);
                }
            } else {
                // Never overwrite completed/inspected/in-progress tasks or reset staff assignments!
                boolean isLockedStatus = existing.getStatus() == HousekeepingTaskStatus.CLEANED
                        || existing.getStatus() == HousekeepingTaskStatus.INSPECTED
                        || existing.getStatus() == HousekeepingTaskStatus.IN_PROGRESS;
                if (!isLockedStatus) {
                    existing.setDepartureReservation(item.departure());
                    existing.setArrivalReservation(item.arrival());
                    existing.setTaskType(item.type());
                    existing.setDueAt(item.dueAt());
                    existing.setPriority(computePriority(item.type(), item.arrival(), existing.getStatus(), existing.getManualPriority(), now));
                    existing.setEstimatedMinutes(item.minutes());
                    if (existing.getAssignedStaff() == null) {
                        HousekeepingStaffEntity staff = pickLeastLoadedStaff(availableStaff, staffMinutes);
                        if (staff != null) {
                            existing.setAssignedStaff(staff);
                            staffMinutes.merge(staff.getId(), item.minutes(), Integer::sum);
                            logService.record(hotel, existing, item.room(), staff, actor,
                                    HousekeepingLogEventType.STAFF_ASSIGNED, null, staff.getFullName(), null);
                        }
                    }
                    checklistService.initializeChecklist(existing);
                }
            }
        }

        // Only remove PENDING tasks that are no longer needed (e.g. cancelled reservation)
        plan.getTasks().removeIf(task -> !currentTaskRoomIds.contains(task.getRoom().getId())
                && task.getStatus() == HousekeepingTaskStatus.PENDING);

        return toResponse(planRepository.save(plan));
    }

    @Transactional
    public void syncAfterCheckOut(ReservationEntity reservation) {
        if (reservation == null || reservation.getRoom() == null) return;
        Long hotelId = reservation.getRoom().getHotel().getId();
        LocalDate today = LocalDate.now();
        int teamSize = Math.max(1, (int) staffRepository.findAllByHotelIdAndActiveTrueOrderByFullNameAsc(hotelId)
                .stream().filter(HousekeepingStaffEntity::isAvailable).count());
        HousekeepingPlanEntity existingPlan = planRepository.findByHotelIdAndServiceDate(hotelId, today).orElse(null);
        int attendantCount = existingPlan != null ? existingPlan.getAttendantCount() : Math.max(3, teamSize);
        generateInternal(hotelId, today, attendantCount);
    }

    @Transactional
    public void syncIfPlanExists(Long hotelId, LocalDate date) {
        if (hotelId == null || date == null) return;
        planRepository.findByHotelIdAndServiceDate(hotelId, date)
                .ifPresent(plan -> generateInternal(hotelId, date, plan.getAttendantCount()));
    }

    private void generateInternal(Long hotelId, LocalDate date, int attendantCount) {
        generate(new HousekeepingPlanGenerateRequest(hotelId, date, Math.max(1, attendantCount)));
    }

    @Transactional
    public HousekeepingTaskResponse updateTask(Long taskId, HousekeepingTaskUpdateRequest request) {
        HousekeepingTaskEntity task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Housekeeping task not found: " + taskId));
        Long hotelId = task.getPlan().getHotel().getId();
        if (!hotelAccess.canAccessHousekeeping(hotelId)) {
            throw new ForbiddenException("You cannot access this hotel's housekeeping plan");
        }
        if (request.attendantNumber() > task.getPlan().getAttendantCount()) {
            throw new ValidationException("Attendant number is outside the prepared team size");
        }

        UserEntity actor = currentUser.getOrNull();
        HousekeepingTaskStatus prevStatus = task.getStatus();
        HousekeepingStaffEntity prevStaff = task.getAssignedStaff();
        Integer prevManualPriority = task.getManualPriority();
        String prevNotes = task.getNotes();

        if (request.status() == HousekeepingTaskStatus.INSPECTED && prevStatus != HousekeepingTaskStatus.INSPECTED) {
            throw new ConflictException("Підтвердження якості виконується через окрему перевірку прибирання");
        }
        if (request.status() == HousekeepingTaskStatus.CLEANED) {
            checklistService.assertRequiredCompleted(task);
        }

        if (request.assignedStaffId() != null) {
            HousekeepingStaffEntity newStaff = staffRepository.findById(request.assignedStaffId())
                    .orElseThrow(() -> new NotFoundException("Працівника Housekeeping не знайдено"));
            if (!newStaff.getHotel().getId().equals(hotelId)) {
                throw new ForbiddenException("Працівник належить іншому готелю");
            }
            if (!newStaff.isActive() || !newStaff.isAvailable()) {
                throw new ConflictException("Обраний працівник зараз недоступний або неактивний");
            }
            task.setAssignedStaff(newStaff);
            if (prevStaff == null) {
                logService.record(task.getPlan().getHotel(), task, task.getRoom(), newStaff, actor,
                        HousekeepingLogEventType.STAFF_ASSIGNED, null, newStaff.getFullName(), null);
            } else if (!prevStaff.getId().equals(newStaff.getId())) {
                logService.record(task.getPlan().getHotel(), task, task.getRoom(), newStaff, actor,
                        HousekeepingLogEventType.STAFF_REASSIGNED, prevStaff.getFullName(), newStaff.getFullName(), null);
            }
        }

        if (request.attendantNumber() > 0) {
            task.setAttendantNumber(request.attendantNumber());
        }

        if (!Objects.equals(prevManualPriority, request.manualPriority())) {
            task.setManualPriority(request.manualPriority());
            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.PRIORITY_CHANGED,
                    prevManualPriority == null ? "Авто" : String.valueOf(prevManualPriority),
                    request.manualPriority() == null ? "Авто" : String.valueOf(request.manualPriority()),
                    null);
        }

        String normalizedNotes = request.notes() == null || request.notes().isBlank() ? null : request.notes().trim();
        if (!Objects.equals(prevNotes, normalizedNotes)) {
            task.setNotes(normalizedNotes);
            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.NOTES_CHANGED, prevNotes, normalizedNotes, null);
        }

        LocalDateTime now = LocalDateTime.now();
        task.setStatus(request.status());
        task.setPriority(computePriority(task.getTaskType(), task.getArrivalReservation(), request.status(), task.getManualPriority(), now));
        task.getPlan().setUpdatedAt(now);

        if (request.status() == HousekeepingTaskStatus.IN_PROGRESS && prevStatus != HousekeepingTaskStatus.IN_PROGRESS) {
            if (task.getStartedAt() == null) task.setStartedAt(now);
            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.CLEANING_STARTED, prevStatus.name(), HousekeepingTaskStatus.IN_PROGRESS.name(), null);
        } else if (request.status() == HousekeepingTaskStatus.CLEANED && prevStatus != HousekeepingTaskStatus.CLEANED) {
            task.setCleanedAt(now);
            task.setCleanedBy(actor);
            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.CLEANING_COMPLETED, prevStatus.name(), HousekeepingTaskStatus.CLEANED.name(), null);
        } else if (request.status() == HousekeepingTaskStatus.SKIPPED && prevStatus != HousekeepingTaskStatus.SKIPPED) {
            task.setCompletedAt(null);
            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.TASK_SKIPPED, prevStatus.name(), HousekeepingTaskStatus.SKIPPED.name(), normalizedNotes);
        }

        syncRoomStateAfterTaskChange(task);
        return toTaskResponse(taskRepository.save(task));
    }

    @Transactional
    public HousekeepingTaskResponse inspectTask(Long taskId, HousekeepingTaskInspectRequest request) {
        HousekeepingTaskEntity task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Housekeeping task not found: " + taskId));
        Long hotelId = task.getPlan().getHotel().getId();
        if (!hotelAccess.canInspectHousekeeping(hotelId)) {
            throw new ForbiddenException("Недостатньо прав для перевірки якості прибирання");
        }
        if (task.getStatus() != HousekeepingTaskStatus.CLEANED) {
            throw new ConflictException("Перевіряти можна лише завдання у статусі CLEANED (очікує перевірки)");
        }

        UserEntity actor = currentUser.getOrNull();
        if (actor != null && actor.getRole() == Role.HOUSEKEEPING
                && task.getCleanedBy() != null && task.getCleanedBy().getId().equals(actor.getId())) {
            throw new ForbiddenException("Виконавець не може самостійно підтверджувати власне прибирання");
        }

        LocalDateTime now = LocalDateTime.now();
        String inspectionNotes = request.inspectionNotes() == null || request.inspectionNotes().isBlank()
                ? null : request.inspectionNotes().trim();

        if (Boolean.TRUE.equals(request.approved())) {
            task.setStatus(HousekeepingTaskStatus.INSPECTED);
            task.setInspectedAt(now);
            task.setInspectedBy(actor);
            task.setCompletedAt(now);
            task.setInspectionNotes(inspectionNotes);
            task.setRejectionReason(null);

            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.INSPECTION_APPROVED,
                    HousekeepingTaskStatus.CLEANED.name(),
                    HousekeepingTaskStatus.INSPECTED.name(),
                    inspectionNotes);
        } else {
            if (request.rejectionReason() == null || request.rejectionReason().isBlank()) {
                throw new ValidationException("Вкажіть причину повернення на повторне прибирання");
            }
            String reason = request.rejectionReason().trim();
            task.setStatus(HousekeepingTaskStatus.PENDING);
            task.setAttemptCount(task.getAttemptCount() + 1);
            task.setCompletedAt(null);
            task.setCleanedAt(null);
            task.setInspectedAt(now);
            task.setInspectedBy(actor);
            task.setRejectionReason(reason);
            task.setInspectionNotes(inspectionNotes);

            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.INSPECTION_REJECTED,
                    HousekeepingTaskStatus.CLEANED.name(),
                    HousekeepingTaskStatus.PENDING.name(),
                    reason);
            logService.record(task.getPlan().getHotel(), task, task.getRoom(), task.getAssignedStaff(), actor,
                    HousekeepingLogEventType.REWORK_STARTED,
                    "Спроба #" + (task.getAttemptCount() - 1),
                    "Спроба #" + task.getAttemptCount(),
                    reason);
        }

        task.setPriority(computePriority(task.getTaskType(), task.getArrivalReservation(), task.getStatus(), task.getManualPriority(), now));
        syncRoomStateAfterTaskChange(task);
        return toTaskResponse(taskRepository.save(task));
    }

    /**
     * Single source of truth for syncing RoomEntity status and cleanliness from HousekeepingTaskEntity.
     * Never sets AVAILABLE when room has an active IN_HOUSE reservation, active repair, or has not passed inspection.
     */
    private void syncRoomStateAfterTaskChange(HousekeepingTaskEntity task) {
        RoomEntity room = task.getRoom();
        LocalDateTime now = LocalDateTime.now();

        boolean hasActiveInHouse = reservationRepository.existsByRoomIdAndStatus(room.getId(), ReservationStatus.IN_HOUSE);
        boolean hasActiveRepair = unavailabilityRepository.findAllByRoomIdOrderByStartAtDesc(room.getId())
                .stream()
                .anyMatch(u -> u.getCompletedAt() == null && !u.getStartAt().isAfter(now) && !u.getEndAt().isBefore(now));

        switch (task.getStatus()) {
            case INSPECTED -> {
                room.setClean(true);
                if (hasActiveInHouse) {
                    room.setStatus(RoomStatus.OCCUPIED);
                } else if (!hasActiveRepair) {
                    room.setStatus(RoomStatus.AVAILABLE);
                }
            }
            case CLEANED -> {
                // Cleaning finished, awaiting quality inspection: NOT yet clean/AVAILABLE
                room.setClean(false);
                if (hasActiveInHouse) {
                    room.setStatus(RoomStatus.OCCUPIED);
                } else if (!hasActiveRepair) {
                    room.setStatus(RoomStatus.CLEANING);
                }
            }
            case IN_PROGRESS -> {
                room.setClean(false);
                if (hasActiveInHouse) {
                    room.setStatus(RoomStatus.OCCUPIED);
                } else if (!hasActiveRepair && task.getTaskType() != HousekeepingTaskType.ARRIVAL) {
                    room.setStatus(RoomStatus.CLEANING);
                }
            }
            case PENDING, SKIPPED -> {
                room.setClean(false);
                if (hasActiveInHouse) {
                    room.setStatus(RoomStatus.OCCUPIED);
                } else if (!hasActiveRepair) {
                    room.setStatus(RoomStatus.DIRTY);
                }
            }
        }
    }

    private int computePriority(
            HousekeepingTaskType type,
            ReservationEntity arrival,
            HousekeepingTaskStatus status,
            Integer manualPriority,
            LocalDateTime now
    ) {
        if (manualPriority != null) {
            return manualPriority;
        }
        int base = switch (type) {
            case TURNOVER -> 20;
            case CHECKOUT -> 30;
            case ARRIVAL -> 40;
            case VACANT_DIRTY -> 50;
            case STAYOVER -> 60;
        };
        if (arrival != null && arrival.getCheckIn() != null) {
            if (!arrival.getCheckIn().isAfter(now.plusHours(4))) {
                base -= 15;
            } else if (arrival.getCheckIn().toLocalTime().getHour() <= 14) {
                base -= 7;
            }
        }
        if (status == HousekeepingTaskStatus.CLEANED) {
            base += 5;
        }
        return Math.max(1, base);
    }

    private boolean isOverdue(HousekeepingTaskEntity task, LocalDateTime now) {
        return task.getDueAt() != null
                && now.isAfter(task.getDueAt())
                && task.getStatus() != HousekeepingTaskStatus.INSPECTED
                && task.getStatus() != HousekeepingTaskStatus.SKIPPED;
    }

    private boolean isHousekeepingRelevant(ReservationEntity reservation) {
        return reservation.getStatus() != ReservationStatus.CANCELLED
                && reservation.getStatus() != ReservationStatus.NO_SHOW;
    }

    private HousekeepingStaffEntity pickLeastLoadedStaff(
            List<HousekeepingStaffEntity> availableStaff,
            Map<Long, Integer> staffMinutes
    ) {
        if (availableStaff.isEmpty()) return null;
        return availableStaff.stream()
                .min(Comparator.comparingInt(s -> staffMinutes.getOrDefault(s.getId(), 0)))
                .orElse(null);
    }

    private int leastLoadedAttendant(int[] workload, Integer[] lastAssignedFloor, Integer roomFloor) {
        int selected = 1;
        for (int attendant = 2; attendant < workload.length; attendant++) {
            if (workload[attendant] < workload[selected]
                    || (workload[attendant] == workload[selected]
                    && roomFloor != null && roomFloor.equals(lastAssignedFloor[attendant])
                    && !roomFloor.equals(lastAssignedFloor[selected]))) selected = attendant;
        }
        return selected;
    }

    private HousekeepingPlanResponse toResponse(HousekeepingPlanEntity plan) {
        List<HousekeepingTaskEntity> tasks = taskRepository.findAllByPlanIdOrderByPriorityAscRoom_RoomNumberAsc(plan.getId());
        return new HousekeepingPlanResponse(
                plan.getId(),
                plan.getHotel().getId(),
                plan.getServiceDate(),
                plan.getAttendantCount(),
                plan.getUpdatedAt(),
                tasks.stream().map(this::toTaskResponse).toList()
        );
    }

    public HousekeepingTaskResponse toTaskResponse(HousekeepingTaskEntity task) {
        ReservationEntity departure = task.getDepartureReservation();
        ReservationEntity arrival = task.getArrivalReservation();
        LocalDateTime now = LocalDateTime.now();
        var items = checklistService.toResponses(task.getChecklistItems());
        int checklistTotal = items.size();
        int checklistCompleted = (int) items.stream().filter(i -> i.completed()).count();

        return new HousekeepingTaskResponse(
                task.getId(),
                task.getRoom().getId(),
                task.getRoom().getRoomNumber(),
                task.getRoom().getFloor(),
                task.getRoom().getBuilding(),
                task.getRoom().getStatus(),
                task.getRoom().isClean(),
                departure == null ? null : departure.getId(),
                guestName(departure),
                departure == null ? null : departure.getCheckOut(),
                arrival == null ? null : arrival.getId(),
                guestName(arrival),
                arrival == null ? null : arrival.getCheckIn(),
                task.getTaskType(),
                task.getStatus(),
                task.getAttendantNumber(),
                task.getAssignedStaff() == null ? null : task.getAssignedStaff().getId(),
                task.getAssignedStaff() == null ? null : task.getAssignedStaff().getFullName(),
                task.getPriority(),
                task.getManualPriority(),
                task.getEstimatedMinutes(),
                task.getNotes(),
                isOverdue(task, now),
                task.getDueAt(),
                task.getStartedAt(),
                task.getCleanedAt(),
                task.getInspectedAt(),
                task.getCleanedBy() == null ? null : task.getCleanedBy().getFullName(),
                task.getInspectedBy() == null ? null : task.getInspectedBy().getFullName(),
                task.getInspectionNotes(),
                task.getRejectionReason(),
                task.getAttemptCount(),
                task.getCompletedAt(),
                checklistCompleted,
                checklistTotal,
                items
        );
    }

    private String guestName(ReservationEntity reservation) {
        if (reservation == null) return null;
        if (reservation.getPrimaryGuest() != null) {
            return (reservation.getPrimaryGuest().getFirstName() + " " + reservation.getPrimaryGuest().getLastName()).trim();
        }
        return reservation.getGuestName();
    }

    private record WorkItem(
            RoomEntity room,
            ReservationEntity departure,
            ReservationEntity arrival,
            HousekeepingTaskType type,
            int priority,
            int minutes,
            LocalDateTime dueAt
    ) {
    }
}
