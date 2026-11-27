package ma.gov.finances.fos.backendprestation.controller;

import jakarta.servlet.http.HttpServletRequest;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.TemplatePrestation;
import ma.gov.finances.fos.backendprestation.service.TemplateImageService;
import ma.gov.finances.fos.backendprestation.service.TemplateService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.FileNotFoundException;
import java.util.List;

@RestController
@RequestMapping("/api/templates")
public class TemplateController {
    private final TemplateService templateService;
    private final TemplateImageService imageService;
    public TemplateController(TemplateService templateService, TemplateImageService imageService) {
        this.templateService = templateService;
        this.imageService = imageService;
    }

    @GetMapping
    public ResponseEntity<List<TemplatePrestation>> getAllTemplates(HttpServletRequest request) {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        List<TemplatePrestation> templatePrestations = templateService.getAllActiveTemplates();
        return ResponseEntity.ok(templatePrestations);
    }

    @GetMapping("/{id}")
    public ResponseEntity<TemplatePrestation> getTemplateById(@PathVariable Long id , HttpServletRequest request) throws ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }
        TemplatePrestation templatePrestation = templateService.getTemplateById(id);
        return ResponseEntity.ok(templatePrestation);
    }

    @GetMapping("/{id}/image/url")
    public ResponseEntity<String> getLogoUrl(@PathVariable Long id,HttpServletRequest request) throws FileNotFoundException, ElementNotFoundException {
        Integer matriculeConnecte = getMatriculeFromToken(request);
        if (matriculeConnecte == null || matriculeConnecte <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé - Utilisateur non authentifié");
        }

        String fileUrl = imageService.getFileUrl(id);
        return ResponseEntity.ok(fileUrl);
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
