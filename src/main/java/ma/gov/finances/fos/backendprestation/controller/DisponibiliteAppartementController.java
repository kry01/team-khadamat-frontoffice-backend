package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DisponibiliteAppartement;
import ma.gov.finances.fos.backendprestation.service.DisponibiliteAppartementService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/disponibilite-appartements")
public class DisponibiliteAppartementController {
    private final DisponibiliteAppartementService disponibiliteAppartementService;

    public DisponibiliteAppartementController(DisponibiliteAppartementService disponibiliteAppartementService) {
        this.disponibiliteAppartementService = disponibiliteAppartementService;
    }

    @GetMapping
    public ResponseEntity<List<DisponibiliteAppartement>> getAllDisponibiliteAppartements(HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<DisponibiliteAppartement> disponibiliteAppartements=disponibiliteAppartementService.getAllDisponibiliteAppartements();
        return ResponseEntity.ok(disponibiliteAppartements);
    }
    @GetMapping("/{id}")
    public ResponseEntity<DisponibiliteAppartement> getDisponibiliteAppartementById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        DisponibiliteAppartement disponibiliteAppartement=disponibiliteAppartementService.getDisponibiliteAppartementById(id);
        return ResponseEntity.ok(disponibiliteAppartement);
    }

    @GetMapping("/centre/{centreId}")
    public ResponseEntity<List<DisponibiliteAppartement>> getByCentreEstivage(@PathVariable Long centreId, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<DisponibiliteAppartement> disponibilites = disponibiliteAppartementService.getByCentreEstivage(centreId);
        return ResponseEntity.ok(disponibilites);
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
