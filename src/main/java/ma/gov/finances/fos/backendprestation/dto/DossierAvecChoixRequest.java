package ma.gov.finances.fos.backendprestation.dto;

import lombok.Data;
import ma.gov.finances.fos.backendprestation.model.ChoixEstivageEte;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;

import java.util.List;

@Data
public class DossierAvecChoixRequest {
    private DossierEstivageEte dossier;
    private List<ChoixEstivageEte> choix;
}
