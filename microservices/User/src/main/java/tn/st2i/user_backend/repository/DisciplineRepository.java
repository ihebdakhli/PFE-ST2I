package tn.st2i.user_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.st2i.user_backend.entity.Discipline;
import tn.st2i.user_backend.entity.User;

import java.util.List;

public interface DisciplineRepository extends JpaRepository<Discipline, Long> {
    List<Discipline> findAllByNiveau(String niveau);
}