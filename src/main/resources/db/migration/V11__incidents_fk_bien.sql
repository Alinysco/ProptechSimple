-- Relie incidents.bien_id a la table biens (l'entite Bien est maintenant disponible).
-- Si la migration echoue : des incidents de test referencent un bien inexistant,
-- supprimer ces lignes puis relancer.
ALTER TABLE incidents
    ADD CONSTRAINT fk_incidents_bien
    FOREIGN KEY (bien_id) REFERENCES biens(id);
