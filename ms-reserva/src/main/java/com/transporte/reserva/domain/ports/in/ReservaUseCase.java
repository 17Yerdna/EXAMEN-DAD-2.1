package com.transporte.reserva.domain.ports.in;

import com.transporte.reserva.domain.model.Reserva;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Puerto de entrada - Define los casos de uso del sistema de reservas.
 * Esta interfaz es implementada por la capa de aplicación.
 */
public interface ReservaUseCase {

    /**
     * Crea una nueva reserva validando las reglas de negocio.
     */
    Reserva crearReserva(Reserva reserva);

    /**
     * Obtiene una reserva por su número identificador.
     */
    Optional<Reserva> obtenerReservaPorNro(String nroReser);

    /**
     * Lista todas las reservas.
     */
    List<Reserva> listarTodasLasReservas();

    /**
     * Lista reservas por fecha.
     */
    List<Reserva> listarReservasPorFecha(LocalDate fecha);

    /**
     * Lista reservas por código de cliente.
     */
    List<Reserva> listarReservasPorCliente(String codCli);

    /**
     * Actualiza una reserva existente.
     */
    Reserva actualizarReserva(Reserva reserva);

    /**
     * Elimina una reserva por su número identificador.
     */
    void eliminarReserva(String nroReser);
}
