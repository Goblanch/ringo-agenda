-- Events: cualquier cosa con fecha que el usuario quiere recordar.
-- Un evento sin start_time es un evento de todo el día.

CREATE TABLE events(
    id          BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    event_date  DATE         NOT NULL,
    start_time  TIME,
    end_time    TIME,
    location    VARCHAR(200),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT chk_events_end_requires_start
                   CHECK (end_time IS NULL OR start_time IS NOT NULL),

    CONSTRAINT chk_events_end_after_start
                   CHECK (end_time IS NULL OR end_time > start_time)
);

CREATE INDEX idx_events_event_date ON events (event_date)