package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.model.ParametrageSubventionPc;
import ma.gov.finances.fos.backendprestation.repository.ParametrageSubventionPcRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Administration du paramétrage de la prestation.
 * À protéger comme les autres écrans back-office : ces valeurs pilotent
 * l'enveloppe budgétaire et l'ouverture du dépôt.
 */
@RestController
@RequestMapping("/api/subvention-pc/parametrage")
@RequiredArgsConstructor
public class ParametrageSubventionPcController {

    private final ParametrageSubventionPcRepository repository;

    @GetMapping
    public ResponseEntity<List<ParametrageSubventionPc>> lister(HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        return ResponseEntity.ok(repository.findAll());
    }

    @GetMapping("/{annee}")
    public ResponseEntity<ParametrageSubventionPc> parAnnee(@PathVariable Integer annee,HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        return repository.findByAnnee(annee)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<ParametrageSubventionPc> creer(@RequestBody ParametrageSubventionPc param,HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }

        return ResponseEntity.ok(repository.save(param));
    }

    @PostMapping("/modifier/{id}")
    public ResponseEntity<ParametrageSubventionPc> modifier(@PathVariable Long id,
                                                            @RequestBody ParametrageSubventionPc param,HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        param.setId(id);
        return ResponseEntity.ok(repository.save(param));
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