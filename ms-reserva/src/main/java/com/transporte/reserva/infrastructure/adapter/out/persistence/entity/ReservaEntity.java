package com.transporte.reserva.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Entidad JPA - ReservaEntity.
 * Mapea la tabla 'reserva' con todos los índices y restricciones requeridos.
 *
 * Índices:
 * - PK: nro_reser (único)
 * - IDX_FECHA_CLIENTE: fecha_reser + cod_cli
 * - IDX_PROG_DESTINO: id_prog + cod_dest
 */
@Entity
@Table(
    name = "reserva",
    indexes = {
        @Index(name = "IDX_FECHA_CLIENTE", columnList = "fecha_reser, cod_cli"),
        @Index(name = "IDX_PROG_DESTINO", columnList = "id_prog, cod_dest")
    }
)
public class ReservaEntity {

    @Id
    @NotNull
    @Size(min = 8, max = 8)
    @Column(name = "nro_reser", length = 8, nullable = false, unique = true)
    private String nroReser;

    @NotNull
    @FutureOrPresent
    @Column(name = "fecha_reser", nullable = false)
    private LocalDate fechaReser;

    @NotNull
    @Column(name = "hora_reser", nullable = false)
    private LocalTime horaReser;

    @NotNull
    @Size(min = 5, max = 5)
    @Column(name = "cod_cli", length = 5, nullable = false)
    private String codCli;

    @NotNull
    @Column(name = "id_prog", nullable = false)
    private Integer idProg;

    @NotNull
    @Size(min = 4, max = 4)
    @Column(name = "cod_dest", length = 4, nullable = false)
    private String codDest;

    public ReservaEntity() {}

    // Getters y Setters
    public String getNroReser() { return nroReser; }
    public void setNroReser(String nroReser) { this.nroReser = nroReser; }

    public LocalDate getFechaReser() { return fechaReser; }
    public void setFechaReser(LocalDate fechaReser) { this.fechaReser = fechaReser; }

    public LocalTime getHoraReser() { return horaReser; }
    public void setHoraReser(LocalTime horaReser) { this.horaReser = horaReser; }

    public String getCodCli() { return codCli; }
    public void setCodCli(String codCli) { this.codCli = codCli; }

    public Integer getIdProg() { return idProg; }
    public void setIdProg(Integer idProg) { this.idProg = idProg; }

    public String getCodDest() { return codDest; }
    public void setCodDest(String codDest) { this.codDest = codDest; }
}
