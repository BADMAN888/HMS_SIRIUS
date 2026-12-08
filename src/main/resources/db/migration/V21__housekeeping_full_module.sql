CREATE TABLE IF NOT EXISTS housekeeping_staff (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id) ON DELETE CASCADE,
    user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(30),
    available BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    notes VARCHAR(300),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_housekeeping_staff_hotel_id ON housekeeping_staff(hotel_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_housekeeping_staff_hotel_user
    ON housekeeping_staff(hotel_id, user_id)
    WHERE user_id IS NOT NULL;

ALTER TABLE housekeeping_tasks
    ADD COLUMN IF NOT EXISTS assigned_staff_id BIGINT REFERENCES housekeeping_staff(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS manual_priority INTEGER,
    ADD COLUMN IF NOT EXISTS started_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS cleaned_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS inspected_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS cleaned_by_user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS inspected_by_user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS inspection_notes VARCHAR(500),
    ADD COLUMN IF NOT EXISTS rejection_reason VARCHAR(500),
    ADD COLUMN IF NOT EXISTS attempt_count INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS due_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_housekeeping_tasks_assigned_staff ON housekeeping_tasks(assigned_staff_id);

CREATE TABLE IF NOT EXISTS housekeeping_checklist_templates (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT REFERENCES hotels(id) ON DELETE CASCADE,
    task_type VARCHAR(30) NOT NULL,
    title VARCHAR(200) NOT NULL,
    required BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS housekeeping_checklist_items (
    id BIGSERIAL PRIMARY KEY,
    task_id BIGINT NOT NULL REFERENCES housekeeping_tasks(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    required BOOLEAN NOT NULL DEFAULT TRUE,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    completed_by_user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    completed_at TIMESTAMP,
    notes VARCHAR(400)
);

CREATE INDEX IF NOT EXISTS idx_housekeeping_checklist_items_task_id ON housekeeping_checklist_items(task_id);

CREATE TABLE IF NOT EXISTS housekeeping_logs (
    id BIGSERIAL PRIMARY KEY,
    hotel_id BIGINT NOT NULL REFERENCES hotels(id) ON DELETE CASCADE,
    task_id BIGINT REFERENCES housekeeping_tasks(id) ON DELETE SET NULL,
    room_id BIGINT REFERENCES rooms(id) ON DELETE SET NULL,
    staff_id BIGINT REFERENCES housekeeping_staff(id) ON DELETE SET NULL,
    actor_user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    event_type VARCHAR(50) NOT NULL,
    previous_state VARCHAR(200),
    new_state VARCHAR(200),
    note VARCHAR(500),
    occurred_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_housekeeping_logs_hotel_occurred ON housekeeping_logs(hotel_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_housekeeping_logs_task_occurred ON housekeeping_logs(task_id, occurred_at DESC);
