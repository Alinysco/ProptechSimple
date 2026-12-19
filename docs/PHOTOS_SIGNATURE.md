# Photographies Signature

Les images publiques sont servies localement depuis `static/images/`. La [licence Pexels](https://www.pexels.com/license/) autorise leur utilisation dans une application. Les fichiers de démonstration sont identifiés comme illustratifs. Une couverture enregistrée les remplace automatiquement.

- [connexion.jpg](https://www.pexels.com/photo/323780/)
- [panorama.jpg](https://www.pexels.com/photo/1732414/)
- [appartement.jpg](https://www.pexels.com/photo/1643383/)
- [villa.jpg](https://www.pexels.com/photo/261146/)
- [studio.jpg](https://www.pexels.com/photo/271624/)
- [duplex.jpg](https://www.pexels.com/photo/1571460/)
- [maison.jpg](https://www.pexels.com/photo/259588/)
- [bureau.jpg](https://www.pexels.com/photo/260689/)
- [immobilier.jpg](https://www.pexels.com/photo/259950/)

## Intégration F2 — galerie par annonce

La migration V7__photos_annonces.sql complète V1 à V6. Vérifier la disponibilité du numéro 7 sur la branche cible avant intégration. Une base ayant déjà appliqué V7 doit conserver le nom et le contenu de cette migration. Hibernate reste en validation.

1. Préparer un répertoire absolu privé et persistant hors dépôt et hors répertoires web, accessible au seul compte applicatif. Définir PROPTECH_DOCUMENTS_RACINE sur ce dossier existant. Le lanceur local utilise %LOCALAPPDATA%/PropTech-local/documents-prives. En environnement multi-instance, monter le même volume privé sur toutes les instances.
2. Maven fournit le lecteur WebP TwelveMonkeys. Le plafond multipart est de 5 Mio par fichier et 51 Mio par requête. Conserver les contrôles applicatifs, dont 1 Mio pour les justificatifs PDF. Prévoir des limites compatibles côté proxy.
3. Démarrer avec Flyway, vérifier V7, puis photographier deux brouillons du même bien. Vérifier la persistance sur un second démarrage et la disparition des photos après retrait. Sauvegarder ensemble la base et le dossier privé.

### Enregistrement

Les formulaires MVC POST /annonces et POST /annonces/{id}/modifier envoient les fichiers, les identifiants à retirer, le choix principal et la liste ordonnée initiale versionPhotos. L’identité provient de Spring Security. Le serveur réutilise les contrôles F2 et le verrou du brouillon. Un changement simultané de galerie impose un rechargement. Pour changer de bien, retirer d’abord toutes les photos et enregistrer. Après une erreur, resélectionner les nouveaux fichiers.

Document conserve les métadonnées de chaque image au contexte BIEN. PhotoAnnonce associe un seul document à une annonce. Les rangs sont uniques de 0 à 9, avec vérification différée au commit pour permettre les permutations. Le rang 0 indique la couverture. La suppression de la couverture promeut la première image restante.

Le serveur vérifie extension, MIME, taille et décodage réel, avec un plafond de 20 millions de pixels et 10 000 pixels par axe. Il convertit les images en JPEG sans métadonnées, dimension maximale 2 048 pixels, fond blanc pour la transparence. Les originaux ne sont pas archivés. Les fichiers reçoivent des noms UUID dans photos-annonces/. Un rollback retire les nouveaux fichiers et la suppression physique des anciens intervient après commit. Un arrêt brutal ou un échec de suppression peut laisser un fichier orphelin. Vérifier les clés Oracle avant tout nettoyage.

### Consultation

GET /annonces/{id}/photos/{photoId} requiert une session MVC authentifiée. Les offres visibles suivent les règles du catalogue. Les photos privées requièrent le créateur autorisé et son affectation active. La liaison, le contexte BIEN, l’auteur, le bien, le type JPEG et le préfixe de stockage sont contrôlés. Le serveur renvoie les octets avec Cache-Control no-store. Les documents des candidatures restent hors de ce circuit. Les endpoints JSON existants conservent leur contrat.

Le rendu utilise la première photo enregistrée ou, en son absence, le visuel illustratif par type. La galerie de la fiche est accessible depuis Mes annonces. Les miniatures restent des liens utilisables sans le script de galerie.
