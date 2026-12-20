# Photographies Signature

Les images publiques sont servies localement depuis `src/main/resources/static/images/`. La [licence Pexels](https://www.pexels.com/license/) autorise leur utilisation dans une application. Les fichiers de démonstration sont identifiés comme illustratifs. Une couverture enregistrée les remplace automatiquement.

- [connexion.jpg](https://www.pexels.com/photo/323780/)
- [panorama.jpg](https://www.pexels.com/photo/1732414/)
- [appartement.jpg](https://www.pexels.com/photo/1643383/)
- [villa.jpg](https://www.pexels.com/photo/261146/)
- [studio.jpg](https://www.pexels.com/photo/271624/)
- [duplex.jpg](https://www.pexels.com/photo/1571460/)
- [maison.jpg](https://www.pexels.com/photo/259588/)
- [bureau.jpg](https://www.pexels.com/photo/260689/)
- [immobilier.jpg](https://www.pexels.com/photo/259950/)

## Intégration F2 — Galerie par annonce

Dans la version actuelle du schéma Flyway, la migration des photos est **`V8__photos_annonces.sql`** (et non `V7`). Hibernate reste en mode `validate`.

1. **Stockage local privé** : les fichiers sont enregistrés sous `app.storage.location=./uploads/documents` (sous-dossier `photos-annonces/` pour les annonces, `pieces-candidatures/` pour les justificatifs PDF, racine pour les documents F1). Le dossier `/uploads/` est ignoré par Git (`.gitignore`).
2. **Formats et limites** :
   - Photos d'annonces (`PhotoAnnonceService`) : JPG, PNG ou WebP, **5 Mo max** par fichier, **10 photos max** par annonce, nommage par UUID.
   - Justificatifs de candidature (`PieceCandidatureService`) : PDF valide (`%PDF-`), **1 Mo max**.
   - Documents F1 (`LocalFileStorageService` / `DocumentService`) : PDF, JPEG ou PNG vérifiés par signature magique (*magic bytes*), **10 Mo max**.
   - Limite multipart Spring Boot (`application.properties`) : `max-file-size=10MB`, `max-request-size=51MB`.
3. **Remarque d'audit** : l'ancienne dépendance TwelveMonkeys WebP et la ré-encodage JPEG ont été retirés lors de la simplification pédagogique afin de limiter le nombre de dépendances externes. Le stockage compatible S3 mentionné dans le sujet du professeur est facultatif (*« pourra intégrer »*).

### Enregistrement

Les formulaires MVC `POST /annonces` et `POST /annonces/{id}/modifier` envoient les fichiers, les identifiants à retirer, le choix principal et la liste ordonnée initiale `versionPhotos`. L'identité provient de Spring Security (`UtilisateurCourant`).

`Document` conserve les métadonnées de chaque image au contexte `BIEN`. `PhotoAnnonce` associe un seul document à une annonce. Les rangs sont uniques de `0` à `9`, avec contrainte Oracle `DEFERRABLE INITIALLY DEFERRED` pour permettre les permutations au commit. Le rang `0` indique la couverture.

### Consultation

`GET /annonces/{id}/photos/{photoId}` requiert une session MVC authentifiée. Les offres visibles suivent les règles du catalogue. Les photos privées requièrent l'agent autorisé et son affectation active. La liaison, le contexte `BIEN`, l'auteur, le bien, le type MIME et le préfixe de stockage sont contrôlés. Le serveur renvoie les octets avec `Cache-Control: no-store`.
