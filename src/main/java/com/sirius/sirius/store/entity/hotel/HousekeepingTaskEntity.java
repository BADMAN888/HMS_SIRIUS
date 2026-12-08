package com.sirius.sirius.store.entity.hotel;

import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.HousekeepingTaskStatus;
import com.sirius.sirius.store.enums.HousekeepingTaskType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "housekeeping_tasks", uniqueConstraints = @UniqueConstraint(
        name = "uk_housekeeping_task_plan_room",
        columnNames = {"plan_id", "room_id"}
))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class HousekeepingTaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    HousekeepingPlanEntity plan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    RoomEntity room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "departure_reservation_id")
    ReservationEntity departureReservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "arrival_reservation_id")
    ReservationEntity arrivalReservation;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false, length = 30)
    HousekeepingTaskType taskType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    HousekeepingTaskStatus status = HousekeepingTaskStatus.PENDING;

    @Column(name = "attendant_number", nullable = false)
    int attendantNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_staff_id")
    HousekeepingStaffEntity assignedStaff;

    @Column(nullable = false)
    int priority;

    @Column(name = "manual_priority")
    Integer manualPriority;

    @Column(name = "estimated_minutes", nullable = false)
    int estimatedMinutes;

    @Column(length = 500)
    String notes;

    @Column(name = "started_at")
    LocalDateTime startedAt;

    @Column(name = "cleaned_at")
    LocalDateTime cleanedAt;

    @Column(name = "inspected_at")
    LocalDateTime inspectedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cleaned_by_user_id")
    UserEntity cleanedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspected_by_user_id")
    UserEntity inspectedBy;

    @Column(name = "inspection_notes", length = 500)
    String inspectionNotes;

    @Column(name = "rejection_reason", length = 500)
    String rejectionReason;

    @Column(name = "attempt_count", nullable = false)
    int attemptCount = 1;

    @Column(name = "due_at")
    LocalDateTime dueAt;

    @Column(name = "completed_at")
    LocalDateTime completedAt;

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC, id ASC")
    List<HousekeepingChecklistItemEntity> checklistItems = new ArrayList<>();
}
