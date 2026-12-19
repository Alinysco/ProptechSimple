package ma.ensaj.proptech.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.dto.response.DocumentResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.DocumentRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.service.LocalFileStorageService.DownloadedFile;
import ma.ensaj.proptech.service.LocalFileStorageService.StoredFile;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final BienRepository bienRepository;
    private final UtilisateurCourant utilisateurCourant;
    private final LocalFileStorageService fileStorageService;

    @Transactional
    public DocumentResponse upload(Long bienId, MultipartFile file) {
        Utilisateur auteur = utilisateurCourant.verifierGestionnaire();
        Bien bien = getBienActifForUpdate(bienId);

        StoredFile storedFile = fileStorageService.store(file);

        Document document = new Document();
        document.setBien(bien);
        document.setAuteur(auteur);
        document.setContexte(ContexteDocument.BIEN);
        document.setCandidatureId(null);
        document.setNomOriginal(storedFile.nomOriginal());
        document.setCleStockage(storedFile.cleStockage());
        document.setTypeContenu(storedFile.typeContenu());
        document.setTailleOctets(storedFile.tailleOctets());
        document.setCreeLe(LocalDateTime.now(ZoneOffset.UTC));

        return toResponse(documentRepository.saveAndFlush(document));
    }

    public DocumentResponse findById(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return toResponse(getDocumentOrThrow(bienId, id));
    }

    public Page<DocumentResponse> findByBien(Long bienId, Pageable pageable) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);
        return documentRepository.findByBien_IdAndContexte(bienId, ContexteDocument.BIEN, pageable)
            .map(this::toResponse);
    }

    public DownloadedFile download(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        utilisateurCourant.verifierConsultationBien(bien);

        Document document = getDocumentOrThrow(bienId, id);
        byte[] contenu = fileStorageService.loadBytes(document.getCleStockage());
        return new DownloadedFile(
            contenu,
            document.getNomOriginal(),
            document.getTypeContenu(),
            document.getTailleOctets()
        );
    }

    @Transactional
    public void delete(Long bienId, Long id) {
        utilisateurCourant.verifierGestionnaire();
        getBienActifForUpdate(bienId);

        Document document = getDocumentOrThrow(bienId, id);
        String cleStockage = document.getCleStockage();
        documentRepository.delete(document);
        supprimerSurDisque(cleStockage);
    }

    private DocumentResponse toResponse(Document document) {
        Long bienId = document.getBien().getId();
        String downloadUrl = "/api/biens/" + bienId + "/documents/" + document.getId() + "/download";
        return new DocumentResponse(
            document.getId(),
            bienId,
            document.getAuteur().getId(),
            document.getAuteur().getEmail(),
            document.getNomOriginal(),
            document.getTypeContenu(),
            document.getTailleOctets(),
            document.getCreeLe(),
            downloadUrl
        );
    }

    private Bien getBienOrThrow(Long bienId) {
        return bienRepository.findById(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Bien getBienActifForUpdate(Long bienId) {
        Bien bien = bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() -> new ResourceNotFoundException("Bien introuvable : " + bienId));
        if (!bien.isActif()) {
            throw BusinessException.conflict("Impossible de modifier les documents d'un bien archivé.");
        }
        return bien;
    }

    private Document getDocumentOrThrow(Long bienId, Long id) {
        return documentRepository.findByIdAndBien_IdAndContexte(id, bienId, ContexteDocument.BIEN)
            .orElseThrow(() -> new ResourceNotFoundException("Document introuvable : " + id));
    }

    private void supprimerSurDisque(String cleStockage) {
        try {
            fileStorageService.delete(cleStockage);
        } catch (RuntimeException ex) {
            log.warn("Impossible de supprimer le fichier {} sur le disque : {}", cleStockage, ex.getMessage());
        }
    }
}
