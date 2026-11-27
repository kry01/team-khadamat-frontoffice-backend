package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.Periode;
import ma.gov.finances.fos.backendprestation.service.PeriodeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/periodes")
public class PeriodeController {
    private final PeriodeService periodeService;

    public PeriodeController(PeriodeService periodeService) {
        this.periodeService = periodeService;
    }

    @GetMapping("/ete/{annee}/typeLogement/{typeLogement}")
    public ResponseEntity<List<Periode>> getAllPeriodes(@PathVariable String typeLogement, @PathVariable Integer annee, HttpServletRequest request)  {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<Periode> periodes=periodeService.getAllPeriodesByTypeLogement(typeLogement,annee);
        return ResponseEntity.ok(periodes);
    }
    @GetMapping("/{id}")
    public ResponseEntity<Periode> getPeriodeById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        Periode periode=periodeService.getPeriodeById(id);
        return ResponseEntity.ok(periode);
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
