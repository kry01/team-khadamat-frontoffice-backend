package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.dto.ReservationDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import ma.gov.finances.fos.backendprestation.service.DossierEstivageEteService;
import ma.gov.finances.fos.backendprestation.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final DossierEstivageEteService dossierService;

    @GetMapping("/{id}")
    public ResponseEntity<ReservationDTO> getReservationById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        ReservationDTO reservation = reservationService.getReservationById(id);
        DossierEstivageEte dossier = dossierService.getDossierEstivageEteById(reservation.getDossierId());
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (!matriculeConnecte.equals(dossier.getMatricule())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        return ResponseEntity.ok(reservation);
    }

    @PostMapping
    public ResponseEntity<ReservationDTO> createReservation(@RequestBody ReservationDTO reservationDTO, HttpServletRequest request) throws CantProceedException, ElementNotFoundException {
        DossierEstivageEte dossier = dossierService.getDossierEstivageEteById(reservationDTO.getDossierId());
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (!matriculeConnecte.equals(dossier.getMatricule())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        ReservationDTO createdReservation = reservationService.createReservation(reservationDTO);
        return new ResponseEntity<>(createdReservation, HttpStatus.CREATED);
    }

    @GetMapping("/dossier/{dossierId}")
    public ResponseEntity<List<ReservationDTO>> getReservationsByDossier(@PathVariable Long dossierId, HttpServletRequest request) throws CantProceedException, ElementNotFoundException {
        DossierEstivageEte dossier = dossierService.getDossierEstivageEteById(dossierId);
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (!matriculeConnecte.equals(dossier.getMatricule())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        List<ReservationDTO> reservations = reservationService.getReservationsByDossier(dossierId);
        return ResponseEntity.ok(reservations);
    }


    @GetMapping("/centre/{centreId}/periode/{periodeId}")
    public ResponseEntity<List<ReservationDTO>> getReservationsByCentreAndPeriode(
            @PathVariable Long centreId,
            @PathVariable Long periodeId, HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<ReservationDTO> reservations = reservationService.getReservationsByCentreAndPeriode(centreId, periodeId);
        return ResponseEntity.ok(reservations);
    }

    @GetMapping("/disponibilite")
    public ResponseEntity<Boolean> checkDisponibilite(
            @RequestParam Long appartementId,
            @RequestParam Long periodeId, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        boolean disponible = reservationService.isAppartementDisponible(appartementId, periodeId);
        return ResponseEntity.ok(disponible);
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