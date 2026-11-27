package ma.gov.finances.fos.backendprestation.service;

import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.Adherent;
import ma.gov.finances.fos.backendprestation.model.SituationAdherent;
import ma.gov.finances.fos.backendprestation.repository.AdherentRepository;
import ma.gov.finances.fos.backendprestation.repository.SituationAdherentRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdherentServiceImpl implements AdherentService {
    private final AdherentRepository adherentRepository;
    private final SituationAdherentRepository situationAdherentRepository;

    public AdherentServiceImpl(AdherentRepository adherentRepository, SituationAdherentRepository situationAdherentRepository) {
        this.adherentRepository = adherentRepository;
        this.situationAdherentRepository = situationAdherentRepository;
    }

    @Override
    public List<Adherent> getAllAdherents() {
        return adherentRepository.findAll();
    }

    @Override
    public Adherent getAdherentById(Long id) throws ElementNotFoundException {
        return adherentRepository.findById(id)
                .orElseThrow(()-> new ElementNotFoundException("Aucun adhérent n'a été trouvé"));
    }

    @Override
    public Adherent updateAdherent(Long id, Adherent adherent) throws ElementNotFoundException {
        getAdherentById(id);
        adherent.setId(id);
        return adherentRepository.save(adherent);
    }

    @Override
    public Adherent saveAdherent(Adherent adherent) {

        return adherentRepository.save(adherent);
    }

    @Override
    public void deleteAdherentById(Long id) {
        adherentRepository.deleteById(id);
    }

    @Override
    public Adherent getAdherentByNumPpr(Integer ppr) {
        return adherentRepository.findAdherentByMatricule(ppr);
    }

    @Override
    public Adherent getAdherentByEmail(String email) {
        return adherentRepository.findAdherentByEmail(email);
    }

    public Boolean adherentAvecImpayes(Integer matricule){
        SituationAdherent situationAdherent=situationAdherentRepository.findSituationAdherentByMatricule(matricule);
        return situationAdherent.getImpayesCotisation()>0
                || situationAdherent.getImpayesPretsSurPrime()>0
                || situationAdherent.getImpayesPretSurSalaire()>0
                || situationAdherent.getReleve()>0
                || situationAdherent.getResteKaria()>0;
    }

}
