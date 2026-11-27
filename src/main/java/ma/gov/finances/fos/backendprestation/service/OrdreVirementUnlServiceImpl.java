package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.dto.BeneficiaireVirementDTO;
import ma.gov.finances.fos.backendprestation.dto.GenerationOVRequest;
import ma.gov.finances.fos.backendprestation.model.CompteurOV;
import ma.gov.finances.fos.backendprestation.model.DossierEstivageEte;
import ma.gov.finances.fos.backendprestation.model.HistoriqueDossierEstivageEte;
import ma.gov.finances.fos.backendprestation.model.OrdreVirementUnl;
import ma.gov.finances.fos.backendprestation.repository.CompteurOVRepository;
import ma.gov.finances.fos.backendprestation.repository.DossierEstivageEteRepository;
import ma.gov.finances.fos.backendprestation.repository.HistoriqueDossierEstivageEteRepository;
import ma.gov.finances.fos.backendprestation.repository.OrdreVirementUnlRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class OrdreVirementUnlServiceImpl implements OrdreVirementUnlService {

    private final OrdreVirementUnlRepository repository;

    @Autowired
    private DossierEstivageEteRepository dossierRepository;

    @Autowired
    private CompteurOVRepository compteurRepository;
    @Autowired
    private HistoriqueDossierEstivageEteRepository historiqueDossierEstivageRepository;


    private static final Double MONTANT_PAR_DOSSIER = 2500.00;
    @Value("${upload.scan-documents.path}")
    private String UPLOAD_DIR;


    public OrdreVirementUnlServiceImpl(OrdreVirementUnlRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public OrdreVirementUnl genererOV(GenerationOVRequest request) throws Exception {
        if ("en masse".equals(request.getTypeOV())) {
            return genererOVMasse(request);
        } else {
            return genererOVIndividuel(request);
        }
    }

    @Transactional
    public OrdreVirementUnl genererOVIndividuel(GenerationOVRequest request) throws Exception {
        List<DossierEstivageEte> dossiers = dossierRepository.findAllById(request.getIdsDossiers());

        if (dossiers.size() != 1) {
            throw new Exception("Un OV individuel ne peut concerner qu'un seul dossier");
        }

        DossierEstivageEte dossier = dossiers.get(0);

        if (!"VISE".equals(dossier.getDernierStatut())) {
            throw new Exception("Le dossier doit être visé avant de générer un OV");
        }

        String reference = genererReference(request.getPrestation(), request.getAnnee());

        OrdreVirementUnl ov = new OrdreVirementUnl();
        ov.set_id(UUID.randomUUID());
        ov.setRef(reference);
        ov.setPrestation(request.getPrestation());
        ov.setDateGenerationOv(LocalDate.now());
        ov.setNombreDossiers(1);
        ov.setMontantTotal(MONTANT_PAR_DOSSIER);
        ov.setTypeOV("individuel");
        ov.setTypeRemboursement(request.getTypeRemboursement());

        // Générer le nom du fichier OV
        LocalDate today = LocalDate.now();
        int numeroOV = extractNumeroFromRef(reference);
        String nomFichierOV = String.format("FA_%d_%s.pdf", numeroOV, today.getYear());
        ov.setFichierOV(nomFichierOV);

        // Chemins vides pour l'instant (seront mis à jour après upload)
        ov.setPathFichierOV("");
        ov.setPathFichierUNL("");

        // Sauvegarder l'OV
        ov = repository.save(ov);

        // Mettre à jour le statut du dossier
        dossier.setDernierStatut("VIRE");
        dossier.setRefOv(reference);
        DossierEstivageEte savedDossier=dossierRepository.save(dossier);
        HistoriqueDossierEstivageEte historique=new HistoriqueDossierEstivageEte();
        historique.setDossier(savedDossier);
        historique.setNumeroDossier(savedDossier.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut(savedDossier.getDernierStatut());
        historique.setDetail("Ordre de virement généré");
        historiqueDossierEstivageRepository.save(historique);
        return ov;
    }

    @Transactional
    // Dans OrdreVirementUnlServiceImpl.java - genererOVMasse
    public OrdreVirementUnl genererOVMasse(GenerationOVRequest request) throws Exception {
        List<DossierEstivageEte> dossiers = dossierRepository.findAllById(request.getIdsDossiers());

        verifierDossiersPourOVMasse(dossiers);

        String reference = genererReference(request.getPrestation(), request.getAnnee());
        int numeroOV = extractNumeroFromRef(reference);

        OrdreVirementUnl ov = new OrdreVirementUnl();
        ov.set_id(UUID.randomUUID());
        ov.setRef(reference);
        ov.setPrestation(request.getPrestation());
        ov.setDateGenerationOv(LocalDate.now());
        ov.setNombreDossiers(dossiers.size());
        ov.setMontantTotal(dossiers.size() * MONTANT_PAR_DOSSIER);
        ov.setTypeOV("en masse");
        ov.setTypeRemboursement(request.getTypeRemboursement());

        // ✅ Utiliser le dernier jour du mois pour le nom du fichier UNL
        LocalDate today = LocalDate.now();
        LocalDate lastDayOfMonth = today.withDayOfMonth(today.lengthOfMonth());
        String dateStr = lastDayOfMonth.format(DateTimeFormatter.ofPattern("yyMMdd"));

        String nomFichierUNL = String.format("bvov7110000000%s0%03d.unl", dateStr, numeroOV);
        String nomFichierOV = String.format("FA_%d_%s.pdf", numeroOV, today.getYear());

        ov.setFichierOV(nomFichierOV);
        ov.setFichierUNL(nomFichierUNL);
        ov.setPathFichierOV(UPLOAD_DIR + nomFichierOV);
        ov.setPathFichierUNL(UPLOAD_DIR + nomFichierUNL);

        ov = repository.save(ov);

        dossiers.forEach(dossier -> {
            dossier.setDernierStatut("VIRE");
            dossier.setRefOv(reference);
            HistoriqueDossierEstivageEte historique=new HistoriqueDossierEstivageEte();
            historique.setDossier(dossier);
            historique.setNumeroDossier(dossier.getNumeroDossier());
            historique.setDateModif(new Date());
            historique.setStatut(dossier.getDernierStatut());
            historique.setDetail("Ordre de virement généré");
            historiqueDossierEstivageRepository.save(historique);
        });
        dossierRepository.saveAll(dossiers);

        return ov;
    }

    /**
     * Enregistre les chemins des fichiers après upload
     */
    @Transactional
    public OrdreVirementUnl enregistrerCheminsFichiers(UUID ovId, String cheminOV, String cheminUNL) {
        OrdreVirementUnl ov = repository.findById(ovId)
                .orElseThrow(() -> new RuntimeException("OV non trouvé avec ID: " + ovId));

        if (cheminOV != null && !cheminOV.isEmpty()) {
            ov.setPathFichierOV(cheminOV);
        }

        if (cheminUNL != null && !cheminUNL.isEmpty()) {
            ov.setPathFichierUNL(cheminUNL);
        }

        return repository.save(ov);
    }

    /**
     * Récupère le contenu des fichiers (pour téléchargement)
     */
    public Map<String, String> getContenuFichiers(UUID ovId) throws IOException {
        OrdreVirementUnl ov = repository.findById(ovId)
                .orElseThrow(() -> new RuntimeException("OV non trouvé avec ID: " + ovId));

        Map<String, String> fichiers = new HashMap<>();

        if (ov.getPathFichierOV() != null && !ov.getPathFichierOV().isEmpty()) {
            fichiers.put("contenuOV", lireFichierBase64(ov.getPathFichierOV()));
            fichiers.put("nomFichierOV", ov.getFichierOV());
        }

        if (ov.getPathFichierUNL() != null && !ov.getPathFichierUNL().isEmpty()) {
            fichiers.put("contenuUNL", lireFichier(ov.getPathFichierUNL()));
            fichiers.put("nomFichierUNL", ov.getFichierOV());
        }

        return fichiers;
    }

    /**
     * Vérifie si les fichiers existent sur le disque
     */
    public Map<String, Boolean> verifierFichiersExistent(UUID ovId) {
        OrdreVirementUnl ov = repository.findById(ovId)
                .orElseThrow(() -> new RuntimeException("OV non trouvé avec ID: " + ovId));

        boolean ovExiste = ov.getPathFichierOV() != null &&
                !ov.getPathFichierOV().isEmpty() &&
                Files.exists(Paths.get(ov.getPathFichierOV()));

        boolean unlExiste = ov.getPathFichierUNL() != null &&
                !ov.getPathFichierUNL().isEmpty() &&
                Files.exists(Paths.get(ov.getPathFichierUNL()));

        Map<String, Boolean> result = new HashMap<>();
        result.put("ovExiste", ovExiste);
        result.put("unlExiste", unlExiste);
        result.put("cheminOV", ov.getPathFichierOV() != null);
        result.put("cheminUNL", ov.getPathFichierUNL() != null);

        return result;
    }

    private String lireFichier(String chemin) throws IOException {
        Path path = Paths.get(chemin);
        return Files.readString(path);
    }

    private String lireFichierBase64(String chemin) throws IOException {
        Path path = Paths.get(chemin);
        byte[] bytes = Files.readAllBytes(path);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private int extractNumeroFromRef(String ref) {
        Pattern pattern = Pattern.compile("FA_(\\d+)/");
        Matcher matcher = pattern.matcher(ref);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 1;
    }

    private void verifierDossiersPourOVMasse(List<DossierEstivageEte> dossiers) throws Exception {
        if (dossiers.isEmpty()) {
            throw new Exception("Aucun dossier sélectionné");
        }

        boolean tousVises = dossiers.stream()
                .allMatch(d -> "VISE".equals(d.getDernierStatut()));

        if (!tousVises) {
            throw new Exception("Tous les dossiers doivent être visés");
        }

        Map<String, Long> ribCount = dossiers.stream()
                .filter(d -> d.getRib() != null)
                .collect(Collectors.groupingBy(DossierEstivageEte::getRib, Collectors.counting()));

        boolean doublonsExist = ribCount.values().stream().anyMatch(count -> count > 1);
        if (doublonsExist) {
            throw new Exception("Des RIB en double ont été détectés");
        }
    }

    private String genererReference(String prestation, String annee) {
        int numeroOV = getNextCompteur("OV");
        return String.format("FA_%d/%s", numeroOV, annee);
    }

    private synchronized int getNextCompteur(String type) {
        CompteurOV compteur = compteurRepository.findById(type)
                .orElse(new CompteurOV());

        compteur.setType(type);
        if (compteur.getDernierNumero() == null) {
            compteur.setDernierNumero(1);
        } else {
            compteur.setDernierNumero(compteur.getDernierNumero() + 1);
        }
        compteur.setDateMiseAJour(LocalDate.now());

        compteurRepository.save(compteur);
        return compteur.getDernierNumero();
    }

    @Override
    public boolean peutGenererOVMasse(List<Long> idsDossiers) {
        List<DossierEstivageEte> dossiers = dossierRepository.findAllById(idsDossiers);

        boolean tousVises = dossiers.stream()
                .allMatch(d -> "VISE".equals(d.getDernierStatut()));

        if (!tousVises) return false;

        Map<String, Long> ribCount = dossiers.stream()
                .filter(d -> d.getRib() != null)
                .collect(Collectors.groupingBy(DossierEstivageEte::getRib, Collectors.counting()));

        return ribCount.values().stream().noneMatch(count -> count > 1);
    }

    @Override
    public List<OrdreVirementUnl> getAnciensOrdres(String prestation, String annee) {
        return repository.findByPrestationAndRefContaining(prestation, annee);
    }

    @Override
    public List<OrdreVirementUnl> getOrdreVirementUnlList() {
        return repository.findAll();
    }

    @Override
    public OrdreVirementUnl getOrdreVirementUnlById(UUID id) {
        return repository.findById(id).orElse(null);
    }

    @Override
    public OrdreVirementUnl saveOrdreVirementUnl(OrdreVirementUnl ordreVirementUnl) {
        return repository.save(ordreVirementUnl);
    }

    @Override
    public OrdreVirementUnl updateOrdreVirementUnl(UUID id, OrdreVirementUnl ordreVirementUnl) {
        ordreVirementUnl.set_id(id);
        return repository.save(ordreVirementUnl);
    }

    @Override
    public void deleteOrdreVirementUnlById(UUID id) {
        repository.deleteById(id);
    }

    @Override
    public List<BeneficiaireVirementDTO> getBeneficiairesByRef(String ref) {
        List<DossierEstivageEte> dossiers = dossierRepository.findByRefOv(ref);

        return dossiers.stream()
                .map(dossier -> {
                    BeneficiaireVirementDTO dto = new BeneficiaireVirementDTO();
                    dto.setPpr(String.valueOf(dossier.getMatricule()));
                    dto.setNomComplet(dossier.getNomPrenom());
                    dto.setRib(dossier.getRib());
                    dto.setMontant(MONTANT_PAR_DOSSIER);
                    dto.setCin(String.valueOf(dossier.getMatricule()));
                    dto.setMatricule(String.valueOf(dossier.getMatricule()));
                    return dto;
                })
                .collect(Collectors.toList());
    }


}