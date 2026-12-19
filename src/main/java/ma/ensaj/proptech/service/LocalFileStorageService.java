package ma.ensaj.proptech.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;

/** Stockage local privé des documents (PDF, JPEG, PNG). */
@Service
public class LocalFileStorageService {

    public static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10 Mo
    public static final List<String> ALLOWED_TYPES = List.of("application/pdf", "image/jpeg", "image/png");

    public record StoredFile(String cleStockage, String nomOriginal, String typeContenu, long tailleOctets) {}
    public record DownloadedFile(byte[] contenu, String nomOriginal, String typeContenu, long tailleOctets) {}

    @Value("${app.storage.location:./uploads/documents}")
    private String storageLocation;

    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("Le fichier est obligatoire.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw BusinessException.badRequest("Le fichier dépasse la taille maximale autorisée (10 Mo).");
        }

        String nomOriginal = validerNomFichier(file.getOriginalFilename());
        try {
            byte[] contenu = file.getBytes();
            if (contenu.length == 0) {
                throw BusinessException.badRequest("Le fichier est vide.");
            }
            if (contenu.length > MAX_FILE_SIZE) {
                throw BusinessException.badRequest("Le fichier dépasse la taille maximale autorisée (10 Mo).");
            }

            String typeContenu = detecterFormat(contenu);
            String extension = extensionPourType(typeContenu);
            String cleStockage = UUID.randomUUID() + extension;

            Path dossier = dossierRacine();
            Files.createDirectories(dossier);
            Files.write(resoudreChemin(cleStockage), contenu);

            return new StoredFile(cleStockage, nomOriginal, typeContenu, contenu.length);
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de stocker le fichier.", ex);
        }
    }

    public byte[] loadBytes(String cleStockage) {
        Path cible = resoudreChemin(cleStockage);
        if (!Files.exists(cible)) {
            throw new ResourceNotFoundException("Fichier introuvable.");
        }
        try {
            return Files.readAllBytes(cible);
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de lire le fichier.", ex);
        }
    }

    public void delete(String cleStockage) {
        try {
            Files.deleteIfExists(resoudreChemin(cleStockage));
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de supprimer le fichier.", ex);
        }
    }

    private String validerNomFichier(String filename) {
        if (filename == null || filename.isBlank()) {
            throw BusinessException.badRequest("Le nom du fichier est invalide.");
        }
        String nom = filename.trim();
        if (nom.contains("/") || nom.contains("\\") || nom.contains("..") || nom.length() > 255) {
            throw BusinessException.badRequest("Le nom du fichier est interdit.");
        }
        return nom;
    }

    private String detecterFormat(byte[] contenu) {
        if (contenu.length >= 5 && "%PDF-".equals(new String(contenu, 0, 5, StandardCharsets.US_ASCII))) {
            return "application/pdf";
        }
        if (contenu.length >= 3 && (contenu[0] & 0xFF) == 0xFF && (contenu[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if (contenu.length >= 4 && (contenu[0] & 0xFF) == 0x89
                && contenu[1] == 'P' && contenu[2] == 'N' && contenu[3] == 'G') {
            return "image/png";
        }
        throw BusinessException.badRequest("Le fichier doit être un PDF, JPEG ou PNG valide.");
    }

    private String extensionPourType(String contentType) {
        if ("application/pdf".equals(contentType)) {
            return ".pdf";
        }
        if ("image/jpeg".equals(contentType)) {
            return ".jpg";
        }
        if ("image/png".equals(contentType)) {
            return ".png";
        }
        throw BusinessException.badRequest("Format de fichier non autorisé.");
    }

    private Path dossierRacine() {
        return Path.of(storageLocation).toAbsolutePath().normalize();
    }

    private Path resoudreChemin(String cleStockage) {
        if (cleStockage == null || !cleStockage.matches("[0-9a-f\\-]{36}\\.(pdf|jpg|png)")) {
            throw BusinessException.badRequest("Clé de stockage invalide.");
        }
        Path dossier = dossierRacine();
        Path cible = dossier.resolve(cleStockage).normalize();
        if (!cible.startsWith(dossier)) {
            throw BusinessException.badRequest("Chemin de stockage interdit.");
        }
        return cible;
    }
}
