package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.HousekeepingChecklistItemResponse;
import com.sirius.sirius.dto.HousekeepingChecklistItemUpdateRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingChecklistItemEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingChecklistTemplateEntity;
import com.sirius.sirius.store.entity.hotel.HousekeepingTaskEntity;
import com.sirius.sirius.store.enums.HousekeepingLogEventType;
import com.sirius.sirius.store.repository.HousekeepingChecklistItemRepository;
import com.sirius.sirius.store.repository.HousekeepingChecklistTemplateRepository;
import com.sirius.sirius.store.repository.HousekeepingTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HousekeepingChecklistService {

    private static final List<DefaultChecklistItem> DEFAULT_ITEMS = List.of(
            new DefaultChecklistItem("Заміна постільної білизни", true),
            new DefaultChecklistItem("Заміна рушників", true),
            new DefaultChecklistItem("Прибирання санвузла", true),
            new DefaultChecklistItem("Миття підлоги", true),
            new DefaultChecklistItem("Протирання меблів та поверхонь", true),
            new DefaultChecklistItem("Перевірка мінібару", false),
            new DefaultChecklistItem("Поповнення косметики та засобів гігієни", true),
            new DefaultChecklistItem("Перевірка техніки та освітлення", true),
            new DefaultChecklistItem("Перевірка загального стану номера", true)
    );

    private final HousekeepingChecklistTemplateRepository templateRepository;
    private final HousekeepingChecklistItemRepository itemRepository;
    private final HousekeepingTaskRepository taskRepository;
    private final HousekeepingLogService logService;
    private final HotelAccessService hotelAccess;
    private final CurrentUser currentUser;

    @Transactional
    public void initializeChecklist(HousekeepingTaskEntity task) {
        if (task.getChecklistItems() != null && !task.getChecklistItems().isEmpty()) {
            return;
        }
        Long hotelId = task.getPlan().getHotel().getId();
        List<HousekeepingChecklistTemplateEntity> templates =
                templateRepository.findAllByHotelIdAndTaskTypeAndActiveTrueOrderBySortOrderAsc(hotelId, task.getTaskType());
        if (templates.isEmpty()) {
            templates = templateRepository.findAllByHotelIdAndTaskTypeAndActiveTrueOrderBySortOrderAsc(null, task.getTaskType());
        }

        if (!templates.isEmpty()) {
            for (HousekeepingChecklistTemplateEntity tpl : templates) {
                HousekeepingChecklistItemEntity item = new HousekeepingChecklistItemEntity();
                item.setTask(task);
                item.setTitle(tpl.getTitle());
                item.setRequired(tpl.isRequired());
                item.setSortOrder(tpl.getSortOrder());
                task.getChecklistItems().add(item);
            }
            return;
        }

        int order = 1;
        for (DefaultChecklistItem def : DEFAULT_ITEMS) {
            HousekeepingChecklistItemEntity item = new HousekeepingChecklistItemEntity();
            item.setTask(task);
            item.setTitle(def.title());
            item.setRequired(def.required());
            item.setSortOrder(order++);
            task.getChecklistItems().add(item);
        }
    }

    @Transactional
    public HousekeepingChecklistItemResponse updateItem(Long taskId, Long itemId, HousekeepingChecklistItemUpdateRequest request) {
        HousekeepingTaskEntity task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Завдання не знайдено: " + taskId));
        if (!hotelAccess.canAccessHousekeeping(task.getPlan().getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до цього завдання");
        }
        HousekeepingChecklistItemEntity item = itemRepository.findById(itemId)
                .filter(i -> i.getTask().getId().equals(taskId))
                .orElseThrow(() -> new NotFoundException("Пункт чек-листа не знайдено: " + itemId));

        UserEntity actor = currentUser.getOrNull();
        boolean prevCompleted = item.isCompleted();
        boolean nextCompleted = Boolean.TRUE.equals(request.completed());

        item.setCompleted(nextCompleted);
        item.setCompletedBy(nextCompleted ? actor : null);
        item.setCompletedAt(nextCompleted ? LocalDateTime.now() : null);
        item.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        HousekeepingChecklistItemEntity saved = itemRepository.save(item);

        logService.record(
                task.getPlan().getHotel(),
                task,
                task.getRoom(),
                task.getAssignedStaff(),
                actor,
                HousekeepingLogEventType.CHECKLIST_UPDATED,
                item.getTitle() + ": " + (prevCompleted ? "виконано" : "не виконано"),
                item.getTitle() + ": " + (nextCompleted ? "виконано" : "не виконано"),
                item.getNotes()
        );

        return toResponse(saved);
    }

    public void assertRequiredCompleted(HousekeepingTaskEntity task) {
        List<HousekeepingChecklistItemEntity> items = task.getChecklistItems();
        if (items == null || items.isEmpty()) {
            return;
        }
        boolean hasIncompleteRequired = items.stream().anyMatch(item -> item.isRequired() && !item.isCompleted());
        if (hasIncompleteRequired) {
            throw new ConflictException("Неможливо завершити прибирання: не всі обов'язкові пункти чек-листа виконано");
        }
    }

    public List<HousekeepingChecklistItemResponse> toResponses(List<HousekeepingChecklistItemEntity> items) {
        if (items == null) return List.of();
        return items.stream().map(this::toResponse).toList();
    }

    public HousekeepingChecklistItemResponse toResponse(HousekeepingChecklistItemEntity item) {
        return new HousekeepingChecklistItemResponse(
                item.getId(),
                item.getTitle(),
                item.isRequired(),
                item.isCompleted(),
                item.getSortOrder(),
                item.getCompletedBy() == null ? null : item.getCompletedBy().getFullName(),
                item.getCompletedAt(),
                item.getNotes()
        );
    }

    private record DefaultChecklistItem(String title, boolean required) {}
}
