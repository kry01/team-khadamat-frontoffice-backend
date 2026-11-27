package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import ma.gov.finances.fos.backendprestation.dto.ReservationHorsEteRequestDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.CentreEstivage;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageHorsEte;
import ma.gov.finances.fos.backendprestation.model.ReservationHorsEte;
import ma.gov.finances.fos.backendprestation.service.CentreEstivageService;
import ma.gov.finances.fos.backendprestation.service.DossierEstivageHorsEteService;
import ma.gov.finances.fos.backendprestation.service.ReservationHorsEteService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dossiers-estivage-hors-ete")
@Slf4j

public class DossierEstivageHorsEteController {
    private final DossierEstivageHorsEteService service;
    private final ReservationHorsEteService reservationHorsEteService;
    private final CentreEstivageService centreService;

    public DossierEstivageHorsEteController(DossierEstivageHorsEteService service, ReservationHorsEteService reservationHorsEteService, CentreEstivageService centreService) {
        this.service = service;
        this.reservationHorsEteService = reservationHorsEteService;
        this.centreService = centreService;
    }

    @GetMapping("/adherent/{matricule}")
    public ResponseEntity<List<DossierEstivageHorsEte>> getDossierEstivageHorsEtesByAdherent(
            @PathVariable Integer matricule,
            HttpServletRequest request) {

        verifierProprietaire(matricule, request);
        return ResponseEntity.ok(service.getDossiersEstivageHorsEteByMatricule(matricule));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DossierEstivageHorsEte> getDossierEstivageHorsEteById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        verifierProprietaireDossier(id, matriculeConnecte);

        DossierEstivageHorsEte dossier = service.getDossierEstivageHorsEteById(id);
        return ResponseEntity.status(HttpStatus.OK).body(dossier);
    }

    @PostMapping("/dossier-complet-avec-reservation")
    @Transactional
    public ResponseEntity<?> createDossierCompletAvecReservation(
            @RequestBody DossierEstivageHorsEte dossierRequest,
            HttpServletRequest request) {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("Session expirée, veuillez vous reconnecter");
        }
        if (!matriculeConnecte.equals(dossierRequest.getMatricule())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accès non autorisé");
        }

        try {
            // 1. Créer le dossier (service existant)
            DossierEstivageHorsEte savedDossier = service.createDossierEstivageHorsEte(dossierRequest);
            CentreEstivage centreEstivage=centreService.getCentreEstivage(dossierRequest.getCentreId());
            // 2. Construire la requête de réservation à partir du dossier sauvegardé
            ReservationHorsEteRequestDTO reservationRequest = new ReservationHorsEteRequestDTO();
            reservationRequest.setDossierId(savedDossier.getId());
            reservationRequest.setAppartementId(dossierRequest.getAppartementId());
            reservationRequest.setDateEntree(dossierRequest.getDateEntree());
            reservationRequest.setDateDepart(dossierRequest.getDateDepart());
            reservationRequest.setNbPlaces(dossierRequest.getNbPersonnes());
            reservationRequest.setServiceNettoyage(dossierRequest.getServiceNettoyage());
            reservationRequest.setMontantServiceNettoyage(dossierRequest.getServiceNettoyage()?centreEstivage.getMontantNettoyage():0.0);
            reservationRequest.setMontantTotal(dossierRequest.getMontantTotal());
            reservationRequest.setStatut("EN_COURS");
            reservationRequest.setDateReservation(new Date());

            // 3. Créer la réservation (service existant, réutilisé tel quel)
            ReservationHorsEte savedReservation = reservationHorsEteService.createReservation(reservationRequest);

            Map<String, Object> result = new HashMap<>();
            result.put("dossier", savedDossier);
            result.put("reservation", savedReservation);
            return ResponseEntity.ok(result);

        } catch (ElementNotFoundException e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (CantProceedException e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (Exception e) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            log.error("Problème dans la création", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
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
        DossierEstivageHorsEte dossier;
        try {
            dossier = service.getDossierEstivageHorsEteById(dossierId);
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
}
