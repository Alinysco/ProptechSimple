-- =====================================================================
-- Donnees de DEMONSTRATION (a executer a la main, jamais par Flyway).
-- Executer avec SQL Developer / SQL*Plus connecte en tant que "proptech",
-- APRES un premier demarrage de l'application (Flyway cree les tables).
-- Mot de passe de tous les comptes : Proptech123!
-- Script rejouable : ne cree que ce qui n'existe pas deja.
-- =====================================================================

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'proprietaire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'PROPRIETAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'proprietaire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'locataire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'LOCATAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'locataire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'gestionnaire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'GESTIONNAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'gestionnaire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'prestataire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'PRESTATAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'prestataire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'prestataire2@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'PRESTATAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'prestataire2@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'agent@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'AGENT'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'agent@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'candidat@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'CANDIDAT'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'candidat@test.ma');

INSERT INTO biens (reference, proprietaire_id, adresse, ville, type, surface, actif)
SELECT 'BIEN-DEV-001', u.id, '12 rue Mohammed V', 'El Jadida', 'APPARTEMENT', 75.50, 1
FROM utilisateurs u
WHERE u.email = 'proprietaire@test.ma'
  AND NOT EXISTS (SELECT 1 FROM biens b WHERE b.reference = 'BIEN-DEV-001');

INSERT INTO biens (reference, proprietaire_id, adresse, ville, type, surface, actif)
SELECT 'BIEN-DEV-002', u.id, '5 avenue Hassan II', 'Casablanca', 'STUDIO', 32.00, 1
FROM utilisateurs u
WHERE u.email = 'proprietaire@test.ma'
  AND NOT EXISTS (SELECT 1 FROM biens b WHERE b.reference = 'BIEN-DEV-002');

-- ---------------------------------------------------------------------
-- Contrat ACTIF du locataire sur BIEN-DEV-001 (necessaire pour signaler un
-- incident) + echeances 2026 et paiements pour le reporting F7.
-- Janvier a octobre : payes (CONFIRME). Novembre : paiement seulement
-- DECLARE (ne compte pas). Decembre : rien. => 2 echeances en retard.
-- ---------------------------------------------------------------------
INSERT INTO contrats (reference, bien_id, locataire_id, gestionnaire_id, statut, cree_le)
SELECT 'CTR-DEV-001', b.id, l.id, g.id, 'ACTIF', SYSTIMESTAMP
FROM biens b, utilisateurs l, utilisateurs g
WHERE b.reference = 'BIEN-DEV-001'
  AND l.email = 'locataire@test.ma'
  AND g.email = 'gestionnaire@test.ma'
  AND NOT EXISTS (SELECT 1 FROM contrats c WHERE c.reference = 'CTR-DEV-001');

INSERT INTO versions_contrat (contrat_id, numero, date_debut, date_fin, loyer, charges,
                              jour_echeance, statut, date_effet, auteur_id, motif, cree_le)
SELECT c.id, 1, DATE '2026-01-01', DATE '2026-12-31', 3500, 300,
       5, 'VALIDEE', DATE '2026-01-01', g.id, 'Version initiale', SYSTIMESTAMP
FROM contrats c, utilisateurs g
WHERE c.reference = 'CTR-DEV-001'
  AND g.email = 'gestionnaire@test.ma'
  AND NOT EXISTS (SELECT 1 FROM versions_contrat v WHERE v.contrat_id = c.id AND v.numero = 1);

INSERT INTO echeances (contrat_id, periode, montant, date_limite)
SELECT v.cid, v.periode, 3800, v.dl
FROM (
    SELECT c.id AS cid,
           TO_CHAR(ADD_MONTHS(DATE '2026-01-01', LEVEL - 1), 'YYYY-MM') AS periode,
           ADD_MONTHS(DATE '2026-01-05', LEVEL - 1) AS dl
    FROM (SELECT id FROM contrats WHERE reference = 'CTR-DEV-001') c
    CONNECT BY LEVEL <= 12
) v
WHERE NOT EXISTS (SELECT 1 FROM echeances e WHERE e.contrat_id = v.cid AND e.periode = v.periode);

INSERT INTO paiements (echeance_id, montant, statut, reference_externe, mode_paiement,
                       date_versement, date_confirmation)
SELECT e.id, e.montant, 'CONFIRME', 'PAY-DEV-' || e.periode, 'VIREMENT',
       CAST(e.date_limite AS TIMESTAMP), CAST(e.date_limite AS TIMESTAMP)
FROM echeances e JOIN contrats c ON c.id = e.contrat_id
WHERE c.reference = 'CTR-DEV-001'
  AND e.periode <= '2026-10'
  AND NOT EXISTS (SELECT 1 FROM paiements p WHERE p.reference_externe = 'PAY-DEV-' || e.periode);

INSERT INTO paiements (echeance_id, montant, statut, reference_externe, mode_paiement,
                       date_versement, date_confirmation)
SELECT e.id, e.montant, 'DECLARE', 'PAY-DEV-2026-11', 'VIREMENT',
       CAST(e.date_limite AS TIMESTAMP), NULL
FROM echeances e JOIN contrats c ON c.id = e.contrat_id
WHERE c.reference = 'CTR-DEV-001'
  AND e.periode = '2026-11'
  AND NOT EXISTS (SELECT 1 FROM paiements p WHERE p.reference_externe = 'PAY-DEV-2026-11');

COMMIT;

-- Verification
SELECT u.email, r.nom AS role FROM utilisateurs u JOIN roles r ON r.id = u.role_id
WHERE u.email LIKE '%@test.ma' ORDER BY u.email;
SELECT id, reference, ville FROM biens WHERE reference LIKE 'BIEN-DEV-%';
SELECT c.reference, c.statut, (SELECT COUNT(*) FROM echeances e WHERE e.contrat_id = c.id) AS nb_echeances FROM contrats c WHERE c.reference = 'CTR-DEV-001';
