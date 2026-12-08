package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.HousekeepingLogResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingLogEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingStaffEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingTaskEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.HousekeepingLogEventType;
import com.sirius.sirius.store.repository.HousekeepingLogRepository;
import com.sirius.sirius.store.repository.HousekeepingTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HousekeepingLogService {

    private final HousekeepingLogRepository logRepository;
    private final HousekeepingTaskRepository taskRepository;
    private final HotelAccessService hotelAccess;

    @Transactional
    public void record(
            HotelEntity hotel,
            HousekeepingTaskEntity task,
            RoomEntity room,
            HousekeepingStaffEntity staff,
            UserEntity actor,
            HousekeepingLogEventType eventType,
            String previousState,
            String newState,
            String note
    ) {
        HousekeepingLogEntity log = new HousekeepingLogEntity();
        log.setHotel(hotel);
        log.setTask(task);
        log.setRoom(room);
        log.setStaff(staff);
        log.setActorUser(actor);
        log.setEventType(eventType);
        log.setPreviousState(truncate(previousState, 200));
        log.setNewState(truncate(newState, 200));
        log.setNote(truncate(note, 500));
        log.setOccurredAt(LocalDateTime.now());
        logRepository.save(log);
    }

    public List<HousekeepingLogResponse> getHotelLogs(Long hotelId) {
        if (!hotelAccess.canAccessHousekeeping(hotelId)) {
            throw new ForbiddenException("Немає доступу до журналу Housekeeping цього готелю");
        }
        return logRepository.findTop200ByHotelIdOrderByOccurredAtDesc(hotelId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<HousekeepingLogResponse> getTaskLogs(Long taskId) {
        HousekeepingTaskEntity task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Housekeeping task not found: " + taskId));
        if (!hotelAccess.canAccessHousekeeping(task.getPlan().getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до журналу цього завдання");
        }
        return logRepository.findAllByTaskIdOrderByOccurredAtDesc(taskId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private HousekeepingLogResponse toResponse(HousekeepingLogEntity log) {
        return new HousekeepingLogResponse(
                log.getId(),
                log.getTask() == null ? null : log.getTask().getId(),
                log.getRoom() == null ? null : log.getRoom().getId(),
                log.getRoom() == null ? null : log.getRoom().getRoomNumber(),
                log.getStaff() == null ? null : log.getStaff().getId(),
                log.getStaff() == null ? null : log.getStaff().getFullName(),
                log.getActorUser() == null ? null : log.getActorUser().getId(),
                log.getActorUser() == null ? null : log.getActorUser().getEmail(),
                log.getEventType(),
                log.getPreviousState(),
                log.getNewState(),
                log.getNote(),
                log.getOccurredAt()
        );
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }
}
