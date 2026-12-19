package ma.ensaj.proptech.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.response.AnnonceResponse;
import ma.ensaj.proptech.entity.Annonce;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.PhotoAnnonce;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.AnnonceRepository;
import ma.ensaj.proptech.repository.jpa.PhotoAnnonceRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Gestion simple des photos d'annonces (JPG, PNG, WebP). */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PhotoAnnonceService {

    public record PhotoContenu(byte[] donnees, String typeContenu) {}

    private static final int TAILLE_MAX_PHOTO = 5 * 1024 * 1024; // 5 Mo
    private static final String DOSSIER_PHOTOS = "photos-annonces/";
    private static final List<String> TYPES_AUTORISES = List.of("image/jpeg", "image/png", "image/webp");

    private final AnnonceService annonces;
    private final AnnonceRepository offres;
    private final PhotoAnnonceRepository photos;
    private final UtilisateurCourant courant;

    @Value("${app.storage.location:./uploads/documents}")
    private String racine;

    public Map<Long, Long> couvertures(Page<AnnonceResponse> page) {
        Map<Long, Long> resultat = new HashMap<>();
        if (!page.isEmpty()) {
            List<Long> ids = new ArrayList<>();
            for (AnnonceResponse a : page.getContent()) {
                ids.add(a.id());
            }
            for (PhotoAnnonce photo : photos.findByAnnonce_IdInAndRang(ids, 0)) {
                resultat.put(photo.getAnnonce().getId(), photo.getId());
            }
        }
        return resultat;
    }

    public List<Long> galerie(Long id) {
        annonces.consulterMonAnnonce(id);
        List<Long> ids = new ArrayList<>();
        for (PhotoAnnonce p : photos.findByAnnonce_IdOrderByRang(id)) {
            ids.add(p.getId());
        }
        return ids;
    }

    public PhotoContenu lire(Long id, Long photoId) {
        Utilisateur utilisateur = courant.exigerParticipantVisites();
        PhotoAnnonce photo = photos.findByIdAndAnnonce_Id(photoId, id)
            .orElseThrow(() -> new ResourceNotFoundException("Photo introuvable."));

        if (offres.compterVisible(id) == 0) {
            if (!"AGENT".equals(utilisateur.getRole().getNom())) {
                throw new ResourceNotFoundException("Photo introuvable.");
            }
            annonces.consulterMonAnnonce(id);
        }

        verifierDocument(photo);
        try {
            byte[] donnees = lireOctetsPhoto(photo.getDocument());
            return new PhotoContenu(donnees, photo.getDocument().getTypeContenu());
        } catch (IOException e) {
            throw new ResourceNotFoundException("Photo indisponible.");
        }
    }

    @Transactional
    public AnnonceResponse enregistrer(
            Long id,
            AnnonceFormulaire formulaire,
            List<MultipartFile> fichiers,
            List<Long> retraits,
            String principale,
            String version) {

        AnnonceResponse offre = (id == null)
            ? annonces.creerBrouillon(formulaire)
            : annonces.modifierBrouillon(id, formulaire);

        List<PhotoAnnonce> liste = new ArrayList<>(photos.findByAnnonce_IdOrderByRang(offre.id()));
        List<String> idsActuels = new ArrayList<>();
        for (PhotoAnnonce p : liste) {
            idsActuels.add(p.getId().toString());
        }
        if (!String.join(",", idsActuels).equals(version)) {
            throw new IllegalArgumentException("La galerie a changé. Rechargez le formulaire avant de recommencer.");
        }

        Set<Long> aSupprimer = new HashSet<>(retraits);
        if (aSupprimer.size() != retraits.size()) {
            throw new IllegalArgumentException("Sélection de photos invalide.");
        }
        for (Long retraitId : aSupprimer) {
            boolean existe = false;
            for (PhotoAnnonce p : liste) {
                if (p.getId().equals(retraitId)) {
                    existe = true;
                    break;
                }
            }
            if (!existe) {
                throw new IllegalArgumentException("Sélection de photos invalide.");
            }
        }
        if (liste.size() - aSupprimer.size() + fichiers.size() > 10) {
            throw new IllegalArgumentException("Une annonce accepte 10 photos au maximum.");
        }

        Annonce annonce = offres.getReferenceById(offre.id());
        PhotoAnnonce couverture = null;

        try {
            for (PhotoAnnonce photo : List.copyOf(liste)) {
                verifierDocument(photo);
                if (aSupprimer.contains(photo.getId())) {
                    supprimerFichierPhoto(photo.getDocument());
                    photos.delete(photo);
                    liste.remove(photo);
                } else if (("id-" + photo.getId()).equals(principale)) {
                    couverture = photo;
                }
            }

            for (int i = 0; i < fichiers.size(); i++) {
                PhotoAnnonce photo = new PhotoAnnonce();
                photo.setAnnonce(annonce);
                photo.setDocument(creerDocumentPhoto(annonce, fichiers.get(i)));
                photo.setRang(liste.size());
                liste.add(photo);
                if (("new-" + i).equals(principale)) {
                    couverture = photo;
                }
            }
        } catch (IOException e) {
            log.warn("Échec du stockage photo : {}", e.getMessage());
            throw new IllegalArgumentException("Stockage photo indisponible. Aucune modification enregistrée.", e);
        }

        if (!principale.isEmpty() && couverture == null) {
            throw new IllegalArgumentException("Photo principale invalide.");
        }
        if (couverture != null) {
            liste.remove(couverture);
            liste.add(0, couverture);
        }

        for (int i = 0; i < liste.size(); i++) {
            PhotoAnnonce photo = liste.get(i);
            photo.setRang(i);
            if (photo.getId() == null) {
                photos.save(photo);
            }
        }
        return offre;
    }

    private void verifierDocument(PhotoAnnonce photo) {
        Document d = photo.getDocument();
        Annonce a = photo.getAnnonce();
        if (d.getContexte() != ContexteDocument.BIEN
                || d.getCandidatureId() != null
                || d.getBien() == null
                || !d.getBien().getId().equals(a.getBien().getId())
                || !d.getAuteur().getId().equals(a.getAgent().getId())
                || !TYPES_AUTORISES.contains(d.getTypeContenu())
                || !d.getCleStockage().startsWith(DOSSIER_PHOTOS)) {
            throw new ResourceNotFoundException("Photo inaccessible.");
        }
    }

    private Document creerDocumentPhoto(Annonce annonce, MultipartFile fichier) throws IOException {
        if (fichier == null || fichier.isEmpty()) {
            throw new IllegalArgumentException("Image illisible : le fichier est vide.");
        }
        if (fichier.getSize() > TAILLE_MAX_PHOTO) {
            throw new IllegalArgumentException("Cette photo dépasse la limite de 5 Mo.");
        }

        String nom = Objects.toString(fichier.getOriginalFilename(), "").trim();
        if (nom.contains("/") || nom.contains("\\") || nom.contains("..") || !nom.contains(".")) {
            throw new IllegalArgumentException("Nom de photo invalide.");
        }
        String ext = nom.substring(nom.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String typeContenu = typePourExtension(ext);
        if (typeContenu == null) {
            throw new IllegalArgumentException("Format non accepté. Choisissez une image JPG, PNG ou WebP.");
        }

        byte[] contenu = fichier.getBytes();
        String cle = DOSSIER_PHOTOS + UUID.randomUUID() + "." + ext;
        Path chemin = cheminPhoto(cle);
        Files.createDirectories(chemin.getParent());
        Files.write(chemin, contenu);

        Document doc = new Document();
        doc.setAuteur(annonce.getAgent());
        doc.setBien(annonce.getBien());
        doc.setContexte(ContexteDocument.BIEN);
        doc.setNomOriginal(nom.length() <= 255 ? nom : "photo." + ext);
        doc.setTypeContenu(typeContenu);
        doc.setCleStockage(cle);
        doc.setTailleOctets(contenu.length);
        doc.setCreeLe(LocalDateTime.now());
        return doc;
    }

    private String typePourExtension(String ext) {
        if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            return "image/jpeg";
        }
        if ("png".equals(ext)) {
            return "image/png";
        }
        if ("webp".equals(ext)) {
            return "image/webp";
        }
        return null;
    }

    private byte[] lireOctetsPhoto(Document doc) throws IOException {
        Path chemin = cheminPhoto(doc.getCleStockage());
        if (!Files.exists(chemin)) {
            throw new IOException("Fichier photo introuvable.");
        }
        return Files.readAllBytes(chemin);
    }

    private void supprimerFichierPhoto(Document doc) {
        try {
            Files.deleteIfExists(cheminPhoto(doc.getCleStockage()));
        } catch (IOException ex) {
            log.warn("Impossible de supprimer la photo {} : {}", doc.getCleStockage(), ex.getMessage());
        }
    }

    private Path cheminPhoto(String cle) throws IOException {
        if (cle == null || !cle.matches("photos-annonces/[0-9a-f\\-]{36}\\.(jpg|jpeg|png|webp)")) {
            throw new IOException("Clé de photo invalide.");
        }
        Path dossier = Path.of(racine).toAbsolutePath().normalize().resolve(DOSSIER_PHOTOS);
        Path cible = dossier.resolve(cle.substring(DOSSIER_PHOTOS.length())).normalize();
        if (!cible.startsWith(dossier)) {
            throw new IOException("Chemin photo interdit.");
        }
        return cible;
    }
}
