-- ============================================================================
-- DESPLIEGUE A PRODUCCION: modulo de proformas
-- Motor destino: MariaDB 10.4 (tambien valido en MySQL 8 salvo los IF NOT EXISTS del ALTER).
-- Contiene SOLO lo que prod no tiene respecto a la base local:
--   1) tabla proformas
--   2) tabla proformas_detalle
--   3) columna facturas.id_proforma_origen (+ indice y FK)
-- Las tablas y la columna usan IF NOT EXISTS, pero la FK del ALTER no: si el
-- ALTER ya se aplico, quitar la linea ADD CONSTRAINT antes de volver a correrlo.
-- Antes de correrlo: respaldar la tabla facturas.
-- ============================================================================

CREATE TABLE IF NOT EXISTS `proformas` (
  `id_proforma`   bigint(20)    NOT NULL AUTO_INCREMENT,
  `no_proforma`   bigint(20)    DEFAULT NULL,
  `total`         decimal(10,2) NOT NULL DEFAULT 0.00,
  `fecha_emision` timestamp     NULL DEFAULT current_timestamp(),
  `id_usuario`    int(11)       DEFAULT NULL,
  `id_estado`     int(11)       DEFAULT NULL,
  `id_cliente`    int(11)       DEFAULT NULL,
  PRIMARY KEY (`id_proforma`),
  UNIQUE KEY `uq_proformas_no_proforma` (`no_proforma`),
  KEY `idx_proformas_fecha` (`fecha_emision`),
  KEY `idx_proformas_usuario` (`id_usuario`),
  KEY `idx_proformas_estado` (`id_estado`),
  KEY `idx_proformas_cliente` (`id_cliente`),
  CONSTRAINT `fk_proformas_cliente` FOREIGN KEY (`id_cliente`) REFERENCES `clientes` (`id_cliente`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_proformas_estado`  FOREIGN KEY (`id_estado`)  REFERENCES `estados` (`id_estado`)   ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_proformas_usuario` FOREIGN KEY (`id_usuario`) REFERENCES `usuarios` (`id_usuario`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `proformas_detalle` (
  `id_detalle`          bigint(20)    NOT NULL AUTO_INCREMENT,
  `id_proforma`         bigint(20)    DEFAULT NULL,
  `id_producto`         int(11)       DEFAULT NULL,
  `cantidad`            int(11)       NOT NULL,
  `precio_unitario`     decimal(10,2) DEFAULT NULL,
  `descuento`           float         NOT NULL DEFAULT 0,
  `sub_total`           decimal(10,2) NOT NULL DEFAULT 0.00,
  `sub_total_descuento` decimal(10,2) NOT NULL DEFAULT 0.00,
  PRIMARY KEY (`id_detalle`),
  KEY `idx_proformas_detalle_proforma` (`id_proforma`),
  KEY `idx_proformas_detalle_producto` (`id_producto`),
  CONSTRAINT `fk_proformas_detalle_producto` FOREIGN KEY (`id_producto`) REFERENCES `productos` (`id_producto`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_proformas_detalle_proforma` FOREIGN KEY (`id_proforma`) REFERENCES `proformas` (`id_proforma`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- Proforma que origino cada factura (NULL en ventas directas).
ALTER TABLE `facturas`
  ADD COLUMN IF NOT EXISTS `id_proforma_origen` bigint(20) DEFAULT NULL,
  ADD KEY IF NOT EXISTS `idx_facturas_proforma_origen` (`id_proforma_origen`),
  ADD CONSTRAINT `fk_facturas_proforma_origen` FOREIGN KEY (`id_proforma_origen`) REFERENCES `proformas` (`id_proforma`) ON DELETE SET NULL ON UPDATE CASCADE;

-- Verificacion: debe devolver 1 fila por cada objeto.
SELECT 'proformas' AS objeto, COUNT(*) AS existe FROM information_schema.TABLES  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'proformas'
UNION ALL SELECT 'proformas_detalle', COUNT(*) FROM information_schema.TABLES  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'proformas_detalle'
UNION ALL SELECT 'facturas.id_proforma_origen', COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'facturas' AND COLUMN_NAME = 'id_proforma_origen'
UNION ALL SELECT 'estado ACTIVO en estados', COUNT(*) FROM estados WHERE estado = 'ACTIVO';
