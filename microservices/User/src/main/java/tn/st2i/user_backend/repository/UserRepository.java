package tn.st2i.user_backend.repository;

import tn.st2i.user_backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    @Query("SELECT u FROM User u JOIN FETCH u.role r JOIN FETCH r.permissions WHERE u.email = :email")
    Optional<User> findByEmail(@Param("email") String email);
    List<User> findByEtablissementIdAndRole_Name(Long etablissementId, String roleName);
    boolean existsByEmail(String email);
    @Query("SELECT u FROM User u " +
            "WHERE u.discipline.id = :disciplineId " +
            "AND u.etablissement.id = :etablissementId " +
            "AND u.role.name = 'ENSEIGNANT'")
    List<User> findTeachersByDisciplineAndEtablissement(
            @Param("disciplineId") Long disciplineId,
            @Param("etablissementId") Long etablissementId
    );
    @Query("SELECT u FROM User u " +
            "WHERE u.discipline.id = :disciplineId " +
            "AND u.etablissement.id = :etablissementId " +
            "AND u.role.name = 'ENSEIGNANT' " +
            "AND (u.disponibleMatin = true OR u.disponibleApresMidi = true)")
    List<User> findEligibleTeachersByDisciplineAndEtablissement(
            @Param("disciplineId") Long disciplineId,
            @Param("etablissementId") Long etablissementId
    );
    List<User> findByClasse_Id(Long classeId);
    List<User> findByEtablissement_IdAndRole_Name(Long etablissementId, String roleName);
    List<User> findByRole_NameIgnoreCase(String roleName);
    List<User> findByDisciplineId(Long disciplineId);
    List<User> findByDiscipline_IdAndRegion_Id(Long disciplineId, Long regionId);

    List<User> findAllByRegion_Id(Long regionId);
}