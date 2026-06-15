package com.transporte.reserva.infrastructure.adapter.out.persistence.repository;

import com.transporte.reserva.infrastructure.adapter.out.persistence.entity.ReservaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/**
 * Repositorio Spring Data JPA para ReservaEntity.
 */
@Repository
public interface ReservaJpaRepository extends JpaRepository<ReservaEntity, String> {

    List<ReservaEntity> findByFechaReser(LocalDate fechaReser);

    List<ReservaEntity> findByCodCli(String codCli);
}
