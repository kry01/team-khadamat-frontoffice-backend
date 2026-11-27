package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.Facture;
import ma.gov.finances.fos.backendprestation.service.FactureService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/factures")
public class FactureController {
    private final FactureService factureService;

    public FactureController(FactureService factureService) {
        this.factureService = factureService;
    }

    @GetMapping
    public ResponseEntity<List<Facture>> getAllFactures( HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<Facture> factures = factureService.getAllFactures();
        return ResponseEntity.status(HttpStatus.OK).body(factures);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Facture> getFactureById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        Facture facture = factureService.getFactureById(id);
        return ResponseEntity.status(HttpStatus.OK).body(facture);
    }

    @GetMapping("/code/{code}")
    public ResponseEntity<Facture> getFactureByNumero(@PathVariable String code, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        Facture facture = factureService.getFactureByCode(code);
        return ResponseEntity.status(HttpStatus.OK).body(facture);
    }
    @GetMapping("/disponibles")
    public ResponseEntity<List<Facture>> getCentresDisponibles(HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<Facture> centres = factureService.getFacturesDisponibles();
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
