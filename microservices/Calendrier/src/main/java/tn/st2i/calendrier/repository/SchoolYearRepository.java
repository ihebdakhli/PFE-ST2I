package tn.st2i.calendrier.repository;

import java.util.Optional;

import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import tn.st2i.calendrier.entity.SchoolYear;

public interface SchoolYearRepository extends JpaRepository<SchoolYear, Long> {


    @Modifying
    @Transactional
    @Query("DELETE FROM SchoolYear")
    void deleteAllSchoolYears();

}
