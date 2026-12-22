package ma.gov.finances.fos.backendprestation.pret.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.gov.finances.fos.backendprestation.pret.dto.PretFrontofficeDtos.*;
import ma.gov.finances.fos.backendprestation.pret.exception.PretFrontofficeException;
import ma.gov.finances.fos.backendprestation.pret.service.PretFrontofficeService;
import ma.gov.finances.fos.backendprestation.pret.service.PretFrontofficeService.FileDownloadResult;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Front-Office REST API for the Prêt & Don module.
 * Authenticated via the existing InternalTokenFilter (request attribute "matricule").
 */
@RestController
@RequestMapping("/api/pret/frontoffice")
public class PretFrontofficeController {

    private final PretFrontofficeService service;

    public PretFrontofficeController(PretFrontofficeService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public ResponseEntity<MemberProfileDto> getProfile(HttpServletRequest request) {
        return ResponseEntity.ok(service.getMemberProfile(requireMatricule(request)));
    }

    @GetMapping("/catalog")
    public ResponseEntity<List<CatalogPrestationDto>> getCatalog(HttpServletRequest request) {
        return ResponseEntity.ok(service.getCatalog(requireMatricule(request)));
    }

    @GetMapping("/catalog/{versionId}")
    public ResponseEntity<CatalogDetailDto> getCatalogDetail(
            @PathVariable Long versionId,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(service.getCatalogDetail(requireMatricule(request), versionId));
    }

    @PostMapping("/simulate")
    public ResponseEntity<AmortizationPreviewResponse> simulate(
            @Valid @RequestBody AmortizationPreviewRequest body,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(service.previewAmortization(requireMatricule(request), body));
    }

    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadedFileResponse> uploadFile(
            @RequestPart("file") MultipartFile file,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.uploadFile(requireMatricule(request), file));
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> downloadOwnFile(
            @PathVariable Long fileId,
            HttpServletRequest request
    ) {
        FileDownloadResult res = service.downloadOwnFile(requireMatricule(request), fileId);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(res.contentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + res.originalName() + "\"")
                .body(res.resource());
    }

    @PostMapping("/demandes")
    public ResponseEntity<MemberDemandeDetailDto> submitDemande(
            @Valid @RequestBody SubmitDemandeRequest body,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.submitDemande(requireMatricule(request), body));
    }

    @GetMapping("/demandes")
    public ResponseEntity<List<MemberDemandeSummaryDto>> listMyDemandes(HttpServletRequest request) {
        return ResponseEntity.ok(service.listMyDemandes(requireMatricule(request)));
    }

    @GetMapping("/demandes/{demandeId}")
    public ResponseEntity<MemberDemandeDetailDto> getMyDemandeDetail(
            @PathVariable Long demandeId,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(service.getMyDemandeDetail(requireMatricule(request), demandeId));
    }

    @PostMapping(value = "/demandes/{demandeId}/rescan", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MemberDemandeDetailDto> rescanDocument(
            @PathVariable Long demandeId,
            @RequestParam(required = false) Long requiredDocumentId,
            @RequestParam(required = false) Long demandeDocumentId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String comment,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(service.rescanDocument(
                requireMatricule(request), demandeId, requiredDocumentId, demandeDocumentId, file, comment
        ));
    }

    @PostMapping("/demandes/{demandeId}/withdraw")
    public ResponseEntity<MemberDemandeDetailDto> withdrawDemande(
            @PathVariable Long demandeId,
            @RequestBody(required = false) WithdrawDemandeRequest body,
            HttpServletRequest request
    ) {
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.ok(service.withdrawDemande(requireMatricule(request), demandeId, reason));
    }

    private Integer requireMatricule(HttpServletRequest request) {
        Object attr = request.getAttribute("matricule");
        if (attr == null) {
            throw new PretFrontofficeException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Session expirée, veuillez vous reconnecter.");
        }
        try {
            return Integer.parseInt(attr.toString().trim());
        } catch (NumberFormatException e) {
            throw new PretFrontofficeException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN_MATRICULE",
                    "Matricule invalide dans le token.");
        }
    }
}
