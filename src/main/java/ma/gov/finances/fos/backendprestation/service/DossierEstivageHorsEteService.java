package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageHorsEte;

import java.util.List;

public interface DossierEstivageHorsEteService {
    DossierEstivageHorsEte getDossierEstivageHorsEteById(Long id) throws ElementNotFoundException;
    DossierEstivageHorsEte getDossierEstivageHorsEteByNumeroDossier(String numero);
    List<DossierEstivageHorsEte> getDossiersEstivageHorsEteByMatricule(Integer matricule);
    DossierEstivageHorsEte createDossierEstivageHorsEte(DossierEstivageHorsEte dossierEstivageHorsEte) throws ElementNotFoundException, CantProceedException;
}
