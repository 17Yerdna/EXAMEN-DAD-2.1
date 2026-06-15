package com.transporte.reserva.application.service;

import com.transporte.reserva.domain.exception.BusinessException;
import com.transporte.reserva.domain.exception.ReservaNotFoundException;
import com.transporte.reserva.domain.model.Reserva;
import com.transporte.reserva.domain.ports.in.ReservaUseCase;
import com.transporte.reserva.domain.ports.out.ClienteValidatorPort;
import com.transporte.reserva.domain.ports.out.DestinoValidatorPort;
import com.transporte.reserva.domain.ports.out.ProgramacionValidatorPort;
import com.transporte.reserva.domain.ports.out.ReservaRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Implementación de los casos de uso de Reserva.
 * Coordina el dominio con los puertos de salida (persistencia y servicios externos).
 */
@Service
@Transactional
public class ReservaServiceImpl implements ReservaUseCase {

    private static final Logger log = LoggerFactory.getLogger(ReservaServiceImpl.class);

    private final ReservaRepositoryPort reservaRepositoryPort;
    private final ClienteValidatorPort clienteValidatorPort;
    private final ProgramacionValidatorPort programacionValidatorPort;
    private final DestinoValidatorPort destinoValidatorPort;

    public ReservaServiceImpl(
            ReservaRepositoryPort reservaRepositoryPort,
            ClienteValidatorPort clienteValidatorPort,
            ProgramacionValidatorPort programacionValidatorPort,
            DestinoValidatorPort destinoValidatorPort) {
        this.reservaRepositoryPort = reservaRepositoryPort;
        this.clienteValidatorPort = clienteValidatorPort;
        this.programacionValidatorPort = programacionValidatorPort;
        this.destinoValidatorPort = destinoValidatorPort;
    }

    @Override
    public Reserva crearReserva(Reserva reserva) {
        log.info("Creando reserva con número: {}", reserva.getNroReser());

        if (reservaRepositoryPort.existe(reserva.getNroReser())) {
            throw new BusinessException("Ya existe una reserva con el número: " + reserva.getNroReser());
        }

        validarReferenciasExternas(reserva);
        return reservaRepositoryPort.guardar(reserva);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Reserva> obtenerReservaPorNro(String nroReser) {
        log.debug("Buscando reserva: {}", nroReser);
        return reservaRepositoryPort.buscarPorNro(nroReser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reserva> listarTodasLasReservas() {
        log.debug("Listando todas las reservas");
        return reservaRepositoryPort.listarTodas();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reserva> listarReservasPorFecha(LocalDate fecha) {
        log.debug("Listando reservas por fecha: {}", fecha);
        return reservaRepositoryPort.listarPorFecha(fecha);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reserva> listarReservasPorCliente(String codCli) {
        log.debug("Listando reservas por cliente: {}", codCli);
        return reservaRepositoryPort.listarPorCliente(codCli);
    }

    @Override
    public Reserva actualizarReserva(Reserva reserva) {
        log.info("Actualizando reserva: {}", reserva.getNroReser());

        if (!reservaRepositoryPort.existe(reserva.getNroReser())) {
            throw new ReservaNotFoundException(reserva.getNroReser());
        }
        validarReferenciasExternas(reserva);
        return reservaRepositoryPort.guardar(reserva);
    }

    @Override
    public void eliminarReserva(String nroReser) {
        log.info("Eliminando reserva: {}", nroReser);
        if (!reservaRepositoryPort.existe(nroReser)) {
            throw new ReservaNotFoundException(nroReser);
        }
        reservaRepositoryPort.eliminar(nroReser);
    }

    /**
     * Valida las referencias externas (cliente, programación, destino) usando los puertos.
     * Lanza BusinessException si alguna referencia no existe.
     */
    private void validarReferenciasExternas(Reserva reserva) {
        if (!clienteValidatorPort.existeCliente(reserva.getCodCli())) {
            throw new BusinessException("El cliente con código " + reserva.getCodCli() + " no existe");
        }
        if (!programacionValidatorPort.existeProgramacion(reserva.getIdProg())) {
            throw new BusinessException("La programación con ID " + reserva.getIdProg() + " no existe");
        }
        if (!destinoValidatorPort.existeDestino(reserva.getCodDest())) {
            throw new BusinessException("El destino con código " + reserva.getCodDest() + " no existe");
        }
    }
}
