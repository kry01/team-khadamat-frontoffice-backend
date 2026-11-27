package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.ChoixEstivageEte;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import ma.gov.finances.fos.backendprestation.service.ChoixEstivageEteService;
import ma.gov.finances.fos.backendprestation.service.DossierEstivageEteService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/choix-estivage-ete")
public class ChoixEstivageEteController {

    private static final Logger logger = LoggerFactory.getLogger(ChoixEstivageEteController.class);

    private final ChoixEstivageEteService choixEstivageEteService;
    private final DossierEstivageEteService dossierEstivageEteService;

    public ChoixEstivageEteController(ChoixEstivageEteService choixEstivageEteService, DossierEstivageEteService dossierEstivageEteService) {
        this.choixEstivageEteService = choixEstivageEteService;
        this.dossierEstivageEteService = dossierEstivageEteService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<ChoixEstivageEte> getChoixEstivageEteById(@PathVariable Long id, HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        ChoixEstivageEte choixEstivageEte = choixEstivageEteService.getChoixEstivageEteById(id);
        Integer matriculeTrouve = choixEstivageEte.getDossier().getMatricule();
        if (!matriculeConnecte.equals(matriculeTrouve)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        try {
            return ResponseEntity.ok(choixEstivageEte);
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping
    public ResponseEntity<ChoixEstivageEte> createChoixEstivageEte(@RequestBody ChoixEstivageEte choixEstivageEte, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        Integer matriculeTrouve = choixEstivageEte.getDossier().getMatricule();
        if (!matriculeConnecte.equals(matriculeTrouve)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        if(!choixEstivageEte.getStatut().equals("EN_ATTENTE")){
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Statut non autorisé");
        }
        return ResponseEntity.ok(choixEstivageEteService.saveChoixEstivageEte(choixEstivageEte));
    }


    @GetMapping("/dossier/{dossierId}")
    public ResponseEntity<List<ChoixEstivageEte>> getChoixByDossierId(@PathVariable Long dossierId, HttpServletRequest request) {
        List<ChoixEstivageEte> choixEstivageEte = choixEstivageEteService.getChoixByDossierId(dossierId);

        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (!matriculeConnecte.equals(choixEstivageEte.get(0).getDossier().getMatricule())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        return ResponseEntity.ok(choixEstivageEte);
    }

    @PostMapping("/list")
    @Transactional
    public ResponseEntity<?> createChoixList(@RequestBody List<ChoixEstivageEte> choixList, HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        try {
            logger.info("Reception d'une liste de {} choix", choixList.size());

            if (choixList == null || choixList.isEmpty()) {
                return ResponseEntity.badRequest().body("La liste des choix est vide");
            }

            // Vérifier que tous les choix ont le même dossier
            Long dossierId = null;
            for (ChoixEstivageEte choix : choixList) {
                if (choix.getDossier() == null || choix.getDossier().getId() == null) {
                    return ResponseEntity.badRequest().body("Dossier manquant");
                }
                DossierEstivageEte dossier = dossierEstivageEteService.getDossierEstivageEteById(choix.getDossier().getId());

                // Vérification matricule TOUJOURS, pas dans un else if
                if (!matriculeConnecte.equals(dossier.getMatricule())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
                }
                if (choix.getStatut()==null||choix.getStatut().isEmpty()) {
                    choix.setStatut("EN_ATTENTE");
                }
                if (!choix.getStatut().equals("EN_ATTENTE")) {
                    return ResponseEntity.badRequest().body("Statut non autorisé");
                }
                if (dossierId == null) {
                    dossierId = choix.getDossier().getId();
                } else if (!dossierId.equals(choix.getDossier().getId())) {
                    return ResponseEntity.badRequest().body("Tous les choix doivent appartenir au même dossier");
                }
            }
            // Appeler le service
            choixEstivageEteService.createChoixList(choixList, dossierId);
            // Réponse de succès
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("message", choixList.size() + " choix enregistrés avec succès");
            response.put("dossierId", dossierId);
            response.put("count", choixList.size());

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            logger.error("Erreur lors de l'enregistrement des choix", e);

            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("success", false);
            errorResponse.put("message", e.getMessage());
            errorResponse.put("error", e.getClass().getSimpleName());

            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse);

        } catch (Exception e) {
            logger.error("Erreur inattendue lors de l'enregistrement des choix", e);

            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("success", false);
            errorResponse.put("message", "Erreur interne du serveur");
            errorResponse.put("error", e.getClass().getSimpleName());

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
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