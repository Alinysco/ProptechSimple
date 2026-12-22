# OpenAPI et Swagger UI — PropTech

## Accès

Après démarrage d'Oracle, MongoDB, Mailpit et de l'application Spring Boot :

| Ressource | URL locale |
| --- | --- |
| Interface interactive Swagger UI | http://localhost:8080/swagger-ui.html |
| Spécification OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Spécification OpenAPI YAML | http://localhost:8080/v3/api-docs.yaml |

La spécification est générée depuis les contrôleurs et DTO existants avec
`springdoc-openapi-starter-webmvc-ui` 3.3.0, compatible Spring Boot 4.
Les paramètres, schémas de requête/réponse, contraintes Bean Validation et opérations
sont dérivés du code ; les résumés, rôles et règles importantes sont documentés en français.

Seuls `ma.ensaj.proptech.controller.api` et les routes `/api/**` sont inclus.
Les pages Thymeleaf, Actuator et les endpoints de connexion Google OIDC sont exclus.
La maintenance et le reporting restent des parcours MVC : cette intégration n'ajoute
pas de nouvelles API métier pour ces modules.

## Tester les API avec un JWT

1. Ouvrir Swagger UI, rubrique **Authentification**.
2. Ouvrir **POST /api/auth/login**, cliquer sur **Try it out**, renseigner les
   identifiants d'un compte local, puis **Execute**. Exemple pour la base de démonstration :

   ```json
   {
     "email": "gestionnaire@test.ma",
     "password": "Proptech123!"
   }
   ```

   Ce compte n'existe qu'après exécution manuelle de `scripts/dev/seed_dev.sql`.
   Ces identifiants sont réservés au développement local.

3. Copier la valeur `accessToken` de la réponse `200`.
4. Cliquer sur **Authorize**, coller le jeton dans **bearerAuth**, sans ajouter
   le préfixe `Bearer`, puis valider et fermer la fenêtre.
5. Exécuter par exemple **GET /api/biens** avec le compte gestionnaire.

Swagger UI ajoute l'en-tête `Authorization: Bearer <jeton>`. Le rôle et les droits
sur chaque ressource restent contrôlés par l'application. Un compte candidat n'obtient
pas les droits du gestionnaire en utilisant Swagger UI.

Les jetons ne sont pas persistés entre les rechargements de la page. Après expiration
(`expiresIn`, en secondes), se reconnecter et remplacer le jeton dans **Authorize**.
La session de connexion des pages MVC ne remplace pas le JWT des API REST.

## Groupes documentés

- Authentification ; biens ; équipements ; disponibilités ; documents privés ; affectations.
- Annonces ; créneaux agents ; visites ; candidatures et justificatifs.
- Contrats, versions, audit et activation OTP.
- Échéances, paiements et callback du prestataire.

Les listes paginées utilisent `page=0` pour la première page et `taille` pour le
nombre d'éléments. Les filtres du catalogue sont des paramètres de requête séparés :
`ville`, `type`, `budget`, `surface`, `date`.

### Fichiers

- **POST /api/biens/{bienId}/documents** : `multipart/form-data`, champ `file`,
  PDF/JPEG/PNG, maximum 10 Mo ; gestionnaire uniquement.
- **POST /api/candidatures/{id}/pieces** : `multipart/form-data`, champ `fichier`,
  PDF de 1 Mo maximum ; candidat concerné et dossier encore modifiable.
- Les téléchargements sont décrits comme des réponses binaires, et non comme du JSON.

### Activation d'un contrat

Avec un JWT gestionnaire, suivre les transitions autorisées : création, validation,
signature, puis **POST /api/contrats/{id}/otp**. Lire le code dans Mailpit
(`http://localhost:8025`) et appeler **POST /api/contrats/{id}/activer** avec le
`challengeId` retourné et le code reçu. Aucun code OTP n'est renvoyé dans la documentation.

## Callback de paiement : signature dédiée

**POST /api/integrations/paiements/callback** ne nécessite pas de JWT utilisateur,
mais exige une signature valide dans `X-Payment-Signature`.

Dans **Authorize > paymentSignature**, saisir la signature de la notification
produite par le prestataire ou le simulateur existant, puis envoyer le corps correspondant.
Swagger UI ne calcule pas la signature : elle doit correspondre à la notification.
**Ne jamais saisir `PAYMENT_CALLBACK_SECRET` ou `OTP_SECRET` dans Swagger UI.**
Le simulateur Java n'est pas exposé comme un nouvel endpoint HTTP par cette intégration.

Une notification identique déjà traitée retourne `dejaTraite=true` sans dupliquer le
paiement. Une incohérence de référence, montant, solde ou transition peut retourner `409`.

## Réponses HTTP

| Code | Signification |
| --- | --- |
| `200` | Consultation ou action réussie ; callback traité ou déjà traité. |
| `201` | Création réussie. Les opérations retournant `Location` sont identifiées dans la spécification. |
| `204` | Suppression ou archivage réussi, sans corps de réponse. |
| `400` | Requête, paramètres, validation ou code OTP invalides. |
| `401` | JWT absent/invalide/expiré, identifiants invalides ou signature de callback invalide. |
| `403` | Rôle ou accès à la ressource refusé. |
| `404` | Ressource introuvable ou masquée par un contrôle d'accès. |
| `409` | Conflit métier : état, période, référence ou solde. |
| `413` | Limite d'envoi multipart dépassée. |

Les erreurs gérées par `GlobalApiExceptionHandler` utilisent `ApiErrorResponse` :
`timestamp`, `status`, `error`, `message`, `path`, `fieldErrors`.
Les refus produits directement par Spring Security avant le contrôleur peuvent ne pas
contenir ce corps JSON, notamment un `401` pour un JWT absent.

## Configuration et exposition

Les GET de Swagger UI et de la spécification sont publics pour la démonstration locale.
Les API métier restent protégées et aucune règle CSRF des pages MVC n'a été désactivée.
Pour désactiver la génération et l'interface dans un environnement déployé, définir
avant le lancement de Spring Boot :

```powershell
$env:APP_API_DOCS_ENABLED = "false"
```

Pour réactiver, supprimer cette variable ou la mettre à `true`, puis redémarrer
l'application. Vérifier la politique d'exposition avant un déploiement public.

Fichiers concernés : `pom.xml`, `config/OpenApiConfig.java`, `config/SecurityConfig.java`,
`application.properties`, annotations des contrôleurs REST et DTO de connexion.

## Vérification automatisée sans bases de données

```powershell
.\mvnw.cmd test "-Dtest=OpenApiDocumentationTest" "-Dproptech.external-tests=false"
```

Les tests utilisent les vrais mappings MVC, le générateur springdoc et les filtres
Spring Security, avec services métier simulés. Ils vérifient :

- documentation publique de toutes les opérations REST, sans pages MVC ;
- sécurité JWT globale, login public et signature dédiée au callback ;
- accès à Swagger UI, sa configuration et l'export YAML ;
- maintien du refus des API protégées sans JWT ;
- codes `201`/`204`, erreurs, fichiers binaires/multipart, filtres du catalogue et mot de passe en écriture seule.

Les essais métier via **Try it out** nécessitent, eux, les dépendances et données réelles.
**Ils modifient réellement les données : utiliser une base de démonstration.**
