package ma.ensaj.proptech.controller.mvc;

import java.nio.charset.StandardCharsets;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.BienService;
import ma.ensaj.proptech.service.DocumentService;
import ma.ensaj.proptech.service.LocalFileStorageService;
import ma.ensaj.proptech.service.LocalFileStorageService.DownloadedFile;

@Controller
@RequiredArgsConstructor
@RequestMapping("/patrimoine/biens/{id}/documents")
public class DocumentMvcController {

    private final DocumentService service;
    private final BienService biens;

    @GetMapping
    public String liste(
            @PathVariable @Min(1) Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            Model model) {
        model.addAttribute("bien", biens.findById(id));
        model.addAttribute("documents", service.findByBien(id, PageRequest.of(page, 20, Sort.by(Sort.Direction.DESC, "creeLe", "id"))));
        model.addAttribute("maxFileSize", LocalFileStorageService.MAX_FILE_SIZE);
        model.addAttribute("allowedTypes", String.join(",", LocalFileStorageService.ALLOWED_TYPES));
        return "patrimoine/documents/liste";
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String upload(
            @PathVariable @Min(1) Long id,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes flash) {
        service.upload(id, file);
        flash.addFlashAttribute("succes", "Le document a été ajouté.");
        return "redirect:/patrimoine/biens/" + id + "/documents";
    }

    @GetMapping("/{documentId}/telecharger")
    public ResponseEntity<byte[]> telecharger(
            @PathVariable @Min(1) Long id,
            @PathVariable @Min(1) Long documentId) {
        DownloadedFile fichier = service.download(id, documentId);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(fichier.typeContenu()))
            .contentLength(fichier.tailleOctets())
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(fichier.nomOriginal(), StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(CacheControl.noStore())
            .body(fichier.contenu());
    }

    @PostMapping("/{documentId}/supprimer")
    public String supprimer(
            @PathVariable @Min(1) Long id,
            @PathVariable @Min(1) Long documentId,
            RedirectAttributes flash) {
        service.delete(id, documentId);
        flash.addFlashAttribute("succes", "Le document a été supprimé.");
        return "redirect:/patrimoine/biens/" + id + "/documents";
    }
}
