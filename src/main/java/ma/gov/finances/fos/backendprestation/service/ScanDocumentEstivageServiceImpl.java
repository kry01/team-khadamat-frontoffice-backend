package ma.gov.finances.fos.backendprestation.service;


import com.fasterxml.jackson.databind.ObjectMapper;

import ma.gov.finances.fos.backendprestation.dto.FactureEstivageScanDTO;
import ma.gov.finances.fos.backendprestation.model.Devise;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import ma.gov.finances.fos.backendprestation.model.FactureEstivageScan;
import ma.gov.finances.fos.backendprestation.model.HistoriqueDossierEstivageEte;
import ma.gov.finances.fos.backendprestation.repository.DeviseRepository;
import ma.gov.finances.fos.backendprestation.repository.DossierEstivageEteRepository;
import ma.gov.finances.fos.backendprestation.repository.FactureEstivageScanRepository;
import ma.gov.finances.fos.backendprestation.repository.HistoriqueDossierEstivageEteRepository;
import ma.gov.finances.fos.backendprestation.util.FileValidationUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ScanDocumentEstivageServiceImpl implements ScanDocumentEstivageService {

    // Adapter selon les valeurs réelles de votre enum/constantes de statut dossier
    private static final List<String> STATUTS_ELIGIBLES_PHASE5 = List.of("SELECTIONNE", "REJET_POUR_RESCAN");
    private static final String STATUT_CIBLE = "DOCS_ENVOYES";
    private static final double PLAFOND_MONTANT_NUITEE = 500.0;
    private static final int PLAFOND_JOURS_TOTAL = 7;
    private static final double PLAFOND_MONTANT_TOTAL_REMBOURSE = 3500.0;

    @Value("${upload.scan-documents.path}")
    private String uploadDir;
    private final DossierEstivageEteRepository dossierRepository;
    private final FactureEstivageScanRepository factureScanRepository;
    private final HistoriqueDossierEstivageEteRepository historiqueDossierEstivageRepository;
    private final DeviseRepository deviseRepository;
    private final ObjectMapper objectMapper;

    public ScanDocumentEstivageServiceImpl(DossierEstivageEteRepository dossierRepository, FactureEstivageScanRepository factureScanRepository, HistoriqueDossierEstivageEteRepository historiqueDossierEstivageRepository, DeviseRepository deviseRepository, ObjectMapper objectMapper) {
        this.dossierRepository = dossierRepository;
        this.factureScanRepository = factureScanRepository;
        this.historiqueDossierEstivageRepository = historiqueDossierEstivageRepository;
        this.deviseRepository = deviseRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    @Override
    public DossierEstivageEte soumettreScanDocuments(Long dossierId, String facturesJson, MultipartFile file) {
        DossierEstivageEte dossier = dossierRepository.findById(dossierId)
                .orElseThrow(() -> new IllegalArgumentException("Dossier introuvable."));

        if (!STATUTS_ELIGIBLES_PHASE5.contains(dossier.getDernierStatut())) {
            throw new IllegalStateException("Ce dossier n'est pas éligible à l'envoi de scan des factures pour le moment.");
        }

        List<FactureEstivageScanDTO> factures = parserFactures(facturesJson);
        if (factures.isEmpty()) {
            throw new IllegalArgumentException("Veuillez déclarer au moins une facture.");
        }
        for (FactureEstivageScanDTO f : factures) {
            if (!f.estValide()) {
                throw new IllegalArgumentException("Une ou plusieurs factures contiennent des informations invalides.");
            }
        }

        // Validation stricte du fichier (extension, MIME, signature binaire)
        FileValidationUtil.validerFichierFactures(file);

        // Le montant/nuitée n'est plus saisi : il est déduit du montant total déclaré et des
        // dates de séjour (voir FactureEstivageScanDTO#getMontantParNuitee). Le tri et les
        // plafonds ci-dessous (exprimés en MAD) s'appliquent sur ce montant/nuitée calculé,
        // converti en MAD via le taux de change enregistré en base pour chaque devise
        // (voir Devise#getTauxChange() et convertirEnMAD ci-dessous).
        List<FactureEstivageScanDTO> facturesTrieesParMontant = new java.util.ArrayList<>(factures);
        facturesTrieesParMontant.sort(
                java.util.Comparator.comparingDouble(
                        (FactureEstivageScanDTO f) -> convertirEnMAD(f.getMontantParNuitee(), f.getDevise())
                ).reversed()
        );

        int joursRestants = PLAFOND_JOURS_TOTAL;
        double montantTotalRembourse = 0.0;

// IdentityHashMap : on garde le résultat par instance de facture, indépendamment de l'ordre
        java.util.Map<FactureEstivageScanDTO, Double> montantRembourseParFacture = new java.util.IdentityHashMap<>();
        java.util.Map<FactureEstivageScanDTO, Long> joursRembourseParFacture = new java.util.IdentityHashMap<>();

        for (FactureEstivageScanDTO f : facturesTrieesParMontant) {
            long nbNuits = java.time.temporal.ChronoUnit.DAYS.between(f.getDateEntree(), f.getDateDepart());

            double montantParNuiteeEnMAD = convertirEnMAD(f.getMontantParNuitee(), f.getDevise());
            double montantRemourseNuitee = montantParNuiteeEnMAD * 0.5;
            if (montantRemourseNuitee > PLAFOND_MONTANT_NUITEE) {
                montantRemourseNuitee = PLAFOND_MONTANT_NUITEE;
            }

            long nbJoursRembourse = Math.min(nbNuits, joursRestants);
            joursRestants -= (int) nbJoursRembourse;

            montantTotalRembourse += montantRemourseNuitee * nbJoursRembourse;

            montantRembourseParFacture.put(f, montantRemourseNuitee);
            joursRembourseParFacture.put(f, nbJoursRembourse);
        }

// Vérification finale de sécurité
        if (montantTotalRembourse > PLAFOND_MONTANT_TOTAL_REMBOURSE) {
            throw new IllegalStateException(
                    "Le montant total remboursable (" + montantTotalRembourse
                            + " Dhs) dépasse le plafond autorisé de " + PLAFOND_MONTANT_TOTAL_REMBOURSE + " Dhs."
            );
        }

// --- Étape 2 : construction des entités dans l'ordre chronologique d'origine ---
        List<FactureEstivageScan> entitesAEnregistrer = new java.util.ArrayList<>();
        int ordre = 1;
        for (FactureEstivageScanDTO f : factures) {
            Devise devise = deviseRepository.findByCodeIgnoreCase(f.getDevise())
                    .orElseThrow(() -> new IllegalArgumentException("Devise inconnue ou non enregistrée : " + f.getDevise()));

            FactureEstivageScan entite = new FactureEstivageScan(
                    dossier, f.getDateEntree(), f.getDateDepart(),
                    f.getMontantTotal(), f.getDevise(),
                    devise.getTauxChange(),      // taux figé à l'instant T
                    f.getMontantParNuitee(),     // montant/nuitée dans la devise d'origine
                    ordre++
            );
            entite.setMontantRembourse(montantRembourseParFacture.get(f)); // déjà en DH
            entite.setNbJoursRembourse(joursRembourseParFacture.get(f));
            entite.setTotalRembourse(joursRembourseParFacture.get(f)*montantRembourseParFacture.get(f));
            entitesAEnregistrer.add(entite);
        }

        factureScanRepository.saveAll(entitesAEnregistrer);
        try {
            Path uploadPath = Paths.get(uploadDir);

            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            String extension = "";

            String originalName = file.getOriginalFilename();
            if (originalName != null && originalName.contains(".")) {
                extension = originalName.substring(originalName.lastIndexOf("."));
            }

            String fileName = String.format(
                    "scan-doc-remb-%s-%s%s",
                    dossier.getNumeroDossier(),
                    dossier.getMatricule(),
                    extension
            );

            Path destination = uploadPath.resolve(fileName);

            Files.copy(file.getInputStream(), destination, StandardCopyOption.REPLACE_EXISTING);

            dossier.setScanFacturesDocument(fileName);

        } catch (IOException e) {
            throw new RuntimeException("Erreur lors de l'enregistrement du document.", e);
        }

        dossier.setDernierStatut(dossier.getDernierStatut().equals("SELECTIONNE") ? STATUT_CIBLE : "RESCAN");
        HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
        historique.setDossier(dossier);
        historique.setNumeroDossier(dossier.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(dossier.getDernierStatut());
        historique.setDetail(dossier.getDernierStatut().equals("DOCS_ENVOYES") ? "Documents de facturation envoyés" : "Documents de facturation rescannés");
        historique.setAuteur("Adhérent");
        historiqueDossierEstivageRepository.save(historique);
        return dossierRepository.save(dossier);
    }

    /**
     * Convertit un montant depuis la devise donnée vers le Dhs (MAD), en utilisant le taux
     * de change enregistré en base pour cette devise (1 unité de devise = tauxChange Dhs).
     */
    private double convertirEnMAD(double montant, String codeDevise) {
        Devise devise = deviseRepository.findByCodeIgnoreCase(codeDevise)
                .orElseThrow(() -> new IllegalArgumentException("Devise inconnue ou non enregistrée : " + codeDevise));
        return montant * devise.getTauxChange();
    }

    @Override
    public List<FactureEstivageScanDTO> getFactureScanByDossier(Long dossierId) {
        DossierEstivageEte dossier = dossierRepository.findById(dossierId)
                .orElseThrow(() -> new IllegalArgumentException("Dossier introuvable."));
        List<FactureEstivageScan> factures;
        if (dossier.getDernierStatut().equals("VIRE") || dossier.getDernierStatut().equals("VISE") || dossier.getDernierStatut().equals("VALIDE") || dossier.getDernierStatut().equals("RESCAN")) {
            factures =
                    factureScanRepository.findByDossierIdAndValideTrueOrderByOrdreAsc(dossierId);
        } else
            factures =
                    factureScanRepository.findByDossierIdOrderByOrdreAsc(dossierId);
        return factures.stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    private FactureEstivageScanDTO toDTO(FactureEstivageScan entite) {
        FactureEstivageScanDTO dto = new FactureEstivageScanDTO();
        dto.setId(entite.getId());
        dto.setDateEntree(entite.getDateEntree());
        dto.setDateDepart(entite.getDateDepart());
        dto.setMontantTotal(entite.getMontantTotal());
        dto.setDevise(entite.getDevise());
        dto.setValide(entite.isValide());
        dto.setNbJoursRembourse(entite.getNbJoursRembourse());
        dto.setMontantRembourse(entite.getMontantRembourse());
        return dto;
    }

    private List<FactureEstivageScanDTO> parserFactures(String facturesJson) {
        try {
            return objectMapper.readValue(
                    facturesJson,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, FactureEstivageScanDTO.class)
            );
        } catch (IOException e) {
            throw new IllegalArgumentException("Le format des factures envoyées est invalide.");
        }
    }
}
