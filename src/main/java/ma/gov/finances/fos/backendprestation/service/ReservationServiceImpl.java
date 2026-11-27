package ma.gov.finances.fos.backendprestation.service;

import lombok.RequiredArgsConstructor;
import ma.gov.finances.fos.backendprestation.dto.ReservationDTO;
import ma.gov.finances.fos.backendprestation.exception.CantProceedException;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ReservationServiceImpl implements ReservationService {

    private final ReservationRepository reservationRepository;
    private final DossierEstivageEteRepository dossierRepository;
    private final ChoixEstivageEteRepository choixEstivageEteRepository;
    private final AppartementRepository appartementRepository;
    private final PeriodeRepository periodeRepository;
    private final HistoriqueDossierEstivageEteRepository historiqueDossierEstivageRepository;
    private final EmailService emailService;
    private final TransactionRepository transactionRepository;
    // ===================== CRUD Operations =====================

    @Override
    public List<ReservationDTO> getAllReservations() {
        return reservationRepository.findAll()
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public ReservationDTO getReservationById(Long id) throws ElementNotFoundException {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée avec l'id: " + id));
        return convertToDTO(reservation);
    }

    @Override
    @Transactional
    public ReservationDTO createReservation(ReservationDTO reservationDTO) throws ElementNotFoundException, CantProceedException {
        // Vérifier les contraintes métier
        validateReservation(reservationDTO);

        Reservation reservation = convertToEntity(reservationDTO);

        // Set default values
        reservation.setStatut("EN_COURS");
        reservation.setDateReservation(LocalDateTime.now());

        // Calculer le montant total
        calculerMontantTotal(reservation);

        // ── PHASE 3 : gestion du choix affecté ──────────────────────────────
//        gererChoixPhase3(reservation);
        gererChoixPhase3Et4(reservation);

        // ────────────────────────────────────────────────────────────────────

        Reservation savedReservation = reservationRepository.save(reservation);

        return convertToDTO(savedReservation);
    }

    /**
     * Si la prestation liée au dossier est en PHASE3 ou PHASE4 et que l'appartement
     * de la réservation appartient à un centre différent du choix actuellement
     * ATTRIBUE (ou qu'il n'y a pas de choix ATTRIBUE, ex: dossier REJETE_APRES_SELECTION),
     * on réattribue le bon choix (ou on en crée un nouveau).
     */
    private void gererChoixPhase3Et4(Reservation reservation) throws ElementNotFoundException {

        DossierEstivageEte dossier = reservation.getDossier();
        if (dossier == null) return;

        // Récupérer la prestation via le dossier pour connaître la phase
        EstivagePrestation prestation = dossier.getEstivagePrestation();
        if (prestation == null || prestation.getPhase() == null) return;

        String codePhase = prestation.getPhase().getCode();

        // Agir uniquement en PHASE3 ou PHASE4
        if (!"PHASE3".equals(codePhase) && !"PHASE4".equals(codePhase)) return;

        // Centre de l'appartement choisi dans la réservation
        Appartement appartement = reservation.getAppartement();
        if (appartement == null || appartement.getCentreEstivage() == null) return;

        Long centreReservationId = appartement.getCentreEstivage().getId();

        List<ChoixEstivageEte> choix = dossier.getChoix();
        if (choix == null) choix = new ArrayList<>();

        // Choix actuellement ATTRIBUE
        ChoixEstivageEte choixAttribueActuel = choix.stream()
                .filter(c -> "ATTRIBUE".equals(c.getStatut()))
                .findFirst()
                .orElse(null);

        // Si le centre est déjà le bon, rien à faire
        if (choixAttribueActuel != null
                && choixAttribueActuel.getCentre() != null
                && centreReservationId.equals(choixAttribueActuel.getCentre().getId())) {
            return;
        }

        // Marquer l'ancien choix ATTRIBUE → statut selon la phase courante
        if (choixAttribueActuel != null) {
            choixAttribueActuel.setStatut("MODIFIE_" + codePhase);
            choixEstivageEteRepository.save(choixAttribueActuel);
        }

        // Chercher si un choix existant pointe déjà vers le nouveau centre
        ChoixEstivageEte choixExistantPourCentre = choix.stream()
                .filter(c -> c.getCentre() != null
                        && centreReservationId.equals(c.getCentre().getId()))
                .findFirst()
                .orElse(null);

        if (choixExistantPourCentre != null) {
            // Réactiver le choix existant
            choixExistantPourCentre.setStatut("ATTRIBUE");
            choixEstivageEteRepository.save(choixExistantPourCentre);
        } else {
            // Créer un nouveau choix pour ce centre
            ChoixEstivageEte nouveauChoix = new ChoixEstivageEte();
            nouveauChoix.setDossier(dossier);
            nouveauChoix.setCentre(appartement.getCentreEstivage());
            nouveauChoix.setStatut("ATTRIBUE");
            nouveauChoix.setNumeroPriorite(choix.size() + 1);
            choixEstivageEteRepository.save(nouveauChoix);

            dossier.getChoix().add(nouveauChoix);
        }
    }

    /**
     * Si la prestation liée au dossier est en PHASE3 et que l'appartement
     * de la réservation appartient à un centre différent du choix actuellement
     * ATTRIBUE, on réattribue le bon choix (ou on en crée un nouveau).
     */
    private void gererChoixPhase3(Reservation reservation)  {

        DossierEstivageEte dossier = reservation.getDossier();
        if (dossier == null) return;

        // Récupérer la prestation via le dossier pour connaître la phase
        EstivagePrestation prestation = dossier.getEstivagePrestation();
        if (prestation == null || prestation.getPhase() == null) return;

        // Agir uniquement en PHASE3
        if (!"PHASE3".equals(prestation.getPhase().getCode())) return;

        // Centre de l'appartement choisi dans la réservation
        Appartement appartement = reservation.getAppartement();
        if (appartement == null || appartement.getCentreEstivage() == null) return;

        Long centreReservationId = appartement.getCentreEstivage().getId();

        List<ChoixEstivageEte> choix = dossier.getChoix();
        if (choix == null) choix = new ArrayList<>();

        // Choix actuellement ATTRIBUE
        ChoixEstivageEte choixAttribueActuel = choix.stream()
                .filter(c -> "ATTRIBUE".equals(c.getStatut()))
                .findFirst()
                .orElse(null);

        // Si le centre est déjà le bon, rien à faire
        if (choixAttribueActuel != null
                && choixAttribueActuel.getCentre() != null
                && centreReservationId.equals(choixAttribueActuel.getCentre().getId())) {
            return;
        }

        // Marquer l'ancien choix ATTRIBUE → MODIFIE_PHASE_3
        if (choixAttribueActuel != null) {
            choixAttribueActuel.setStatut("MODIFIE_PHASE_3");
            choixEstivageEteRepository.save(choixAttribueActuel);
        }

        // Chercher si un choix existant pointe déjà vers le nouveau centre
        ChoixEstivageEte choixExistantPourCentre = choix.stream()
                .filter(c -> c.getCentre() != null
                        && centreReservationId.equals(c.getCentre().getId()))
                .findFirst()
                .orElse(null);

        if (choixExistantPourCentre != null) {
            // Réactiver le choix existant
            choixExistantPourCentre.setStatut("ATTRIBUE");
            choixEstivageEteRepository.save(choixExistantPourCentre);
        } else {
            // Créer un nouveau choix pour ce centre
            ChoixEstivageEte nouveauChoix = new ChoixEstivageEte();
            nouveauChoix.setDossier(dossier);
            nouveauChoix.setCentre(appartement.getCentreEstivage());
            nouveauChoix.setStatut("ATTRIBUE");
            // Copier l'ordre/priorité si nécessaire
            nouveauChoix.setNumeroPriorite(choix.size() + 1);
            choixEstivageEteRepository.save(nouveauChoix);

            dossier.getChoix().add(nouveauChoix);
        }
    }

    @Override
    @Transactional
    public ReservationDTO updateReservation(Long id, ReservationDTO reservationDTO) throws ElementNotFoundException {
        Reservation existingReservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée avec l'id: " + id));

        // Mettre à jour les champs
        updateReservationFields(existingReservation, reservationDTO);

        // Recalculer le montant total
        calculerMontantTotal(existingReservation);

        Reservation updatedReservation = reservationRepository.save(existingReservation);
        return convertToDTO(updatedReservation);
    }

    @Override
    @Transactional
    public void deleteReservation(Long id) throws ElementNotFoundException {
        if (!reservationRepository.existsById(id)) {
            throw new ElementNotFoundException("Réservation non trouvée avec l'id: " + id);
        }
        reservationRepository.deleteById(id);
    }

    // ===================== Business Operations =====================
    @Override
    @Transactional
    public ReservationDTO confirmerReservation(Long id) throws ElementNotFoundException, CantProceedException {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        if (!"EN_ATTENTE".equals(reservation.getStatut())) {
            throw new CantProceedException("Seules les réservations en attente peuvent être confirmées");
        }

        reservation.setStatut("CONFIRMEE");
        reservation.setDateConfirmation(LocalDateTime.now());

        Reservation confirmedReservation = reservationRepository.save(reservation);
        return convertToDTO(confirmedReservation);
    }

    @Override
    @Transactional
    public ReservationDTO annulerReservation(Long id, String motif) throws ElementNotFoundException, CantProceedException {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        if ("PAYEE".equals(reservation.getStatut())) {
            throw new CantProceedException("Impossible d'annuler une réservation déjà payée");
        }

        reservation.setStatut("ANNULEE");
        // On pourrait ajouter un champ motifAnnulation si nécessaire

        Reservation cancelledReservation = reservationRepository.save(reservation);
        return convertToDTO(cancelledReservation);
    }

    @Override
    @Transactional
    public ReservationDTO marquerPayee(Long id) throws ElementNotFoundException {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        // Accepter EN_COURS ou CONFIRMEE
//        if (!"EN_COURS".equals(reservation.getStatut()) && !"CONFIRMEE".equals(reservation.getStatut())&& !"PAYEE".equals(reservation.getStatut())) {
//            throw new CantProceedException("Seules les réservations en cours ou confirmées peuvent être marquées comme payées");
//        }

        reservation.setStatut("PAYEE");

        // Mettre à jour le dossier
        DossierEstivageEte dossier = reservation.getDossier();
        dossier.setDernierStatut("PAYE");
        dossier.setMotif("Dossier payé " + dossier.getEstivagePrestation().getPhase().getCode());
        dossierRepository.save(dossier);

        // Ajouter historique
        HistoriqueDossierEstivageEte historique = new HistoriqueDossierEstivageEte();
        historique.setDossier(dossier);
        historique.setNumeroDossier(dossier.getNumeroDossier());
        historique.setDateModif(new Date());
        historique.setStatut("PAYE");
        historique.setDetail("Paiement effectué avec succès ");
        historique.setAuteur("Adhérent");

        historiqueDossierEstivageRepository.save(historique);

        Reservation paidReservation = reservationRepository.save(reservation);
        // ── Email de confirmation paiement ──
        try {
            Transaction t = transactionRepository
                    .findTransactionByReservationIdAndStatut(reservation.getId().toString(), "payée");

            Appartement apt = paidReservation.getAppartement();
            Periode period = paidReservation.getPeriode();
            CentreEstivage centre = apt.getCentreEstivage();
            String descr;
            if (centre.getTypeLogement().equals("Location")) {
                descr = apt.getDescription();
            } else descr = null;
            emailService.sendPaiementConfirmation(
                    dossier.getEmail(),
                    dossier.getNomPrenom(),
                    dossier.getNumeroDossier(),
                    t.getIdCommande(),
                    BigDecimal.valueOf(paidReservation.getMontantTotal()),
                    LocalDateTime.now(),
                    apt.getNumeroAppartement(),                          // type appartement
                    centre.getNom(),                        // nom centre
                    centre.getTypeLogement(),
                    centre.getVille(),                      // ville centre
                    period.getLibelle(),                    // libellé période
                    period.getDateEntree().toString(),      // date entrée
                    period.getDateDepart().toString(),      // date sortie
                    paidReservation.isServiceNettoyage(),
                    paidReservation.getMontantServiceNettoyage(),
                    descr
            );
        } catch (Exception e) {
            System.out.println("Erreur envoi email paiement: " + e.getMessage());
        }
        return convertToDTO(paidReservation);
    }

    // Ajoutez une méthode pour marquer comme NON_PAYEE
    @Transactional
    @Override
    public void marquerNonPayee(Long id, String motif) throws ElementNotFoundException, CantProceedException {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ElementNotFoundException("Réservation non trouvée"));

        if ("PAYEE".equals(reservation.getStatut())) {
            throw new CantProceedException("Impossible d'annuler une réservation déjà payée");
        }

        reservation.setStatut("NON_PAYEE");
        Reservation updated = reservationRepository.save(reservation);
        System.out.println("Réservation non payée");
        // Le dossier reste SELECTIONNE (pas de modification)

        convertToDTO(updated);
    }

    // ===================== Query Methods =====================
    @Override
    public List<ReservationDTO> getReservationsByDossier(Long dossierId) {
        return reservationRepository.findByDossierId(dossierId)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReservationDTO> getReservationsByAppartement(Long appartementId) {
        return reservationRepository.findByAppartementId(appartementId)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReservationDTO> getReservationsByPeriode(Long periodeId) {
        return reservationRepository.findByPeriodeId(periodeId)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReservationDTO> getReservationsByStatut(String statut) {
        return reservationRepository.findByStatut(statut)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReservationDTO> getReservationsByCentreAndPeriode(Long centreId, Long periodeId) {
        return reservationRepository.findByCentreAndPeriode(centreId, periodeId)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReservationDTO> getActiveReservationsByAdherent(String matricule) {
        return reservationRepository.findActiveReservationsByAdherent(matricule)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public Double getTotalMontantByDossier(Long dossierId) {
        return reservationRepository.getTotalMontantByDossier(dossierId);
    }

    @Override
    public boolean isAppartementDisponible(Long appartementId, Long periodeId) {
        List<String> statutsExclus = Arrays.asList(
                "EN_ATTENTE",
                "ANNULE",
                "ANNULEE",
                "REJETE",
                "REJETEE",
                "NON_PAYEE",
                "NON_PAYE"
        );
        return !reservationRepository.existsByAppartementIdAndPeriodeIdAndStatutNotIn(
                appartementId, periodeId, statutsExclus);
    }

    // ===================== Private Helper Methods =====================

    private void validateReservation(ReservationDTO dto) throws ElementNotFoundException, CantProceedException {
        // Vérifier que le dossier existe
        if (!dossierRepository.existsById(dto.getDossierId())) {
            throw new ElementNotFoundException("Dossier non trouvé");
        }

        // Vérifier que l'appartement existe
        Appartement appartement = appartementRepository.findById(dto.getAppartementId())
                .orElseThrow(() -> new ElementNotFoundException("Appartement non trouvé"));

        // Vérifier que la période existe
        Periode periode = periodeRepository.findById(dto.getPeriodeId())
                .orElseThrow(() -> new ElementNotFoundException("Période non trouvée"));

        // Vérifier la capacité
        if (dto.getNbPlaces() > appartement.getNbPlaces()) {
            throw new CantProceedException("Le nombre de places demandé (" + dto.getNbPlaces() +
                    ") dépasse la capacité de l'appartement (" + appartement.getNbPlaces() + ")");
        }

        // Vérifier la disponibilité
        if (!isAppartementDisponible(dto.getAppartementId(), dto.getPeriodeId())) {
            throw new CantProceedException("L'appartement n'est pas disponible pour cette période");
        }
        List<ReservationDTO> reservationDTOS = getReservationsPayeesByCentreAndDossierNonBloquee(appartement.getCentreEstivage().getId(), dto.getDossierId());
        if (!reservationDTOS.isEmpty()) {
            throw new CantProceedException("Vous avez déjà une réservation en cours ou payée");

        }
    }

    private void calculerMontantTotal(Reservation reservation) {
        double montant = reservation.getAppartement().getPrixHauteSaison() * 7;

        if (reservation.isServiceNettoyage()) {
            montant += reservation.getMontantServiceNettoyage();
        }

        reservation.setMontantTotal(montant);
    }

    private void updateReservationFields(Reservation existing, ReservationDTO dto) {
        if (dto.getNbPlaces() != null) {
            existing.setNbPlaces(dto.getNbPlaces());
        }
        if (dto.isServiceNettoyage() != existing.isServiceNettoyage()) {
            existing.setServiceNettoyage(dto.isServiceNettoyage());
        }
        if (dto.getMontantServiceNettoyage() > 0) {
            existing.setMontantServiceNettoyage(dto.getMontantServiceNettoyage());
        }
        if (dto.getStatut() != null) {
            existing.setStatut(dto.getStatut());
        }
    }

    private ReservationDTO convertToDTO(Reservation reservation) {
        ReservationDTO dto = new ReservationDTO();
        dto.setId(reservation.getId());
        dto.setDossierId(reservation.getDossier().getId());
        dto.setAppartementId(reservation.getAppartement().getId());
        dto.setPeriodeId(reservation.getPeriode().getId());
        dto.setNbPlaces(reservation.getNbPlaces());
        dto.setServiceNettoyage(reservation.isServiceNettoyage());
        dto.setMontantServiceNettoyage(reservation.getMontantServiceNettoyage());
        dto.setMontantTotal(reservation.getMontantTotal());
        dto.setStatut(reservation.getStatut());
        dto.setDateReservation(reservation.getDateReservation());
        dto.setDateConfirmation(reservation.getDateConfirmation());
        return dto;
    }

    private Reservation convertToEntity(ReservationDTO dto) throws ElementNotFoundException {
        Reservation reservation = new Reservation();

        DossierEstivageEte dossier = dossierRepository.findById(dto.getDossierId())
                .orElseThrow(() -> new ElementNotFoundException("Dossier non trouvé"));
        reservation.setDossier(dossier);

        Appartement appartement = appartementRepository.findById(dto.getAppartementId())
                .orElseThrow(() -> new ElementNotFoundException("Appartement non trouvé"));
        reservation.setAppartement(appartement);

        Periode periode = periodeRepository.findById(dto.getPeriodeId())
                .orElseThrow(() -> new ElementNotFoundException("Période non trouvée"));
        reservation.setPeriode(periode);

        reservation.setNbPlaces(dto.getNbPlaces());
        reservation.setServiceNettoyage(dto.isServiceNettoyage());
        reservation.setMontantServiceNettoyage(dto.getMontantServiceNettoyage());

        return reservation;
    }

    @Override
    public List<ReservationDTO> getReservationsPayeesByCentre(Long centreId) {
        return reservationRepository.findByCentreIdAndStatutIn(centreId, List.of("PAYEE", "CONFIRMEE", "EN_COURS", "BLOQUEE"))
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    public List<ReservationDTO> getReservationsPayeesByCentreAndDossierNonBloquee(Long centreId, Long dpssierId) {
        return reservationRepository.findByCentreIdAndDossierAndStatutIn(centreId, dpssierId, List.of("PAYEE", "CONFIRMEE", "EN_COURS"))
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

}
