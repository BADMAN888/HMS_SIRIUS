package com.sirius.sirius.store.entity.hotel;

import com.sirius.sirius.store.entity.UserEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Entity
@Table(name = "housekeeping_checklist_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class HousekeepingChecklistItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    HousekeepingTaskEntity task;

    @Column(nullable = false, length = 200)
    String title;

    @Column(nullable = false)
    boolean required = true;

    @Column(nullable = false)
    boolean completed = false;

    @Column(name = "sort_order", nullable = false)
    int sortOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completed_by_user_id")
    UserEntity completedBy;

    @Column(name = "completed_at")
    LocalDateTime completedAt;

    @Column(length = 400)
    String notes;
}
