package ma.ensaj.proptech.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.PieceResponse;
import ma.ensaj.proptech.entity.Candidature;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.OutboxEvent;
import ma.ensaj.proptech.entity.StatutCandidature;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.DocumentRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PieceCandidatureService {

    private static final int TAILLE_MAX_PDF = 1_048_576; // 1 Mo

    private final CandidatureService candidatureService;
    private final UtilisateurCourant utilisateurCourant;
    private final DocumentRepository documentRepository;
    private final OutboxService outboxService;

    @Value("${app.storage.location:./uploads/documents}")
    private String racine;

    public List<PieceResponse> liste(Long dossierId) {
        candidatureService.chargerEtAutoriser(dossierId, false);
        List<PieceResponse> resultats = new ArrayList<>();
        for (Document doc : documentRepository.findByCandidatureIdAndContexteOrderById(dossierId, ContexteDocument.CANDIDATURE)) {
            resultats.add(PieceResponse.depuis(doc));
        }
        return resultats;
    }

    @Transactional
    public PieceResponse ajouter(Long dossierId, MultipartFile fichier) {
        Utilisateur candidat = utilisateurCourant.exigerCandidat();
        Candidature candidature = candidatureService.chargerEtAutoriser(dossierId, true);

        if (candidature.getStatut() != StatutCandidature.SOUMISE && candidature.getStatut() != StatutCandidature.EN_ETUDE) {
            throw BusinessException.conflict("Le dossier est clôturé.");
        }

        String nom = Objects.toString(fichier.getOriginalFilename(), "").trim();
        if (nom.length() > 180 || !nom.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || nom.contains("/") || nom.contains("\\") || nom.contains("..") || fichier.getSize() > TAILLE_MAX_PDF) {
            throw new IllegalArgumentException("Un fichier PDF de 1 Mo maximum est requis.");
        }

        try {
            byte[] contenu = fichier.getBytes();
            if (contenu.length < 5 || contenu.length > TAILLE_MAX_PDF
                    || !"%PDF-".equals(new String(contenu, 0, 5, StandardCharsets.US_ASCII))) {
                throw new IllegalArgumentException("Le fichier doit être un PDF valide de 1 Mo maximum.");
            }

            Path dir = repertoire();
            Files.createDirectories(dir);
            String cle = UUID.randomUUID().toString();
            Files.write(dir.resolve(cle), contenu);

            Document doc = new Document();
            doc.setAuteur(candidat);
            doc.setContexte(ContexteDocument.CANDIDATURE);
            doc.setCandidatureId(dossierId);
            doc.setNomOriginal(nom);
            doc.setCleStockage("pieces-candidatures/" + cle);
            doc.setTypeContenu("application/pdf");
            doc.setTailleOctets(contenu.length);
            doc.setCreeLe(LocalDateTime.now());
            documentRepository.save(doc);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("annonceId", candidature.getAnnonce().getId());
            payload.put("ancienStatut", candidature.getStatut().name());
            payload.put("nouveauStatut", candidature.getStatut().name());
            outboxService.publier("CANDIDATURE.PIECE_AJOUTEE", OutboxEvent.AGREGAT_CANDIDATURE, dossierId, payload);

            return PieceResponse.depuis(doc);
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Stockage privé indisponible.");
        }
    }

    public ResponseEntity<byte[]> telecharger(Long dossierId, Long pieceId) {
        candidatureService.chargerEtAutoriser(dossierId, false);
        Document doc = documentRepository
            .findByIdAndCandidatureIdAndContexte(pieceId, dossierId, ContexteDocument.CANDIDATURE)
            .orElseThrow(() -> new ResourceNotFoundException("Pièce introuvable."));

        if (!doc.getCleStockage().matches("pieces-candidatures/[0-9a-fA-F-]{36}")) {
            throw new ResourceNotFoundException("Pièce hors du stockage de candidatures.");
        }

        try {
            Path dir = repertoire();
            Path path = dir.resolve(doc.getCleStockage().substring("pieces-candidatures/".length())).normalize();
            if (!path.startsWith(dir) || !Files.exists(path)) {
                throw new ResourceNotFoundException("Fichier privé introuvable.");
            }
            byte[] donnees = Files.readAllBytes(path);
            return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(
                    HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename(doc.getNomOriginal(), StandardCharsets.UTF_8).build().toString()
                )
                .body(donnees);
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Stockage privé indisponible.");
        }
    }

    private Path repertoire() {
        return Path.of(racine).toAbsolutePath().normalize().resolve("pieces-candidatures");
    }
}
