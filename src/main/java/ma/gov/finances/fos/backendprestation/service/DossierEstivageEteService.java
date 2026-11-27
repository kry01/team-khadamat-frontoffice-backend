package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import java.util.List;
import java.util.Map;

public interface DossierEstivageEteService {
    List<DossierEstivageEte> getAllDossierEstivageEtes();
    DossierEstivageEte getDossierEstivageEteById(Long id) throws ElementNotFoundException;
    DossierEstivageEte updateDossierEstivageEte(Long id, DossierEstivageEte dossier) throws ElementNotFoundException;
    DossierEstivageEte saveDossierEstivageEte(DossierEstivageEte dossier) throws ElementNotFoundException, CantProceedException;

    void deleteDossierEstivageEteById(Long id);

    List<DossierEstivageEte> getDossierEstivageEtesByAdherent(Integer matricule);

    Map<String, Object> calculerStatsBenefices(Integer matricule);

    DossierEstivageEte refuserDossierById(Long id,String motif) throws ElementNotFoundException;

    DossierEstivageEte annulerDossierPourAdherentById(Long id, String motif) throws ElementNotFoundException, CantProceedException;

    DossierEstivageEte viserDossier(Long id) throws ElementNotFoundException;
    DossierEstivageEte getDossierByNumeroDossier(String numero);
}
