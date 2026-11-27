package ma.gov.finances.fos.backendprestation.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import jakarta.transaction.Transactional;
import ma.gov.finances.fos.backendprestation.dto.NumerotationCheckDTO;
import ma.gov.finances.fos.backendprestation.model.*;
import ma.gov.finances.fos.backendprestation.repository.DossierEstivageEteRepository;
import ma.gov.finances.fos.backendprestation.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;

import org.thymeleaf.context.Context;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class EmailService {

    @Autowired
    JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${fromusermail}")
    private String fromUserMail;

    @Value("${fromuser}")
    private String fromUser;

    private final DossierEstivageEteRepository dossierRepository;

    private final ReservationRepository reservationRepository;
    private static final Logger EMAIL_LOG =
            LoggerFactory.getLogger("EMAIL_LOG");
    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine, DossierEstivageEteRepository dossierRepository, ReservationRepository reservationRepository) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.dossierRepository = dossierRepository;
        this.reservationRepository = reservationRepository;
    }

    public void sendDossierCreationConfirmation(String toEmail, String toName,
                                                DossierEstivageEte dossier,
                                                List<ChoixEstivageEte> choix
    ) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromUserMail, fromUser);
            helper.setTo(toEmail);
            helper.setSubject("Confirmation de création de dossier - " + dossier.getNumeroDossier());

            // Préparation du contexte
            Context context = new Context();
            context.setVariable("nom", toName);
            context.setVariable("numeroDossier", dossier.getNumeroDossier());
            context.setVariable("dateCreation", dossier.getDateCreation());
            context.setVariable("statut", dossier.getDernierStatut());
            double scoreArrondi = Math.round(dossier.getScore() * 100.0) / 100.0;
            context.setVariable("score", scoreArrondi);
            // Récupérer la liste des choix (à adapter selon votre structure)
            context.setVariable("choixList", choix); // ← utiliser ce paramètre directement

            // Afficher ou non la colonne statut selon le statut du dossier
            boolean afficherStatut = dossier.getDernierStatut() != null &&
                    (dossier.getDernierStatut().equals("SELECTIONNE") ||
                            dossier.getDernierStatut().equals("VISE") ||
                            dossier.getDernierStatut().equals("VIRE") ||
                            dossier.getDernierStatut().equals("PAYE"));
            context.setVariable("afficherStatut", afficherStatut);

            // Génération du contenu HTML
            String htmlContent = templateEngine.process("email/dossier-creation-confirmation", context);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            log.info("Email envoyé à {} pour le dossier {}", toEmail, dossier.getNumeroDossier());

        } catch (MessagingException | UnsupportedEncodingException e) {
            log.error("Erreur lors de l'envoi de l'email: {}", e.getMessage());
            throw new RuntimeException("Impossible d'envoyer l'email", e);
        }
    }

    private List<ChoixEstivageEte> getChoixListFromDossier(DossierEstivageEte dossier) {
        // Logique pour récupérer les choix du dossier
        // À adapter selon votre modèle de données
        List<ChoixEstivageEte> choixList = new ArrayList<>();

        // Exemple de conversion
        if (dossier.getChoix() != null) {
            for (ChoixEstivageEte entity : dossier.getChoix()) {
                ChoixEstivageEte choix = new ChoixEstivageEte();
                choix.setNumeroPriorite(entity.getNumeroPriorite());
                choix.setStatut(entity.getStatut());

                // Gérer le centre
                if (entity.getCentre() != null) {
                    CentreEstivage centre = new CentreEstivage();
                    centre.setNom(entity.getCentre().getNom());
                    centre.setVille(entity.getCentre().getVille());
                    centre.setTypeLogement(entity.getCentre().getTypeLogement());
                    choix.setCentre(centre);
                }

                // Gérer la facture
                if (entity.getFacture() != null) {
                    Facture facture = new Facture();
                    facture.setTypeFacture(entity.getFacture().getTypeFacture());
                    facture.setMontant(entity.getFacture().getMontant());
                    choix.setFacture(facture);
                }

                choixList.add(choix);
            }
        }

        return choixList;
    }

    public void sendPaiementConfirmation(String toEmail, String toName,
                                         String numeroDossier,
                                         String idCommande,
                                         BigDecimal montant,
                                         LocalDateTime datePaiement,
                                         String typAppartement,
                                         String nomCentre,
                                         String typeLogement,
                                         String villeCentre,
                                         String periodLibelle,
                                         String dateEntree,
                                         String dateSortie,
                                         boolean serviceNettoyage,
                                         double montantNettoyage,
                                         String descriptionLogement
    ) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromUserMail, fromUser);
            helper.setTo(toEmail);
            helper.setSubject("Confirmation de paiement - " + numeroDossier);

            Context context = new Context();
            context.setVariable("nom", toName);
            context.setVariable("numeroDossier", numeroDossier);
            context.setVariable("idCommande", idCommande);
            context.setVariable("montant", montant);
            context.setVariable("datePaiement", datePaiement);
            context.setVariable("typeAppartement", typAppartement);
            context.setVariable("nomCentre", nomCentre);
            context.setVariable("typeLogement", typeLogement);
            context.setVariable("villeCentre", villeCentre);
            context.setVariable("periodeLibelle", periodLibelle);
            context.setVariable("dateEntree", dateEntree);
            context.setVariable("dateSortie", dateSortie);
            context.setVariable("serviceNettoyage", serviceNettoyage);
            context.setVariable("montantNettoyage", montantNettoyage);
            context.setVariable("descriptionLogement", descriptionLogement);
            String htmlContent = templateEngine.process("email/paiement-confirmation", context);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            log.info("Email paiement envoyé à {} pour le dossier {}", toEmail, numeroDossier);

        } catch (MessagingException | UnsupportedEncodingException e) {
            log.error("Erreur envoi email paiement: {}", e.getMessage());
            throw new RuntimeException("Impossible d'envoyer l'email de paiement", e);
        }

    }

    private static final List<String> STATUTS_RESULTAT = List.of(
            "SELECTIONNE", "REJETE_APRES_SELECTION"
    );

// ─── POINT D'ENTRÉE : appeler quand vous voulez ───────────────────────────

    public void envoyerEmailsRejet() {
        dossierRepository.findDossiersAEnvoyer(STATUTS_RESULTAT)
                .stream()
                .filter(d -> getChoixAttribue(d) == null)
                .forEach(this::envoyerEmailRejet);
    }

    public void envoyerEmailsSelection() {
        dossierRepository.findDossiersAEnvoyer(STATUTS_RESULTAT)
                .stream()
                .filter(d -> getChoixAttribue(d) != null)
                .forEach(this::envoyerEmailSelection);
    }

    public void envoyerTousLesEmails() {
        dossierRepository.findDossiersAEnvoyer(STATUTS_RESULTAT)
                .forEach(d -> {
                    if (getChoixAttribue(d) != null) envoyerEmailSelection(d);
                    else envoyerEmailRejet(d);
                });
    }

// ─── ENVOI SÉLECTION ──────────────────────────────────────────────────────

    private void envoyerEmailSelection(DossierEstivageEte dossier) {
        if (Boolean.TRUE.equals(dossier.getEmailResultatEnvoye())) {
            log.info("Email sélection déjà envoyé — dossier {}", dossier.getNumeroDossier());
            return;
        }
        try {
            ChoixEstivageEte choixAttribue = getChoixAttribue(dossier);

            boolean aUnCentre = choixAttribue.getCentre() != null;
            boolean aUneFacture = choixAttribue.getFacture() != null;

            Context context = new Context();
            context.setVariable("nom", dossier.getNomPrenom());
            context.setVariable("numeroDossier", dossier.getNumeroDossier());
            context.setVariable("score", Math.round(dossier.getScore() * 100.0) / 100.0);
            context.setVariable("annee", dossier.getAnnee());
            context.setVariable("actifRetraite", dossier.getActifRetraite());
            context.setVariable("nomCentre",
                    aUnCentre ? choixAttribue.getCentre().getNom() :
                            (aUneFacture ? choixAttribue.getFacture().getTypeFacture() + " (" + choixAttribue.getFacture().getMontant() + ") " : "")
            );
            // true  → centre assigné mais pas encore de facture → afficher les étapes
            // false → facture déjà présente → réservation déjà faite, masquer les étapes
            context.setVariable("afficherEtapesReservation", aUnCentre && !aUneFacture);

            String html = templateEngine.process("email/selection-confirmation", context);
            envoyerEmail(dossier.getEmail(),
                    "Résultat de sélection — Estivage Été " + dossier.getAnnee(),
                    html);

            marquerEnvoye(dossier);
            log.info("Email sélection envoyé → {}", dossier.getEmail());

        } catch (Exception e) {
            log.error("Échec email sélection dossier {}: {}", dossier.getNumeroDossier(), e.getMessage());
        }
    }

// ─── ENVOI REJET ──────────────────────────────────────────────────────────

    private void envoyerEmailRejet(DossierEstivageEte dossier) {
        if (Boolean.TRUE.equals(dossier.getEmailResultatEnvoye())) {
            log.info("Email rejet déjà envoyé — dossier {}", dossier.getNumeroDossier());
            return;
        }
        try {
            Context context = new Context();
            context.setVariable("nom", dossier.getNomPrenom());
            context.setVariable("numeroDossier", dossier.getNumeroDossier());
            context.setVariable("score", Math.round(dossier.getScore() * 100.0) / 100.0);
            context.setVariable("annee", dossier.getAnnee());
            context.setVariable("actifRetraite", dossier.getActifRetraite());

            String html = templateEngine.process("email/selection-rejetee", context);
            envoyerEmail(dossier.getEmail(),
                    "Résultat de sélection — Estivage Été " + dossier.getAnnee(),
                    html);

            marquerEnvoye(dossier);
            log.info("Email rejet envoyé → {}", dossier.getEmail());

        } catch (Exception e) {
            log.error("Échec email rejet dossier {}: {}", dossier.getNumeroDossier(), e.getMessage());
        }
    }

    public List<NumerotationCheckDTO> verifierToutesLesReservations() {
        List<Reservation> reservations = reservationRepository.findAllAvecRelations();
        return reservations.stream()
                .map(this::evaluer)
                .toList();
    }

    private NumerotationCheckDTO evaluer(Reservation r) {
        DossierEstivageEte dossier = r.getDossier();
        Appartement appt = r.getAppartement();
        CentreEstivage centre = (appt != null) ? appt.getCentreEstivage() : null;

        boolean dossierPaye = dossier != null && "PAYE".equals(dossier.getDernierStatut());
        boolean reservationPayee = "PAYEE".equals(r.getStatut());
        boolean centreLocation = centre != null && "Location".equalsIgnoreCase(centre.getTypeLogement());
        boolean descriptionOk = appt != null && appt.getDescription() != null
                && !appt.getDescription().trim().isEmpty();

        return new NumerotationCheckDTO(
                r.getId(),
                dossier != null ? dossier.getNumeroDossier() : "N/A",
                dossierPaye,
                reservationPayee,
                centreLocation,
                descriptionOk,
                Boolean.TRUE.equals(r.getEmailNumerotationEnvoye()),
                dossier != null ? dossier.getEmail() : null
        );
    }

    // --- Étape 2 : envoi réel, filtre en Java, PAS de requête repository séparée ---
    @Transactional
    public Map<String, Object> envoyerEmailsNumerotation() {
        List<Reservation> reservations = reservationRepository.findAllAvecRelations();

        int envoyes = 0;
        int totalEligibles = 0;
        List<String> echecs = new ArrayList<>();

        for (Reservation r : reservations) {
            NumerotationCheckDTO check = evaluer(r);
            if (!check.isEligible()) {
                continue;
            }
            totalEligibles++;

            DossierEstivageEte dossier = r.getDossier();
            try {
                envoyerEmailNumerotationLocation(r);
                r.setEmailNumerotationEnvoye(true);
                r.setDateEmailNumerotation(LocalDateTime.now());
                reservationRepository.save(r);
                envoyes++;
            } catch (Exception e) {
                log.error("Échec envoi email dossier {} : {}", dossier.getNumeroDossier(), e.getMessage());
                echecs.add(dossier.getNumeroDossier());
            }
        }

        Map<String, Object> resultat = new HashMap<>();
        resultat.put("totalEligibles", totalEligibles);
        resultat.put("envoyes", envoyes);
        resultat.put("echecs", echecs);
        return resultat;
    }

    private void envoyerEmailNumerotationLocation(Reservation r) throws MessagingException, UnsupportedEncodingException {
        DossierEstivageEte dossier = r.getDossier();
        Appartement appt = r.getAppartement();
        CentreEstivage centre = appt.getCentreEstivage();
        Periode periode = r.getPeriode();

        Context context = new Context();
        context.setVariable("nomPrenom", dossier.getNomPrenom());
        context.setVariable("numeroDossier", dossier.getNumeroDossier());
        context.setVariable("descriptionHtml", appt.getDescription());

        context.setVariable("nomCentre", centre != null ? centre.getNom() : "—");
        context.setVariable("villeCentre", centre != null ? centre.getVille() : "");

        context.setVariable("typeAppartement",
                appt.getNumeroAppartement() != null ? appt.getNumeroAppartement() : appt.getCode());

        // Adapte les noms de getters selon les champs réels de ta classe Periode
        if (periode != null) {
            context.setVariable("dateEntree",
                    periode.getDateEntree() != null
                            ? periode.getDateEntree().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                            : "—");
            context.setVariable("dateSortie",
                    periode.getDateDepart() != null
                            ? periode.getDateDepart().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                            : "—");
            context.setVariable("periodeLibelle",
                    periode.getLibelle() != null ? periode.getLibelle() : "—");
        } else {
            context.setVariable("dateEntree", "—");
            context.setVariable("dateSortie", "—");
            context.setVariable("periodeLibelle", "—");
        }

        String html = templateEngine.process("email/email-numerotation", context);

        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setTo(dossier.getEmail());
        helper.setFrom(fromUserMail, fromUser);
        helper.setSubject("Numérotation de votre appartement - Estivage " + dossier.getAnnee());
        helper.setText(html, true);

        mailSender.send(message);
    }

    public void sendPaiementConfirmationHorsEte(String toEmail, String mmeMr, String toName,
                                                String numeroDossier,
                                                String matricule,
                                                String idCommande,
                                                BigDecimal montant,
                                                LocalDateTime datePaiement,
                                                String typeAppartement,
                                                String nomCentre,
                                                String typeLogement,
                                                String villeCentre,
                                                String dateEntree,
                                                String dateSortie,
                                                boolean serviceNettoyage,
                                                double montantNettoyage
    ) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromUserMail, fromUser);
            helper.setTo(toEmail);
            helper.setSubject("Confirmation de réservation d'estivage - " + numeroDossier);

            Context context = new Context();
            context.setVariable("mmeMr", mmeMr);
            context.setVariable("nom", toName);
            context.setVariable("numeroDossier", numeroDossier);
            context.setVariable("idCommande", idCommande);
            context.setVariable("montant", montant);
            context.setVariable("datePaiement", datePaiement);
            context.setVariable("typeAppartement", typeAppartement);
            context.setVariable("nomCentre", nomCentre);
            context.setVariable("typeLogement", typeLogement);
            context.setVariable("villeCentre", villeCentre);
            context.setVariable("dateEntree", dateEntree);
            context.setVariable("dateSortie", dateSortie);
            context.setVariable("serviceNettoyage", serviceNettoyage);
            context.setVariable("montantNettoyage", montantNettoyage);

            String htmlContent = templateEngine.process("email/paiement-confirmation-hors-ete", context);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            EMAIL_LOG.info(
                    "SUCCESS | type=PAIEMENT_HORS_ETE | destinataire={} | dossier={} | matricule={} | commande={} | montant={}",
                    toEmail,
                    numeroDossier,
                    matricule,
                    idCommande,
                    montant
            );
            log.info("Email paiement hors-été envoyé à {} pour le dossier {}", toEmail, numeroDossier);

        } catch (MessagingException | UnsupportedEncodingException e) {
            log.error("Erreur envoi email paiement hors-été: {}", e.getMessage());
            throw new RuntimeException("Impossible d'envoyer l'email de paiement hors-été", e);
        }
    }
    public void sendNotificationGestionnaire(String emailGerant, String nomGerant,
                                             String centre,
                                             String numeroDossier,
                                             String nomPrenomAdherent,
                                             String matricule,
                                             String telephoneAdherent,
                                             String emailAdherent,
                                             String typeAppartement,
                                             int nbPersonnes,
                                             String dateEntree,
                                             String dateSortie,
                                             boolean serviceNettoyage
    ) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromUserMail, fromUser);
            helper.setTo(emailGerant);
            helper.setSubject("Nouvelle réservation - " + numeroDossier);

            Context context = new Context();
            context.setVariable("nomGerant", nomGerant);
            context.setVariable("centre", centre);

            context.setVariable("numeroDossier", numeroDossier);
            context.setVariable("nomPrenomAdherent", nomPrenomAdherent);
            context.setVariable("matricule", matricule);
            context.setVariable("telephoneAdherent", telephoneAdherent);
            context.setVariable("emailAdherent", emailAdherent);
            context.setVariable("typeAppartement", typeAppartement);
            context.setVariable("nbPersonnes", nbPersonnes);
            context.setVariable("dateEntree", dateEntree);
            context.setVariable("dateSortie", dateSortie);
            context.setVariable("serviceNettoyage", serviceNettoyage);

            String htmlContent = templateEngine.process("email/notification-gestionnaire-reservation", context);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            EMAIL_LOG.info(
                    "SUCCESS | type=NOTIFICATION_GESTIONNAIRE | destinataire={} | gestionnaire={} | dossier={} | matricule={}",
                    emailGerant,
                    nomGerant,
                    numeroDossier,
                    matricule
            );
            log.info("Email de notification gestionnaire envoyé à {} pour le dossier {}", emailGerant, numeroDossier);

        } catch (MessagingException | UnsupportedEncodingException e) {
            log.error("Erreur envoi email notification gestionnaire: {}", e.getMessage());
            throw new RuntimeException("Impossible d'envoyer l'email de notification au gestionnaire", e);
        }
    }
    public void sendEchecPaiementHorsEte(String toEmail, String mmeMr, String toName,
                                         String numeroDossier,
                                         String matricule,
                                         String nomCentre,
                                         String typeAppartement,
                                         String dateEntree,
                                         String dateSortie,
                                         BigDecimal montant
    ) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromUserMail, fromUser);
            helper.setTo(toEmail);
            helper.setSubject("Rejet de réservation en raison d'échec de paiement - " + numeroDossier);

            Context context = new Context();
            context.setVariable("mmeMr", mmeMr);
            context.setVariable("nom", toName);
            context.setVariable("numeroDossier", numeroDossier);
            context.setVariable("nomCentre", nomCentre);
            context.setVariable("typeAppartement", typeAppartement);
            context.setVariable("dateEntree", dateEntree);
            context.setVariable("dateSortie", dateSortie);
            context.setVariable("montant", montant);

            String htmlContent = templateEngine.process("email/paiement-echec-hors-ete", context);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            EMAIL_LOG.info(
                    "SUCCESS | type=ECHEC_PAIEMENT_HORS_ETE | destinataire={} | dossier={} | matricule={} | montant={}",
                    toEmail,
                    numeroDossier,
                    matricule,
                    montant
            );
            log.info("Email d'échec de paiement envoyé à {} pour le dossier {}", toEmail, numeroDossier);

        } catch (MessagingException | UnsupportedEncodingException e) {
            log.error("Erreur envoi email échec paiement hors-été: {}", e.getMessage());
            throw new RuntimeException("Impossible d'envoyer l'email d'échec de paiement", e);
        }
    }
// ─── UTILITAIRES ─────────────────────────────────────────────────────────

    private ChoixEstivageEte getChoixAttribue(DossierEstivageEte dossier) {
        if (dossier.getChoix() == null) return null;
        return dossier.getChoix().stream()
                .filter(c -> "ATTRIBUE".equals(c.getStatut()))
                .findFirst()
                .orElse(null);
    }

    private void marquerEnvoye(DossierEstivageEte dossier) {
        dossier.setEmailResultatEnvoye(true);
        dossier.setDateEmailResultat(LocalDateTime.now());
        dossierRepository.save(dossier);
    }

    private void envoyerEmail(String to, String subject, String htmlBody)
            throws MessagingException, UnsupportedEncodingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(fromUserMail, fromUser);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(htmlBody, true);
        mailSender.send(message);
    }
}
//    public void sendPaiementConfirmation(String toEmail, String toName,
//                                         String numeroDossier,
//                                         String idCommande,
//                                         BigDecimal montant,
//                                         LocalDateTime datePaiement) {
//        try {
//            MimeMessage message = mailSender.createMimeMessage();
//            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
//
//            helper.setFrom(fromUserMail, fromUser);
//            helper.setTo(toEmail);
//            helper.setSubject("Confirmation de paiement - " + numeroDossier);
//
//            Context context = new Context();
//            context.setVariable("nom",            toName);
//            context.setVariable("numeroDossier",  numeroDossier);
//            context.setVariable("idCommande",     idCommande);
//            context.setVariable("montant",        montant);
//            context.setVariable("datePaiement",   datePaiement);
//
//            String htmlContent = templateEngine.process("email/paiement-confirmation", context);
//            helper.setText(htmlContent, true);
//
//            mailSender.send(message);
//            log.info("Email paiement envoyé à {} pour le dossier {}", toEmail, numeroDossier);
//
//        } catch (MessagingException | UnsupportedEncodingException e) {
//            log.error("Erreur envoi email paiement: {}", e.getMessage());
//            throw new RuntimeException("Impossible d'envoyer l'email de paiement", e);
//        }
//    }
