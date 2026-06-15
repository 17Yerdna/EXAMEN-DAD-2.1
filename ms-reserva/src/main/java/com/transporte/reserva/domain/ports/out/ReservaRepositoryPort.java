package com.transporte.reserva.domain.ports.out;

import com.transporte.reserva.domain.model.Reserva;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Puerto de salida - Define el contrato de persistencia.
 * La capa de infraestructura implementa esta interfaz (RepositoryAdapter).
 */
public interface ReservaRepositoryPort {

    /**
     * Persiste o actualiza una reserva.
     */
    Reserva guardar(Reserva reserva);

    /**
     * Busca una reserva por su número.
     */
    Optional<Reserva> buscarPorNro(String nroReser);

    /**
     * Lista todas las reservas.
     */
    List<Reserva> listarTodas();

    /**
     * Lista reservas por fecha.
     */
    List<Reserva> listarPorFecha(LocalDate fecha);

    /**
     * Lista reservas por cliente.
     */
    List<Reserva> listarPorCliente(String codCli);

    /**
     * Elimina una reserva por número.
     */
    void eliminar(String nroReser);

    /**
     * Verifica si existe una reserva por número.
     */
    boolean existe(String nroReser);
}
