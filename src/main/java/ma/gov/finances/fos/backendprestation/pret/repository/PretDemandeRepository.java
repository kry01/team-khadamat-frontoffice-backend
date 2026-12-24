package ma.gov.finances.fos.backendprestation.pret.repository;

import ma.gov.finances.fos.backendprestation.pret.model.PretDemande;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PretDemandeRepository extends JpaRepository<PretDemande, Long> {
    List<PretDemande> findByMemberIdOrderByIdDesc(Long memberId);
    List<PretDemande> findByMatriculeOrderByIdDesc(Integer matricule);
    List<PretDemande> findByMemberIdAndVersionIdInOrderByIdDesc(Long memberId, Collection<Long> versionIds);
    List<PretDemande> findByVersionId(Long versionId);
    Optional<PretDemande> findByIdAndMemberId(Long id, Long memberId);
    long countByVersionIdInAndStatusNotIn(Collection<Long> versionIds, Collection<String> excludedStatuses);
    boolean existsByDossierNumberIgnoreCase(String dossierNumber);
}
