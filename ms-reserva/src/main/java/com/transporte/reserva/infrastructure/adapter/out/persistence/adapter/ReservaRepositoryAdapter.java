package com.transporte.reserva.infrastructure.adapter.out.persistence.adapter;

import com.transporte.reserva.domain.model.Reserva;
import com.transporte.reserva.domain.ports.out.ReservaRepositoryPort;
import com.transporte.reserva.infrastructure.adapter.out.persistence.entity.ReservaEntity;
import com.transporte.reserva.infrastructure.adapter.out.persistence.repository.ReservaJpaRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Adaptador de persistencia - Implementa el puerto ReservaRepositoryPort.
 * Convierte entre la entidad JPA y el modelo de dominio.
 */
@Component
public class ReservaRepositoryAdapter implements ReservaRepositoryPort {

    private final ReservaJpaRepository jpaRepository;

    public ReservaRepositoryAdapter(ReservaJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Reserva guardar(Reserva reserva) {
        ReservaEntity entity = toEntity(reserva);
        ReservaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<Reserva> buscarPorNro(String nroReser) {
        return jpaRepository.findById(nroReser).map(this::toDomain);
    }

    @Override
    public List<Reserva> listarTodas() {
        return jpaRepository.findAll().stream().map(this::toDomain).toList();
    }

    @Override
    public List<Reserva> listarPorFecha(LocalDate fecha) {
        return jpaRepository.findByFechaReser(fecha).stream().map(this::toDomain).toList();
    }

    @Override
    public List<Reserva> listarPorCliente(String codCli) {
        return jpaRepository.findByCodCli(codCli).stream().map(this::toDomain).toList();
    }

    @Override
    public void eliminar(String nroReser) {
        jpaRepository.deleteById(nroReser);
    }

    @Override
    public boolean existe(String nroReser) {
        return jpaRepository.existsById(nroReser);
    }

    // Mappers
    private ReservaEntity toEntity(Reserva reserva) {
        ReservaEntity entity = new ReservaEntity();
        entity.setNroReser(reserva.getNroReser());
        entity.setFechaReser(reserva.getFechaReser());
        entity.setHoraReser(reserva.getHoraReser());
        entity.setCodCli(reserva.getCodCli());
        entity.setIdProg(reserva.getIdProg());
        entity.setCodDest(reserva.getCodDest());
        return entity;
    }

    private Reserva toDomain(ReservaEntity entity) {
        return Reserva.builder()
            .nroReser(entity.getNroReser())
            .fechaReser(entity.getFechaReser())
            .horaReser(entity.getHoraReser())
            .codCli(entity.getCodCli())
            .idProg(entity.getIdProg())
            .codDest(entity.getCodDest())
            .build();
    }
}
