package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.Adherent;
import ma.gov.finances.fos.backendprestation.service.AdherentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/adherents")
public class AdherentController {
    private final AdherentService adherentService;
    public AdherentController(AdherentService adherentService) {
        this.adherentService = adherentService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Adherent> getAdherentById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        // Si les matricules sont différents → tentative de fraude, on rejette
        Adherent adherent = adherentService.getAdherentById(id);

        if (!matriculeConnecte.equals(adherent.getMatricule())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }

        return ResponseEntity.ok().body(adherent);
    }

    @GetMapping("/ppr/{ppr}")
    public ResponseEntity<Adherent> getAdherentByPpr(@PathVariable Integer ppr, HttpServletRequest request) {

        Integer matriculeConnecte = getMatriculeFromToken(request);
        // Si les matricules sont différents → tentative de fraude, on rejette
        if (!matriculeConnecte.equals(ppr)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        Adherent adherent = adherentService.getAdherentByNumPpr(ppr);
        return ResponseEntity.ok().body(adherent);
    }

    @GetMapping("/email/{email}")
    public ResponseEntity<Adherent> getAdherentByEmail(@PathVariable String email, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        // Si les matricules sont différents → tentative de fraude, on rejette
        Adherent adherent = adherentService.getAdherentByEmail(email);
        if (!matriculeConnecte.equals(adherent.getMatricule())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        return ResponseEntity.ok().body(adherent);
    }

    @GetMapping("/impayes/{matricule}")
    public ResponseEntity<Boolean> verifierImpayes(@PathVariable Integer matricule, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        // Si les matricules sont différents → tentative de fraude, on rejette

        if (!matriculeConnecte.equals(matricule)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé");
        }
        Boolean aDesImpayes = adherentService.adherentAvecImpayes(matricule);
        return ResponseEntity.ok(aDesImpayes);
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
