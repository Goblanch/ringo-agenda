-- Reminders: avisos de un evento que el scheduler envía al cerebro.
-- Se guarda la regla (kind y sus columnas) y el momento calculado (fire_at),
-- para poder recalcularlo si el evento cambia de fecha u hora.

CREATE TABLE reminders(
        id              BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
        event_id        BIGINT       NOT NULL REFERENCES events (id) ON DELETE CASCADE,
        kind            VARCHAR(20)  NOT NULL,
        days_before     INTEGER,
        remind_time     TIME,
        minutes_before  INTEGER,
        fire_at         TIMESTAMPTZ  NOT NULL,
        status          VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
        sent_at         TIMESTAMPTZ,
        created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
        updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
        CONSTRAINT chk_reminders_status
            CHECK (status IN ('PENDING', 'SENDING', 'SENT')),

    -- Cada tipo de aviso exige sus columnas y deja las demás a NULL
        CONSTRAINT chk_reminders_kind_fields CHECK (
            (kind = 'DAYS_BEFORE'
                AND days_before >= 0 AND remind_time IS NOT NULL
                AND minutes_before IS NULL)
                OR (kind = 'MINUTES_BEFORE'
                AND minutes_before > 0
                AND days_before IS NULL AND remind_time IS NULL)
                OR (kind = 'ABSOLUTE'
                AND days_before IS NULL AND remind_time IS NULL AND minutes_before IS NULL)
            ),

        CONSTRAINT chk_reminders_sent_at
            CHECK (sent_at IS NULL OR status = 'SENT')
);

-- La consulta del scheduler: avisos pendientes cuyo momento ya ha llegado
CREATE INDEX idx_reminders_status_fire_at ON reminders (status, fire_at);

-- Buscar los avisos de un evento al editarlo (PostgreSQL no indexa las FK solo)
CREATE INDEX idx_reminders_event_id ON reminders (event_id);