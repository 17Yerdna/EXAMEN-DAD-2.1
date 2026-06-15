-- =====================================================================
-- SCRIPT DDL: db_reserva
-- Sistema de Gestión de Transporte Terrestre
-- Microservicio: ms-reserva
-- Base de Datos: PostgreSQL 15+
-- NOTA: Spring Boot ejecuta este script dentro de la BD indicada en
-- spring.datasource.url, por lo tanto NO se usa \c
-- =====================================================================

-- Eliminar tabla si existe (para re-ejecución)
DROP TABLE IF EXISTS reserva CASCADE;

-- =====================================================================
-- Crear tabla principal: reserva
-- =====================================================================
CREATE TABLE reserva (
    nro_reser   CHAR(8)    NOT NULL,
    fecha_reser DATE       NOT NULL,
    hora_reser  TIME       NOT NULL,
    cod_cli     CHAR(5)    NOT NULL,
    id_prog     INTEGER    NOT NULL,
    cod_dest    CHAR(4)    NOT NULL,

    -- Restricción PK
    CONSTRAINT pk_reserva PRIMARY KEY (nro_reser),

    -- Restricción de longitud (defensa en profundidad)
    CONSTRAINT chk_nro_reser_length CHECK (LENGTH(nro_reser) = 8),
    CONSTRAINT chk_cod_cli_length   CHECK (LENGTH(cod_cli)   = 5),
    CONSTRAINT chk_cod_dest_length  CHECK (LENGTH(cod_dest)  = 4),
    CONSTRAINT chk_id_prog_positive CHECK (id_prog > 0),

    -- Restricciones CHECK adicionales
    CONSTRAINT chk_fecha_reser_no_pasada CHECK (fecha_reser >= CURRENT_DATE)
);

-- =====================================================================
-- Comentarios de tabla y columnas
-- =====================================================================
COMMENT ON TABLE  reserva IS 'Tabla principal de reservas del sistema de transporte terrestre';
COMMENT ON COLUMN reserva.nro_reser   IS 'PK - Código alfanumérico único de la reserva (8 caracteres)';
COMMENT ON COLUMN reserva.fecha_reser IS 'Fecha de la reserva (no puede ser en el pasado)';
COMMENT ON COLUMN reserva.hora_reser  IS 'Hora de la reserva';
COMMENT ON COLUMN reserva.cod_cli     IS 'FK Lógica al microservicio ms-cliente (5 caracteres)';
COMMENT ON COLUMN reserva.id_prog     IS 'FK Lógica al microservicio ms-programacion';
COMMENT ON COLUMN reserva.cod_dest    IS 'FK Lógica al microservicio ms-destino (4 caracteres)';

-- =====================================================================
-- Índices
-- =====================================================================

-- Índice único en PK (creado automáticamente por CONSTRAINT pk_reserva)
-- pero lo hacemos explícito para mayor claridad
CREATE UNIQUE INDEX uq_reserva_pk ON reserva (nro_reser);

-- Índice compuesto IDX_FECHA_CLIENTE: búsqueda por fecha y cliente
CREATE INDEX idx_fecha_cliente
    ON reserva (fecha_reser, cod_cli);

-- Índice compuesto IDX_PROG_DESTINO: búsqueda por programación y destino
CREATE INDEX idx_prog_destino
    ON reserva (id_prog, cod_dest);

-- Índice adicional para mejorar JOINs por cliente
CREATE INDEX idx_reserva_cod_cli
    ON reserva (cod_cli);

-- =====================================================================
-- Datos de prueba (Opcional)
-- =====================================================================

INSERT INTO reserva (nro_reser, fecha_reser, hora_reser, cod_cli, id_prog, cod_dest) VALUES
    ('RES00001', CURRENT_DATE + INTERVAL '1 day', '08:00:00', 'C0001', 1, 'D001'),
    ('RES00002', CURRENT_DATE + INTERVAL '2 days', '10:30:00', 'C0002', 2, 'D002'),
    ('RES00003', CURRENT_DATE + INTERVAL '3 days', '14:00:00', 'C0001', 1, 'D003'),
    ('RES00004', CURRENT_DATE + INTERVAL '5 days', '16:30:00', 'C0003', 3, 'D001');

-- =====================================================================
-- Verificación final
-- =====================================================================
SELECT 'Tabla reserva creada exitosamente' AS status;
SELECT COUNT(*) AS total_reservas FROM reserva;
