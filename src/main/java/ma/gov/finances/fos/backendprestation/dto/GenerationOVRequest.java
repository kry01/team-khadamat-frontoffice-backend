package ma.gov.finances.fos.backendprestation.dto;

import lombok.Data;
import java.util.List;

@Data
public class GenerationOVRequest {
    private String prestation;
    private String annee;
    private List<Long> idsDossiers;
    private String typeOV; // "MASSE" ou "INDIVIDUEL"
    private String dateUNL; // Format: "yyMMdd" (ex: "260228")
    private String typeRemboursement;

}

