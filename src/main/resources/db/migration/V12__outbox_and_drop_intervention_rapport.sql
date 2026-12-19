ALTER TABLE interventions DROP COLUMN rapport;

CREATE TABLE outbox_events (
    id VARCHAR2(36 CHAR) NOT NULL,
    type_evenement VARCHAR2(80 CHAR) NOT NULL,
    type_agregat VARCHAR2(32 CHAR) NOT NULL,
    agregat_id NUMBER(19) NOT NULL,
    payload CLOB NOT NULL,
    cree_le TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
    statut VARCHAR2(16 CHAR) DEFAULT 'PENDING' NOT NULL,
    tentatives NUMBER(10) DEFAULT 0 NOT NULL,
    prochaine_reprise TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
    bail_jusqua TIMESTAMP,
    jeton_bail VARCHAR2(36 CHAR),
    derniere_erreur VARCHAR2(1000 CHAR),

    CONSTRAINT pk_outbox_events PRIMARY KEY (id),
    CONSTRAINT ck_outbox_payload_json CHECK (payload IS JSON),
    CONSTRAINT ck_outbox_statut CHECK (statut IN ('PENDING', 'PROCESSING', 'DONE', 'FAILED')),
    CONSTRAINT ck_outbox_tentatives CHECK (tentatives >= 0)
);

CREATE INDEX ix_outbox_reprise
    ON outbox_events(statut, prochaine_reprise, bail_jusqua);

CREATE INDEX ix_outbox_agregat
    ON outbox_events(type_agregat, agregat_id, cree_le);
