package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.dto.CoordonneesDTO;
import ma.gov.finances.fos.backendprestation.dto.DemandeSubventionPcCreeeDTO;
import ma.gov.finances.fos.backendprestation.dto.EligibiliteSubventionPcDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.DemandeSubventionPc;
import ma.gov.finances.fos.backendprestation.model.ParametrageSubventionPc;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface SubventionPcService {

    /** Paramétrage de l'exercice en cours (montant, plafonds, période, âges). */
    ParametrageSubventionPc parametrageCourant() throws CantProceedException;

    /** Contrôles d'éligibilité de l'annexe 1, plus les données du parcours. */
    EligibiliteSubventionPcDTO verifierEligibilite(Integer matricule)
            throws CantProceedException, ElementNotFoundException;
    DemandeSubventionPc getDemandeById(Long id) throws ElementNotFoundException;

    /** Dépôt de la demande avec ses deux pièces justificatives. */
    DemandeSubventionPcCreeeDTO creerDemande(Integer matricule,
                                             Long enfantId,
                                             String codeMassar,
                                             CoordonneesDTO coordonnees,
                                             MultipartFile facture
           // ,MultipartFile attestationScolarite
    )
            throws CantProceedException, ElementNotFoundException;

    /** Nouveau scan après un rejet "Rejeté pour nouveau scan". */
    void rescanner(Long demandeId, MultipartFile facture
           // , MultipartFile attestationScolarite
    )
            throws CantProceedException, ElementNotFoundException;

    List<DemandeSubventionPc> listerParMatricule(Integer matricule);

    DemandeSubventionPc consulter(Long demandeId) throws ElementNotFoundException;
}