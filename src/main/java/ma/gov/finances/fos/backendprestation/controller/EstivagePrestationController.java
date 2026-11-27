package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.model.EstivagePrestation;
import ma.gov.finances.fos.backendprestation.service.EstivagePrestationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/estivage-prestations")
public class EstivagePrestationController {
    private final EstivagePrestationService estivagePrestationService;

    public EstivagePrestationController(EstivagePrestationService estivagePrestationService) {
        this.estivagePrestationService = estivagePrestationService;
    }


    @GetMapping
    public ResponseEntity<List<EstivagePrestation>> getAllEstivagePrestation( HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<EstivagePrestation> centreEstivages=estivagePrestationService.getAllEstivagePrestations();
        return ResponseEntity.ok(centreEstivages);
    }
    @GetMapping("/{id}")
    public ResponseEntity<EstivagePrestation> getEstivagePrestation(@PathVariable Long id, HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        EstivagePrestation centreEstivage=estivagePrestationService.getEstivagePrestation(id);
        return ResponseEntity.ok(centreEstivage);
    }
    @GetMapping("/template/{id}")
    public ResponseEntity<EstivagePrestation> getEstivagePrestationByTemplate(@PathVariable Long id, HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        EstivagePrestation centreEstivage=estivagePrestationService.getEstivagePrestationByTemplate(id);
        return ResponseEntity.ok(centreEstivage);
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

