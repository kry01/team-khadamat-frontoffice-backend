package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.dto.CoordonneesDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DemandeSubventionPc;
import ma.gov.finances.fos.backendprestation.service.SubventionPcService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Prestation "Subvention achat PC/Tablette 2026" — parcours front-office.
 * Vérifier que le préfixe correspond à celui des autres contrôleurs du projet
 * (context-path ou /api selon la configuration de apiClient côté portail).
 */
@RestController
@RequestMapping("/api/subvention-pc")
@RequiredArgsConstructor
public class SubventionPcController {

    @Value("${file.upload-dir}")
    private String uploadDir;

    private final SubventionPcService subventionPcService;

    /**
     * Étape 0 : contrôles d'éligibilité et données du parcours.
     */
    @GetMapping("/eligibilite/{matricule}")
    public ResponseEntity<?> eligibilite(@PathVariable Integer matricule, HttpServletRequest request)
            throws CantProceedException, ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }

        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(matricule)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }
        return ResponseEntity.ok(subventionPcService.verifierEligibilite(matricule));
    }

    /**
     * Étape 7 : création de la demande avec les deux pièces scannées.
     */
    @PostMapping(value = "/demandes", consumes = "multipart/form-data")
    public ResponseEntity<?> creer(
            @RequestParam Integer matricule,
            @RequestParam Long enfantId,
            @RequestParam String codeMassar,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String telephone,
            @RequestParam(required = false) String adresse,
            @RequestPart("facture") MultipartFile facture,
            //@RequestPart("attestationScolarite") MultipartFile attestationScolarite
            HttpServletRequest request)
            throws CantProceedException, ElementNotFoundException {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }

        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(matricule)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }
        CoordonneesDTO coordonnees = new CoordonneesDTO(email, telephone, adresse);

        return ResponseEntity.ok(subventionPcService.creerDemande(
                matricule, enfantId, codeMassar, coordonnees, facture
                //, attestationScolarite
        ));
    }

    /**
     * Étape 8 : nouveau scan après un rejet pour problème de document.
     */
    @PostMapping(value = "/demandes/{id}/documents", consumes = "multipart/form-data")
    public ResponseEntity<?> rescanner(
            @PathVariable Long id,
            @RequestPart(value = "facture", required = false) MultipartFile facture,
            //@RequestPart(value = "attestationScolarite", required = false) MultipartFile attestation,
            HttpServletRequest request)
            throws CantProceedException, ElementNotFoundException {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }

        DemandeSubventionPc demandeSubventionPc = subventionPcService.getDemandeById(id);
        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(demandeSubventionPc.getMatricule())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }
        subventionPcService.rescanner(id, facture
                //, attestation
        );
        return ResponseEntity.noContent().build();
    }

    /**
     * Étape 9 : suivi des demandes de l'adhérent.
     */
    @GetMapping("/demandes/adherent/{matricule}")
    public ResponseEntity<?> mesDemandes(@PathVariable Integer matricule, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }

        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(matricule)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }

        return ResponseEntity.ok(subventionPcService.listerParMatricule(matricule));
    }

    @GetMapping("/demandes/{id}")
    public ResponseEntity<?> detail(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }
        DemandeSubventionPc demandeSubventionPc = subventionPcService.getDemandeById(id);


        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(demandeSubventionPc.getMatricule())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }
        return ResponseEntity.ok(demandeSubventionPc);
    }

    @GetMapping("/demandes/{id}/document/{type}")
    public ResponseEntity<?> document(
            @PathVariable Long id,
            @PathVariable String type,
            HttpServletRequest request)
            throws ElementNotFoundException, MalformedURLException {

        DemandeSubventionPc demande = subventionPcService.getDemandeById(id);
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }

        //  Vérifier que le matricule du payload correspond au token
        if (!matriculeConnecte.equals(demande.getMatricule())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }
        /*
         * On détermine explicitement le fichier demandé.
         * Tout autre type est refusé.
         */
        String nomFichier;

        if ("facture".equalsIgnoreCase(type)) {

            nomFichier = demande.getScanFacture();

        }
        //else if ("attestation".equalsIgnoreCase(type)) {
//
//            nomFichier = demande.getScanAttestationScolarite();
//
//        }
        else {

            return ResponseEntity.badRequest().build();
        }

        /*
         * Aucun fichier enregistré dans la demande.
         */
        if (nomFichier == null || nomFichier.isBlank()) {
            return ResponseEntity.notFound().build();
        }

        /*
         * Construction du chemin physique du fichier.
         *
         * Exemple :
         */
        Path chemin = Paths.get(
                uploadDir,
                "subvention-pc",
                String.valueOf(demande.getMatricule()),
                nomFichier
        ).normalize();

        /*
         * Vérification que le fichier existe.
         */
        if (!Files.exists(chemin) || !Files.isReadable(chemin)) {

            System.out.println(
                    "Fichier Subvention PC introuvable : "
                            + chemin.toAbsolutePath()
            );

            return ResponseEntity.notFound().build();
        }

        /*
         * Création de la Resource Spring.
         */
        Resource resource = new UrlResource(chemin.toUri());

        if (!resource.exists() || !resource.isReadable()) {

            System.out.println(
                    "Resource Subvention PC illisible : "
                            + chemin.toAbsolutePath()
            );

            return ResponseEntity.notFound().build();
        }

        /*
         * Détermination du Content-Type.
         */
        String contentType = null;

        try {
            contentType = Files.probeContentType(chemin);
        } catch (Exception ignored) {
        }

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;

        if (contentType != null && !contentType.isBlank()) {
            try {
                mediaType = MediaType.parseMediaType(contentType);
            } catch (Exception ignored) {
                mediaType = MediaType.APPLICATION_OCTET_STREAM;
            }
        }

        /*
         * Retour du fichier au navigateur.
         *
         * inline = affichage dans le navigateur lorsque possible
         * (PDF, image, etc.).
         */
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + nomFichier + "\""
                )
                .body(resource);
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
}