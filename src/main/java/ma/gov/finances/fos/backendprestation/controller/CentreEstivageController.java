package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.model.CentreEstivage;
import ma.gov.finances.fos.backendprestation.service.CentreEstivageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/centre-estivages")
public class CentreEstivageController {
    private final CentreEstivageService centreEstivageService;

    public CentreEstivageController(CentreEstivageService centreEstivageService) {
        this.centreEstivageService = centreEstivageService;
    }

    @GetMapping
    public ResponseEntity<List<CentreEstivage>> getAllCentresEstivage(HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<CentreEstivage> centreEstivages = centreEstivageService.getAllCentreEstivages();
        return ResponseEntity.ok(centreEstivages);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CentreEstivage> getCentreEstivage(@PathVariable Long id, HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        CentreEstivage centreEstivage = centreEstivageService.getCentreEstivage(id);
        return ResponseEntity.ok(centreEstivage);
    }

    @GetMapping("/disponibles")
    public ResponseEntity<List<CentreEstivage>> getCentresDisponibles(HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<CentreEstivage> centres = centreEstivageService.getCentresDisponibles();
        return ResponseEntity.ok(centres);
    }

    @GetMapping("/disponibles/centres")
    public ResponseEntity<List<CentreEstivage>> getCentresdEstivageDisponibles(HttpServletRequest request)   {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<CentreEstivage> centres = centreEstivageService.getCentresDisponiblesCentres();
        return ResponseEntity.ok(centres);
    }

    @GetMapping("/ville/{ville}")
    public ResponseEntity<List<CentreEstivage>> getByVille(@PathVariable String ville, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<CentreEstivage> centres = centreEstivageService.getByVille(ville);
        return ResponseEntity.ok(centres);
    }

    @GetMapping("/region/{region}")
    public ResponseEntity<List<CentreEstivage>> getByRegion(@PathVariable String region, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<CentreEstivage> centres = centreEstivageService.getByRegion(region);
        return ResponseEntity.ok(centres);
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

