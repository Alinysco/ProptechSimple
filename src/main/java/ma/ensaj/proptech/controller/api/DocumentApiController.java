package ma.ensaj.proptech.controller.api;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.DocumentResponse;
import ma.ensaj.proptech.service.DocumentService;
import ma.ensaj.proptech.service.LocalFileStorageService.DownloadedFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/biens/{bienId}/documents")
public class DocumentApiController {

    private final DocumentService documentService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> upload(
            @PathVariable @Min(1) Long bienId,
            @RequestParam("file") MultipartFile file) {
        DocumentResponse response = documentService.upload(bienId, file);
        URI location = URI.create("/api/biens/" + bienId + "/documents/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public ResponseEntity<Page<DocumentResponse>> findAll(
            @PathVariable @Min(1) Long bienId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        Pageable pageable = PageRequest.of(page, taille, Sort.by(Sort.Direction.DESC, "creeLe", "id"));
        return ResponseEntity.ok(documentService.findByBien(bienId, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> findById(
            @PathVariable @Min(1) Long bienId,
            @PathVariable @Min(1) Long id) {
        return ResponseEntity.ok(documentService.findById(bienId, id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(
            @PathVariable @Min(1) Long bienId,
            @PathVariable @Min(1) Long id) {
        DownloadedFile document = documentService.download(bienId, id);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(document.nomOriginal(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(document.typeContenu()))
            .contentLength(document.tailleOctets())
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noStore())
            .body(document.contenu());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable @Min(1) Long bienId,
            @PathVariable @Min(1) Long id) {
        documentService.delete(bienId, id);
        return ResponseEntity.noContent().build();
    }
}
