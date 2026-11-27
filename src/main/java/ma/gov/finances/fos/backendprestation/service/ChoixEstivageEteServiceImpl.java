package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ChoixEstivageEteServiceImpl implements ChoixEstivageEteService {

    private static final Logger logger = LoggerFactory.getLogger(ChoixEstivageEteServiceImpl.class);

    private final ChoixEstivageEteRepository choixEstivageEteRepository;
    private final DossierEstivageEteRepository dossierRepository;
    private final CentreEstivageRepository centreEstivageRepository;
    private final FactureRepository factureRepository;
    private final EmailService emailService; // Injection du service d'email
    private final AdherentService adherentService;

    public ChoixEstivageEteServiceImpl(
            ChoixEstivageEteRepository choixEstivageEteRepository,
            DossierEstivageEteRepository dossierRepository,
            CentreEstivageRepository centreEstivageRepository,
            FactureRepository factureRepository, EmailService emailService, AdherentService adherentService) {
        this.choixEstivageEteRepository = choixEstivageEteRepository;
        this.dossierRepository = dossierRepository;
        this.centreEstivageRepository = centreEstivageRepository;
        this.factureRepository = factureRepository;
        this.emailService = emailService;
        this.adherentService = adherentService;
    }

    @Override
    public List<ChoixEstivageEte> getAllChoixEstivageEtes() {
        return choixEstivageEteRepository.findAll();
    }

    @Override
    public ChoixEstivageEte getChoixEstivageEteById(Long id) throws ElementNotFoundException {
        return choixEstivageEteRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Choix non trouvé avec ID: " + id));
    }

    @Override
    public ChoixEstivageEte saveChoixEstivageEte(ChoixEstivageEte choixEstivageEte) {
        return choixEstivageEteRepository.save(choixEstivageEte);
    }

    @Override
    public ChoixEstivageEte updateChoixEstivageEte(Long id, ChoixEstivageEte choixEstivageEte)
            throws ElementNotFoundException {
        getChoixEstivageEteById(id);
        choixEstivageEte.setId(id);
        return choixEstivageEteRepository.save(choixEstivageEte);
    }

    @Override
    public void deleteChoixEstivageEte(Long id) {
        choixEstivageEteRepository.deleteById(id);
    }

    @Override
    public List<ChoixEstivageEte> getChoixByDossierId(Long dossierId) {
        return choixEstivageEteRepository.findByDossierId(dossierId);
    }

    @Override
    @Transactional
    public void createChoixList(List<ChoixEstivageEte> choixList, Long dossierId) {
        logger.info("Création de choix pour le dossier ID: {}", dossierId);

        // 1. Vérifier que le dossier existe
        DossierEstivageEte dossier = dossierRepository.findById(dossierId)
                .orElseThrow(() -> new RuntimeException("Dossier non trouvé avec ID: " + dossierId));

        // 2. Vérifier que la liste n'est pas vide
        if (choixList == null || choixList.isEmpty()) {
            throw new RuntimeException("La liste des choix est vide");
        }

        // 3. Supprimer les anciens choix pour ce dossier
        List<ChoixEstivageEte> anciensChoix = choixEstivageEteRepository.findByDossierId(dossierId);
        if (!anciensChoix.isEmpty()) {
            logger.info("Suppression de {} anciens choix pour le dossier {}", anciensChoix.size(), dossierId);
            choixEstivageEteRepository.deleteAll(anciensChoix);
            // Flush pour s'assurer que les suppressions sont effectives
            choixEstivageEteRepository.flush();
        }

        // 4. Créer et sauvegarder les nouveaux choix
        for (int i = 0; i < choixList.size(); i++) {
            ChoixEstivageEte choix = choixList.get(i);

            // Vérifier la validité des données
            if (choix.getNumeroPriorite() == null) {
                throw new RuntimeException("La priorité est obligatoire pour chaque choix");
            }

            // S'assurer que le choix a soit un centre, soit une facture (pas les deux)
            boolean aCentre = choix.getCentre() != null && choix.getCentre().getId() != null;
            boolean aFacture = choix.getFacture() != null && choix.getFacture().getId() != null;

            if (!aCentre && !aFacture) {
                throw new RuntimeException("Chaque choix doit avoir soit un centre, soit une facture");
            }

            if (aCentre && aFacture) {
                throw new RuntimeException("Un choix ne peut pas avoir à la fois un centre et une facture");
            }

            // Créer une nouvelle instance pour éviter les problèmes de version
            ChoixEstivageEte nouveauChoix = new ChoixEstivageEte();
            nouveauChoix.setDossier(dossier);
            nouveauChoix.setNumeroPriorite(choix.getNumeroPriorite());
//            nouveauChoix.setVersion(0); // Important: réinitialiser la version
            nouveauChoix.setStatut("EN_ATTENTE");
            // Associer le centre ou la facture
            if (aCentre) {
                Long centreId = choix.getCentre().getId();
                CentreEstivage centre = centreEstivageRepository.findById(centreId)
                        .orElseThrow(() -> new RuntimeException("Centre non trouvé avec ID: " + centreId));
                nouveauChoix.setCentre(centre);
            } else {
                Long factureId = choix.getFacture().getId();
                Facture facture = factureRepository.findById(factureId)
                        .orElseThrow(() -> new RuntimeException("Facture non trouvée avec ID: " + factureId));
                nouveauChoix.setFacture(facture);
            }

            // Sauvegarder le choix
            choixEstivageEteRepository.save(nouveauChoix);
            logger.debug("Choix {} sauvegardé avec priorité {} pour dossier {}",
                    i + 1, nouveauChoix.getNumeroPriorite(), dossierId);
        }

        logger.info("{} choix enregistrés avec succès pour le dossier {}", choixList.size(), dossierId);
        try {
            DossierEstivageEte dossierEmail = dossierRepository.findById(dossierId)
                    .orElseThrow(() -> new ElementNotFoundException("Dossier non trouvé"));

            Adherent adherent = adherentService.getAdherentByNumPpr(dossier.getMatricule());
            String userEmail = adherent.getEmail();

            if (userEmail != null && !userEmail.isEmpty()) {
                // Les choix viennent d'être sauvegardés, on les récupère directement
                List<ChoixEstivageEte> choixSauvegardes = choixEstivageEteRepository
                        .findChoixEstivageEtesByDossierIdOrderByNumeroPriorite(dossierId);

                emailService.sendDossierCreationConfirmation(
                        userEmail,
                        adherent.getNom_prenom_adherent(),
                        dossierEmail,
                        choixSauvegardes
                );
            }
        } catch (Exception e) {
            // Ne pas bloquer si l'email échoue
            logger.error("Erreur lors de l'envoi de l'email de confirmation: {}", e.getMessage());
        }
    }

    @Override
    @Transactional
    public void saveAll(List<ChoixEstivageEte> choixList) {
        try {
            // Alternative: sauvegarder directement la liste
            choixEstivageEteRepository.saveAll(choixList);
        } catch (Exception e) {
            logger.error("Erreur lors de la sauvegarde des choix", e);
            throw new RuntimeException("Erreur lors de la sauvegarde des choix: " + e.getMessage(), e);
        }
    }
}