package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.HousekeepingPlanGenerateRequest;
import com.sirius.sirius.dto.HousekeepingPlanResponse;
import com.sirius.sirius.dto.HousekeepingTaskInspectRequest;
import com.sirius.sirius.dto.HousekeepingTaskResponse;
import com.sirius.sirius.dto.HousekeepingTaskUpdateRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingChecklistItemEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingPlanEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingStaffEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingTaskEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.hotel.RoomUnavailabilityEntity;
import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import com.sirius.sirius.store.enums.HousekeepingTaskType;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.RoomUnavailabilityStatus;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.HousekeepingPlanRepository;
import com.sirius.sirius.store.repository.HousekeepingStaffRepository;
import com.sirius.sirius.store.repository.HousekeepingTaskRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HousekeepingServiceTest {

    @Mock private HousekeepingPlanRepository planRepository;
    @Mock private HousekeepingTaskRepository taskRepository;
    @Mock private HousekeepingStaffRepository staffRepository;
    @Mock private HotelRepository hotelRepository;
    @Mock private RoomRepository roomRepository;
    @Mock private ReservationRepository reservationRepository;
    @Mock private RoomUnavailabilityRepository unavailabilityRepository;
    @Mock private HousekeepingChecklistService checklistService;
    @Mock private HousekeepingLogService logService;
    @Mock private HotelAccessService hotelAccess;
    @Mock private CurrentUser currentUser;

    private HousekeepingService service;
    private HotelEntity hotel;
    private RoomEntity dirtyRoom;
    private UserEntity managerUser;
    private UserEntity maidUser;

    @BeforeEach
    void setUp() {
        service = new HousekeepingService(
                planRepository,
                taskRepository,
                staffRepository,
                hotelRepository,
                roomRepository,
                reservationRepository,
                unavailabilityRepository,
                checklistService,
                logService,
                hotelAccess,
                currentUser
        );

        hotel = new HotelEntity();
        hotel.setId(1L);
        hotel.setHotelName("Sirius");

        dirtyRoom = new RoomEntity();
        dirtyRoom.setId(10L);
        dirtyRoom.setHotel(hotel);
        dirtyRoom.setRoomNumber("101");
        dirtyRoom.setFloor(1);
        dirtyRoom.setStatus(RoomStatus.DIRTY);
        dirtyRoom.setClean(false);

        managerUser = new UserEntity();
        managerUser.setId(100L);
        managerUser.setEmail("manager@sirius.test");
        managerUser.setFullName("Manager");
        managerUser.setRole(Role.HOTEL_ADMIN);

        maidUser = new UserEntity();
        maidUser.setId(200L);
        maidUser.setEmail("maid@sirius.test");
        maidUser.setFullName("Maid");
        maidUser.setRole(Role.HOUSEKEEPING);
    }

    @Test
    void generatePreventsDuplicatesAndPreservesCompletedTasks() {
        LocalDate date = LocalDate.of(2026, 12, 8);
        HousekeepingPlanEntity existingPlan = new HousekeepingPlanEntity();
        existingPlan.setId(5L);
        existingPlan.setHotel(hotel);
        existingPlan.setServiceDate(date);
        existingPlan.setAttendantCount(2);

        HousekeepingTaskEntity completedTask = new HousekeepingTaskEntity();
        completedTask.setId(50L);
        completedTask.setPlan(existingPlan);
        completedTask.setRoom(dirtyRoom);
        completedTask.setTaskType(HousekeepingTaskType.VACANT_DIRTY);
        completedTask.setStatus(HousekeepingTaskStatus.INSPECTED);
        completedTask.setAttendantNumber(1);
        completedTask.setPriority(50);
        completedTask.setEstimatedMinutes(55);
        existingPlan.setTasks(new ArrayList<>(List.of(completedTask)));

        when(hotelAccess.canAccessHousekeeping(1L)).thenReturn(true);
        when(hotelRepository.findById(1L)).thenReturn(Optional.of(hotel));
        when(roomRepository.findAllByHotelId(1L)).thenReturn(List.of(dirtyRoom));
        when(reservationRepository.findAllByRoom_Hotel_IdAndCheckInLessThanAndCheckOutGreaterThan(any(), any(), any()))
                .thenReturn(List.of());
        when(unavailabilityRepository.findAllByRoom_Hotel_IdAndCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(any(), any(), any()))
                .thenReturn(List.of());
        when(planRepository.findByHotelIdAndServiceDate(1L, date)).thenReturn(Optional.of(existingPlan));
        when(staffRepository.findAllByHotelIdAndActiveTrueOrderByFullNameAsc(1L)).thenReturn(List.of());
        when(planRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.findAllByPlanIdOrderByPriorityAscRoom_RoomNumberAsc(5L)).thenReturn(List.of(completedTask));
        when(checklistService.toResponses(any())).thenReturn(List.of());

        HousekeepingPlanResponse response = service.generate(new HousekeepingPlanGenerateRequest(1L, date, 2));

        assertEquals(1, response.tasks().size());
        assertEquals(HousekeepingTaskStatus.INSPECTED, response.tasks().getFirst().status());
        verify(logService, never()).record(any(), any(), any(), any(), any(),
                eq(com.sirius.sirius.store.enums.HousekeepingLogEventType.TASK_CREATED), any(), any(), any());
    }

    @Test
    void completingTaskRequiresAllMandatoryChecklistItems() {
        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);
        plan.setAttendantCount(2);

        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(20L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setTaskType(HousekeepingTaskType.CHECKOUT);
        task.setStatus(HousekeepingTaskStatus.IN_PROGRESS);
        task.setAttendantNumber(1);

        when(taskRepository.findById(20L)).thenReturn(Optional.of(task));
        when(hotelAccess.canAccessHousekeeping(1L)).thenReturn(true);
        doThrow(new ConflictException("Неможливо завершити прибирання: не всі обов'язкові пункти чек-листа виконано"))
                .when(checklistService).assertRequiredCompleted(task);

        assertThrows(ConflictException.class, () ->
                service.updateTask(20L, new HousekeepingTaskUpdateRequest(1, HousekeepingTaskStatus.CLEANED, null))
        );
    }

    @Test
    void cleanedTaskDoesNotMarkRoomAvailableUntilInspected() {
        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);
        plan.setAttendantCount(2);

        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(21L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setTaskType(HousekeepingTaskType.CHECKOUT);
        task.setStatus(HousekeepingTaskStatus.IN_PROGRESS);
        task.setAttendantNumber(1);

        when(taskRepository.findById(21L)).thenReturn(Optional.of(task));
        when(hotelAccess.canAccessHousekeeping(1L)).thenReturn(true);
        when(currentUser.getOrNull()).thenReturn(maidUser);
        when(reservationRepository.existsByRoomIdAndStatus(10L, com.sirius.sirius.store.enums.ReservationStatus.IN_HOUSE))
                .thenReturn(false);
        when(unavailabilityRepository.findAllByRoomIdOrderByStartAtDesc(10L)).thenReturn(List.of());
        when(taskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(checklistService.toResponses(any())).thenReturn(List.of());

        HousekeepingTaskResponse cleaned = service.updateTask(
                21L,
                new HousekeepingTaskUpdateRequest(1, HousekeepingTaskStatus.CLEANED, "Done")
        );

        assertEquals(HousekeepingTaskStatus.CLEANED, cleaned.status());
        assertFalse(dirtyRoom.isClean());
        assertEquals(RoomStatus.CLEANING, dirtyRoom.getStatus());
    }

    @Test
    void maidCannotSelfInspectTask() {
        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);

        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(22L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setStatus(HousekeepingTaskStatus.CLEANED);
        task.setCleanedBy(maidUser);

        when(taskRepository.findById(22L)).thenReturn(Optional.of(task));
        when(hotelAccess.canInspectHousekeeping(1L)).thenReturn(false);

        assertThrows(ForbiddenException.class, () ->
                service.inspectTask(22L, new HousekeepingTaskInspectRequest(true, null, null))
        );
    }

    @Test
    void inspectApprovalMakesRoomAvailableWhenNoActiveRepairOrReservation() {
        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);

        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(23L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setTaskType(HousekeepingTaskType.CHECKOUT);
        task.setStatus(HousekeepingTaskStatus.CLEANED);
        task.setCleanedBy(maidUser);

        when(taskRepository.findById(23L)).thenReturn(Optional.of(task));
        when(hotelAccess.canInspectHousekeeping(1L)).thenReturn(true);
        when(currentUser.getOrNull()).thenReturn(managerUser);
        when(reservationRepository.existsByRoomIdAndStatus(10L, com.sirius.sirius.store.enums.ReservationStatus.IN_HOUSE))
                .thenReturn(false);
        when(unavailabilityRepository.findAllByRoomIdOrderByStartAtDesc(10L)).thenReturn(List.of());
        when(taskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(checklistService.toResponses(any())).thenReturn(List.of());

        HousekeepingTaskResponse inspected = service.inspectTask(
                23L,
                new HousekeepingTaskInspectRequest(true, null, "OK")
        );

        assertEquals(HousekeepingTaskStatus.INSPECTED, inspected.status());
        assertTrue(dirtyRoom.isClean());
        assertEquals(RoomStatus.AVAILABLE, dirtyRoom.getStatus());
    }

    @Test
    void inspectRejectionIncrementsAttemptAndReturnsTaskToPending() {
        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);

        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(24L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setTaskType(HousekeepingTaskType.CHECKOUT);
        task.setStatus(HousekeepingTaskStatus.CLEANED);
        task.setAttemptCount(1);

        when(taskRepository.findById(24L)).thenReturn(Optional.of(task));
        when(hotelAccess.canInspectHousekeeping(1L)).thenReturn(true);
        when(currentUser.getOrNull()).thenReturn(managerUser);
        when(reservationRepository.existsByRoomIdAndStatus(10L, com.sirius.sirius.store.enums.ReservationStatus.IN_HOUSE))
                .thenReturn(false);
        when(unavailabilityRepository.findAllByRoomIdOrderByStartAtDesc(10L)).thenReturn(List.of());
        when(taskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(checklistService.toResponses(any())).thenReturn(List.of());

        HousekeepingTaskResponse rejected = service.inspectTask(
                24L,
                new HousekeepingTaskInspectRequest(false, "Брудне дзеркало", null)
        );

        assertEquals(HousekeepingTaskStatus.PENDING, rejected.status());
        assertEquals(2, rejected.attemptCount());
        assertEquals("Брудне дзеркало", rejected.rejectionReason());
        assertFalse(dirtyRoom.isClean());
        assertEquals(RoomStatus.DIRTY, dirtyRoom.getStatus());
    }

    @Test
    void inspectApprovalDoesNotSetAvailableWhenActiveRepairExists() {
        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);

        dirtyRoom.setStatus(RoomStatus.DIRTY);
        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(25L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setTaskType(HousekeepingTaskType.CHECKOUT);
        task.setStatus(HousekeepingTaskStatus.CLEANED);

        RoomUnavailabilityEntity repair = new RoomUnavailabilityEntity();
        repair.setRoom(dirtyRoom);
        repair.setStatus(RoomUnavailabilityStatus.OUT_OF_ORDER);
        repair.setStartAt(LocalDateTime.now().minusHours(2));
        repair.setEndAt(LocalDateTime.now().plusHours(4));
        repair.setCompletedAt(null);

        when(taskRepository.findById(25L)).thenReturn(Optional.of(task));
        when(hotelAccess.canInspectHousekeeping(1L)).thenReturn(true);
        when(currentUser.getOrNull()).thenReturn(managerUser);
        when(reservationRepository.existsByRoomIdAndStatus(10L, com.sirius.sirius.store.enums.ReservationStatus.IN_HOUSE))
                .thenReturn(false);
        when(unavailabilityRepository.findAllByRoomIdOrderByStartAtDesc(10L)).thenReturn(List.of(repair));
        when(taskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(checklistService.toResponses(any())).thenReturn(List.of());

        service.inspectTask(25L, new HousekeepingTaskInspectRequest(true, null, null));

        assertNotEquals(RoomStatus.AVAILABLE, dirtyRoom.getStatus());
    }

    @Test
    void crossHotelStaffAssignmentIsForbidden() {
        HotelEntity otherHotel = new HotelEntity();
        otherHotel.setId(2L);

        HousekeepingStaffEntity otherStaff = new HousekeepingStaffEntity();
        otherStaff.setId(99L);
        otherStaff.setHotel(otherHotel);
        otherStaff.setFullName("Other Maid");
        otherStaff.setActive(true);
        otherStaff.setAvailable(true);

        HousekeepingPlanEntity plan = new HousekeepingPlanEntity();
        plan.setId(1L);
        plan.setHotel(hotel);
        plan.setAttendantCount(2);

        HousekeepingTaskEntity task = new HousekeepingTaskEntity();
        task.setId(26L);
        task.setPlan(plan);
        task.setRoom(dirtyRoom);
        task.setStatus(HousekeepingTaskStatus.PENDING);

        when(taskRepository.findById(26L)).thenReturn(Optional.of(task));
        when(hotelAccess.canAccessHousekeeping(1L)).thenReturn(true);
        when(staffRepository.findById(99L)).thenReturn(Optional.of(otherStaff));

        assertThrows(ForbiddenException.class, () ->
                service.updateTask(26L, new HousekeepingTaskUpdateRequest(1, HousekeepingTaskStatus.PENDING, null, 99L, null))
        );
    }
}
