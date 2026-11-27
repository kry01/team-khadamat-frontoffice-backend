package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.dto.FactureEstivageScanDTO;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ScanDocumentEstivageService {
    @Transactional
    DossierEstivageEte soumettreScanDocuments(Long dossierId, String facturesJson, MultipartFile file);

    List<FactureEstivageScanDTO> getFactureScanByDossier(Long dossierId);
}
