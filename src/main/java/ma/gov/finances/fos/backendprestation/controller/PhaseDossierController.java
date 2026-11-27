package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.model.PhaseDossier;
import ma.gov.finances.fos.backendprestation.service.PhaseDossierService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/phases")
public class PhaseDossierController {
    private final PhaseDossierService phaseDossierService;

    public PhaseDossierController(PhaseDossierService phaseDossierService) {
        this.phaseDossierService = phaseDossierService;
    }

    @GetMapping
    public ResponseEntity<List<PhaseDossier>> getPhases(HttpServletRequest request){
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }

        List<PhaseDossier> phaseDossiers=phaseDossierService.getAllPhases();
        return ResponseEntity.ok(phaseDossiers);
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
