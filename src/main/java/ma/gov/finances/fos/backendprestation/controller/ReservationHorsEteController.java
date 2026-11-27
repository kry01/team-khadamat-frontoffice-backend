package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.dto.ReservationHorsEteRequestDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageHorsEte;
import ma.gov.finances.fos.backendprestation.model.ReservationHorsEte;
import ma.gov.finances.fos.backendprestation.service.DossierEstivageHorsEteService;
import ma.gov.finances.fos.backendprestation.service.ReservationHorsEteService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.List;

@RestController
@RequestMapping("/api/reservations-hors-ete")
public class ReservationHorsEteController {

    private final ReservationHorsEteService service;
    private final DossierEstivageHorsEteService dossierEstivageHorsEteService;

    public ReservationHorsEteController(ReservationHorsEteService service, DossierEstivageHorsEteService dossierEstivageHorsEteService) {
        this.service = service;
        this.dossierEstivageHorsEteService = dossierEstivageHorsEteService;
    }

    // Vérifier la disponibilité
    @GetMapping("/disponibilite")
    public ResponseEntity<Boolean> checkDisponibilite(
            @RequestParam Long appartementId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date dateEntree,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date dateDepart, HttpServletRequest request) {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        if(matriculeConnecte==null || matriculeConnecte<=0){
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        boolean disponible = service.checkDisponibilite(appartementId, dateEntree, dateDepart);
        return ResponseEntity.ok(disponible);
    }

    // Créer une réservation
    @PostMapping
    public ResponseEntity<?> createReservation(@RequestBody ReservationHorsEteRequestDTO requestDTO, HttpServletRequest request) {
        try {
            DossierEstivageHorsEte dossierEstivageHorsEte=dossierEstivageHorsEteService.getDossierEstivageHorsEteById(requestDTO.getDossierId());
            Integer matriculeConnecte = getMatriculeFromToken(request);
            if (!matriculeConnecte.equals(dossierEstivageHorsEte.getMatricule())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Accès refusé");
            }
            ReservationHorsEte reservation = service.createReservation(requestDTO);
            return ResponseEntity.status(HttpStatus.CREATED).body(reservation);
        } catch (ElementNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (CantProceedException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Erreur lors de la création de la réservation: " + e.getMessage());
        }
    }


    // Récupérer une réservation par ID
    @GetMapping("/{id}")
    public ResponseEntity<?> getReservationById(@PathVariable Long id, HttpServletRequest request) {
        try {
            ReservationHorsEte reservation = service.getReservationById(id);
            DossierEstivageHorsEte dossierEstivageHorsEte=dossierEstivageHorsEteService.getDossierEstivageHorsEteById(reservation.getDossierId());
            Integer matriculeConnecte = getMatriculeFromToken(request);
            if (!matriculeConnecte.equals(dossierEstivageHorsEte.getMatricule())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Accès refusé");
            }
            return ResponseEntity.ok(reservation);
        } catch (ElementNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    // Récupérer les réservations d'un dossier
    @GetMapping("/dossier/{dossierId}")
    public ResponseEntity<?> getReservationsByDossier(@PathVariable Long dossierId, HttpServletRequest request) {
        try {
            List<ReservationHorsEte> reservations = service.getReservationsByDossier(dossierId);
            DossierEstivageHorsEte dossierEstivageHorsEte=dossierEstivageHorsEteService.getDossierEstivageHorsEteById(dossierId);
            Integer matriculeConnecte = getMatriculeFromToken(request);
            if (!matriculeConnecte.equals(dossierEstivageHorsEte.getMatricule())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Accès refusé");
            }
        return ResponseEntity.ok(reservations);
            }
    catch (ElementNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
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
}
