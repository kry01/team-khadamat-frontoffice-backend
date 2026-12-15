package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.model.Devise;
import ma.gov.finances.fos.backendprestation.repository.DeviseRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * S'assure qu'au démarrage de l'application, MAD est toujours présent en base
 * avec un taux de change de 1 (référence) et est marqué comme devise par défaut.
 * N'écrase jamais les autres devises déjà enregistrées.
 */
@Component
public class DeviseDataInitializer implements CommandLineRunner {

    private static final String CODE_MAD = "MAD";

    private final DeviseRepository deviseRepository;

    public DeviseDataInitializer(DeviseRepository deviseRepository) {
        this.deviseRepository = deviseRepository;
    }

    @Override
    public void run(String... args) {
        Devise mad = deviseRepository.findByCodeIgnoreCase(CODE_MAD).orElse(null);

        if (mad == null) {
            mad = new Devise(CODE_MAD, "Dirham marocain", 1.0, true);
            deviseRepository.save(mad);
            return;
        }

        boolean modifie = false;
        if (mad.getTauxChange() != 1.0) {
            mad.setTauxChange(1.0);
            modifie = true;
        }
        if (!mad.isParDefaut()) {
            // S'assure qu'aucune autre devise ne reste marquée par défaut.
            deviseRepository.findByParDefautTrue().ifPresent(autre -> {
                if (!autre.getCode().equalsIgnoreCase(CODE_MAD)) {
                    autre.setParDefaut(false);
                    deviseRepository.save(autre);
                }
            });
            mad.setParDefaut(true);
            modifie = true;
        }
        if (modifie) {
            deviseRepository.save(mad);
        }
    }
}
