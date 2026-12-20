-- Ajoute la contrainte d'integrite referentielle entre contrats.candidature_id et candidatures.id
ALTER TABLE contrats
    ADD CONSTRAINT fk_contrats_candidature
    FOREIGN KEY (candidature_id) REFERENCES candidatures(id);
