package ma.gov.finances.fos.backendprestation.controller;

import ma.gov.finances.fos.backendprestation.dto.FactureEstivageScanDTO;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.dto.DossierAvecChoixRequest;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import ma.gov.finances.fos.backendprestation.service.ChoixEstivageEteService;
import ma.gov.finances.fos.backendprestation.service.DossierEstivageEteService;
//import ma.gov.finances.fos.backendprestation.service.IpRateLimitingService;
import ma.gov.finances.fos.backendprestation.service.ScanDocumentEstivageService;
import ma.gov.finances.fos.backendprestation.util.FileValidationUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dossiers-estivage-ete")
public class DossierEstivageEteController {

    private final DossierEstivageEteService dossierService;
    //    private final IpRateLimitingService rateLimitingService;
    private final ChoixEstivageEteService choixEstivageEteService;
    private final ScanDocumentEstivageService scanDocumentEstivageService;

    @Value("${upload.scan-documents.path}")
    private String uploadDir;

    public DossierEstivageEteController(DossierEstivageEteService dossierService, ChoixEstivageEteService choixEstivageEteService, ScanDocumentEstivageService scanDocumentEstivageService) {
        this.dossierService = dossierService;
        this.choixEstivageEteService = choixEstivageEteService;
        this.scanDocumentEstivageService = scanDocumentEstivageService;
    }

    @GetMapping("/adherent/{matricule}")
    public ResponseEntity<List<DossierEstivageEte>> getDossierEstivageEtesByAdherent(
            @PathVariable Integer matricule,
            HttpServletRequest request) {

        verifierProprietaire(matricule, request);
        return ResponseEntity.ok(dossierService.getDossierEstivageEtesByAdherent(matricule));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DossierEstivageEte> getDossierEstivageEteById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        verifierProprietaireDossier(id, matriculeConnecte);
        DossierEstivageEte dossier = dossierService.getDossierEstivageEteById(id);
        return ResponseEntity.status(HttpStatus.OK).body(dossier);
    }

    @GetMapping("/adherent/{matricule}/stats")
    public ResponseEntity<?> getBeneficeStats(
            @PathVariable Integer matricule,
            HttpServletRequest request) {

        verifierProprietaire(matricule, request);
        try {
            return ResponseEntity.ok(dossierService.calculerStatsBenefices(matricule));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/dossier-complet")
    @Transactional  // Tout ou rien
    public ResponseEntity<?> createDossierComplet(@RequestBody DossierAvecChoixRequest dossierRequest, HttpServletRequest request) throws CantProceedException, ElementNotFoundException {
        // Vérifier le token EN PREMIER, avant toute opération DB
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }

        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(dossierRequest.getDossier().getMatricule())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }
        try {
            DossierEstivageEte savedDossier = dossierService.saveDossierEstivageEte(dossierRequest.getDossier());
            choixEstivageEteService.createChoixList(dossierRequest.getChoix(), savedDossier.getId());
            return ResponseEntity.ok(savedDossier);
        } catch (Exception e) {
            // La transaction est déjà rollbackée automatiquement
            System.out.println("Problème dans la création " + e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(e.getMessage());
        }
    }


    private Integer getMatriculeFromToken(HttpServletRequest request) {
        String matriculeStr = (String) request.getAttribute("matricule");
        if (matriculeStr == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token invalide");
        }
        try {
            return Integer.parseInt(matriculeStr);
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Matricule invalide dans le token");
        }
    }

    /**
     * Vérifie que le matricule dans l'URL correspond à celui du token.
     * Utilisé pour les endpoints /adherent/{matricule}
     */
    private void verifierProprietaire(Integer matriculeDemande, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (!matriculeConnecte.equals(matriculeDemande)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé : ce matricule ne vous appartient pas");
        }
    }

    /**
     * Vérifie que le dossier {id} appartient bien à l'utilisateur connecté.
     * Utilisé pour update/delete/annuler
     */
    private void verifierProprietaireDossier(Long dossierId, Integer matriculeConnecte) {
        DossierEstivageEte dossier;
        try {
            dossier = dossierService.getDossierEstivageEteById(dossierId);
        } catch (ElementNotFoundException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier introuvable");
        }

        Integer matriculeDossier = dossier.getMatricule();
        if (!matriculeConnecte.equals(matriculeDossier)) {
            // Ne pas dire "ce dossier appartient à quelqu'un d'autre"
            // Un 404 est préférable à un 403 pour ne pas confirmer l'existence du dossier
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier introuvable");
        }
    }

    @PostMapping(value = "/{dossierId}/scan-documents", consumes = "multipart/form-data")
    public ResponseEntity<?> soumettreScanDocuments(
            @PathVariable Long dossierId,
            @RequestParam("factures") String facturesJson,
            @RequestParam("file") MultipartFile file, HttpServletRequest request) {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        verifierProprietaireDossier(dossierId, matriculeConnecte);

        try {
            DossierEstivageEte dossier = scanDocumentEstivageService.soumettreScanDocuments(dossierId, facturesJson, file);
            return ResponseEntity.ok(Map.of(
                    "message", "Documents envoyés avec succès.",
                    "statut", dossier.getDernierStatut()
            ));
        } catch (FileValidationUtil.ValidationException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Une erreur inattendue est survenue lors de l'envoi des documents."));
        }
    }

    @GetMapping("/{id}/factures-scan-list")
    public ResponseEntity<List<FactureEstivageScanDTO>> listFacturesScannees(@PathVariable Long id, HttpServletRequest request) {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        verifierProprietaireDossier(id, matriculeConnecte);
        List<FactureEstivageScanDTO> list = scanDocumentEstivageService.getFactureScanByDossier(id);
        return ResponseEntity.ok(list);
    }

    @GetMapping("/{dossierId}/scan-document")
    public ResponseEntity<Resource> telecharger(@PathVariable Long dossierId, HttpServletRequest request) throws IOException, ElementNotFoundException {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        verifierProprietaireDossier(dossierId, matriculeConnecte);

        DossierEstivageEte dossier = dossierService.getDossierEstivageEteById(dossierId);

        Path path = Paths.get(uploadDir, dossier.getScanFacturesDocument());

        Resource resource = new UrlResource(path.toUri());

        String contentType = Files.probeContentType(path);
        if (contentType == null) {
            contentType = "application/octet-stream";
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + resource.getFilename() + "\"")
                .body(resource);
    }
}