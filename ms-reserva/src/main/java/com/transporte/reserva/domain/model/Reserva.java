package com.transporte.reserva.domain.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Entidad de dominio Reserva - Inmutable.
 * Contiene la lógica de negocio intrínseca sin dependencias de frameworks.
 */
public final class Reserva {

    private final String nroReser;
    private final LocalDate fechaReser;
    private final LocalTime horaReser;
    private final String codCli;
    private final Integer idProg;
    private final String codDest;

    private Reserva(Builder builder) {
        this.nroReser = builder.nroReser;
        this.fechaReser = builder.fechaReser;
        this.horaReser = builder.horaReser;
        this.codCli = builder.codCli;
        this.idProg = builder.idProg;
        this.codDest = builder.codDest;
        validate();
    }

    /**
     * Validaciones de dominio - invariantes del negocio.
     */
    private void validate() {
        Objects.requireNonNull(nroReser, "El número de reserva no puede ser nulo");
        Objects.requireNonNull(fechaReser, "La fecha de reserva no puede ser nula");
        Objects.requireNonNull(horaReser, "La hora de reserva no puede ser nula");
        Objects.requireNonNull(codCli, "El código de cliente no puede ser nulo");
        Objects.requireNonNull(idProg, "El ID de programación no puede ser nulo");
        Objects.requireNonNull(codDest, "El código de destino no puede ser nulo");

        if (nroReser.length() != 8) {
            throw new IllegalArgumentException("El número de reserva debe tener exactamente 8 caracteres");
        }
        if (codCli.length() != 5) {
            throw new IllegalArgumentException("El código de cliente debe tener exactamente 5 caracteres");
        }
        if (codDest.length() != 4) {
            throw new IllegalArgumentException("El código de destino debe tener exactamente 4 caracteres");
        }
        if (fechaReser.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha de reserva no puede ser en el pasado");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String nroReser;
        private LocalDate fechaReser;
        private LocalTime horaReser;
        private String codCli;
        private Integer idProg;
        private String codDest;

        public Builder nroReser(String nroReser) { this.nroReser = nroReser; return this; }
        public Builder fechaReser(LocalDate fechaReser) { this.fechaReser = fechaReser; return this; }
        public Builder horaReser(LocalTime horaReser) { this.horaReser = horaReser; return this; }
        public Builder codCli(String codCli) { this.codCli = codCli; return this; }
        public Builder idProg(Integer idProg) { this.idProg = idProg; return this; }
        public Builder codDest(String codDest) { this.codDest = codDest; return this; }

        public Reserva build() {
            return new Reserva(this);
        }
    }

    // Getters
    public String getNroReser() { return nroReser; }
    public LocalDate getFechaReser() { return fechaReser; }
    public LocalTime getHoraReser() { return horaReser; }
    public String getCodCli() { return codCli; }
    public Integer getIdProg() { return idProg; }
    public String getCodDest() { return codDest; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Reserva reserva = (Reserva) o;
        return Objects.equals(nroReser, reserva.nroReser);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nroReser);
    }
}
