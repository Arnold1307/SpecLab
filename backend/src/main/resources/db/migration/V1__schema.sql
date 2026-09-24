-- Schema folgt in Task 2
SELECT 1;

-- Ausnahme (Stufe 1): Spring Modulith legt fuer sein JPA-Event-Publikationsregister
-- (spring-modulith-starter-jpa) die Entitaet EVENT_PUBLICATION an. Bei
-- hibernate.ddl-auto=validate muss diese Tabelle bereits existieren, sonst schlaegt
-- der Anwendungsstart fehl. Struktur 1:1 aus dem von Hibernate generierten DDL
-- uebernommen (siehe Task-1-Report fuer Details); das eigentliche Fachschema folgt in Task 2.
CREATE TABLE event_publication (
    id uuid NOT NULL,
    completion_attempts integer NOT NULL,
    completion_date timestamp(6) with time zone,
    event_type varchar(255) NOT NULL,
    last_resubmission_date timestamp(6) with time zone,
    listener_id varchar(255) NOT NULL,
    publication_date timestamp(6) with time zone NOT NULL,
    serialized_event varchar(255) NOT NULL,
    status varchar(255),
    CONSTRAINT event_publication_pkey PRIMARY KEY (id),
    CONSTRAINT event_publication_status_check CHECK (status IN ('PUBLISHED','PROCESSING','COMPLETED','FAILED','RESUBMITTED'))
);
