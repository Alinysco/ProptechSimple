ALTER TABLE challenges_otp ADD (
    version_contrat_id NUMBER(19),
    cree_le TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL
);

CREATE INDEX idx_otp_context
ON challenges_otp (
    utilisateur_id,
    action,
    version_contrat_id
);