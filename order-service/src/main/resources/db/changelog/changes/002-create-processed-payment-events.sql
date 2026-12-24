--liquibase formatted SQL

--changeset course_project:005-create-processed-payment-events
CREATE TABLE processed_payment_events (
    event_id VARCHAR(128) PRIMARY KEY,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL
);

--rollback DROP TABLE processed_payment_events;