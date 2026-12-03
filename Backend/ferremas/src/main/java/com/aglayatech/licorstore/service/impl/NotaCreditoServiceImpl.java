package com.aglayatech.licorstore.service.impl;

import com.aglayatech.licorstore.model.Estado;
import com.aglayatech.licorstore.model.NotaCredito;
import com.aglayatech.licorstore.repository.INotaCreditoRepository;
import com.aglayatech.licorstore.service.INotaCreditoService;
import com.aglayatech.licorstore.generics.ReglaNegocioException;
import com.aglayatech.licorstore.model.DetalleNotaCredito;
import com.aglayatech.licorstore.model.MovimientoProducto;
import com.aglayatech.licorstore.model.Producto;
import com.aglayatech.licorstore.model.Usuario;
import com.aglayatech.licorstore.service.IEstadoService;
import com.aglayatech.licorstore.service.IMovimientoProductoService;
import com.aglayatech.licorstore.service.IProductoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotaCreditoServiceImpl implements INotaCreditoService {

    @Autowired
    private INotaCreditoRepository notaCreditoRepository;

    @Autowired
    private javax.sql.DataSource dataSource;

    @Autowired
    private IEstadoService estadoService;

    @Autowired
    private IProductoService productoService;

    @Autowired
    private IMovimientoProductoService movimientoService;

    @Override
    public List<NotaCredito> findNotas() {
        return notaCreditoRepository.findAll();
    }

    @Override
    public List<NotaCredito> findNotasActivas(Estado estado) {
        return notaCreditoRepository.findNotasByEstado(estado);
    }

    @Override
    public NotaCredito findNota(Integer idNota) {
        return notaCreditoRepository.findById(idNota).orElse(null);
    }

    @Override
    public NotaCredito save(NotaCredito notaCredito) {
        return notaCreditoRepository.save(notaCredito);
    }

    @Override
    @Transactional
    public NotaCredito crear(NotaCredito nota) {
        if (nota.getItems() == null || nota.getItems().isEmpty()) {
            throw new ReglaNegocioException(HttpStatus.BAD_REQUEST, "La nota de crédito debe tener al menos un producto.");
        }
        Estado activo = estadoService.findById(1);
        if (activo == null) {
            throw new ReglaNegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "El estado ACTIVO no está configurado en el sistema.");
        }

        // valida y descuenta antes de guardar; un producto repetido en varias lineas acumula sobre el mismo registro bloqueado
        for (DetalleNotaCredito item : nota.getItems()) {
            if (item.getProducto() == null || item.getProducto().getIdProducto() == null) {
                throw new ReglaNegocioException(HttpStatus.BAD_REQUEST, "Hay una línea sin producto.");
            }
            if (item.getCantidad() <= 0) {
                throw new ReglaNegocioException(HttpStatus.BAD_REQUEST, "La cantidad de cada producto debe ser mayor a cero.");
            }
            Producto producto = productoService.findByIdForUpdate(item.getProducto().getIdProducto());
            if (producto == null) {
                throw new ReglaNegocioException(HttpStatus.NOT_FOUND, "Uno de los productos de la nota ya no existe.");
            }
            if (producto.getStock() < item.getCantidad()) {
                throw new ReglaNegocioException(HttpStatus.CONFLICT, "Stock insuficiente de \"" + producto.getNombre()
                        + "\": disponible " + producto.getStock() + ", solicitado " + item.getCantidad() + ".");
            }
            item.setProducto(producto);

            // el stock se descuenta ya para que las lineas siguientes del mismo producto lo vean actualizado
            MovimientoProducto movimiento = new MovimientoProducto();
            movimiento.setTipoMovimiento(movimientoService.findTipoMovimiento("NOTA"));
            movimiento.setUsuario(nota.getUsuario());
            movimiento.setProducto(producto);
            movimiento.setStockInicial(producto.getStock());
            movimiento.setCantidad(item.getCantidad());
            movimientoService.save(movimiento);

            producto.setStock(producto.getStock() - item.getCantidad());
            productoService.save(producto);
        }

        nota.setEstado(activo);
        return notaCreditoRepository.save(nota);
    }

    @Override
    @Transactional
    public NotaCredito anular(Integer idNota, Usuario usuario) {
        NotaCredito nota = notaCreditoRepository.findById(idNota)
                .orElseThrow(() -> new ReglaNegocioException(HttpStatus.NOT_FOUND, "La nota de crédito no se encuentra registrada."));

        Estado anulado = estadoService.findByEstado("ANULADO");
        if (anulado == null) {
            throw new ReglaNegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "El estado ANULADO no está configurado en el sistema.");
        }
        if (nota.getEstado() != null && nota.getEstado().getIdEstado().equals(anulado.getIdEstado())) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "La nota de crédito ya está anulada.");
        }
        if (nota.getEstado() == null || nota.getEstado().getIdEstado() != 1) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "Solo se pueden anular notas de crédito activas.");
        }
        if (nota.getAbono() != null && nota.getAbono() > 0) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT,
                    "La nota tiene abonos registrados (Q" + String.format("%.2f", nota.getAbono()) + ") y no puede anularse.");
        }

        // las existencias vuelven al inventario (la creacion de la nota las habia descontado)
        for (DetalleNotaCredito item : nota.getItems()) {
            Producto producto = item.getProducto();
            if (producto == null) {
                continue;                                   // linea sin producto asociado: no hay inventario que restituir
            }
            producto.setStock(producto.getStock() + item.getCantidad());
            productoService.save(producto);

            MovimientoProducto movimiento = new MovimientoProducto();
            movimiento.setTipoMovimiento(movimientoService.findTipoMovimiento("ANULACION NOTA"));
            movimiento.setUsuario(usuario);
            movimiento.setProducto(producto);
            movimiento.setStockInicial(producto.getStock());
            movimiento.setCantidad(item.getCantidad());
            movimientoService.save(movimiento);
        }

        nota.setEstado(anulado);
        return notaCreditoRepository.save(nota);
    }

    @Override
    public void delete(Integer idNota) {
        notaCreditoRepository.deleteById(idNota);
    }

	@Override
	public org.springframework.data.domain.Page<com.aglayatech.licorstore.model.dto.DetalleNotaCreditoItem> findDetalle(Integer idNota, org.springframework.data.domain.Pageable pageable) {
		return notaCreditoRepository.findDetalle(idNota, pageable);
	}

	@Override
	public org.springframework.data.domain.Page<NotaCredito> search(String termino, org.springframework.data.domain.Pageable pageable) {
		if (termino == null || termino.trim().isEmpty()) {
			return notaCreditoRepository.findAll(pageable);
		}
		String t = termino.trim();
		return notaCreditoRepository.findByClienteNombreContainingIgnoreCase(t, pageable);
	}

	@Override
	public org.springframework.data.domain.Page<NotaCredito> searchByEstado(String termino, Estado estado, org.springframework.data.domain.Pageable pageable) {
		return notaCreditoRepository.searchByEstado(termino == null ? "" : termino.trim(), estado, pageable);
	}

	@Override
	public byte[] generarComprobante(Integer idNota) {
		if (!notaCreditoRepository.existsById(idNota)) {
			throw new ReglaNegocioException(HttpStatus.NOT_FOUND, "La nota de crédito no se encuentra registrada.");
		}
		java.util.Map<String, Object> params = new java.util.HashMap<>();
		params.put("ID_NOTA_CREDITO", idNota);
		try (java.sql.Connection con = dataSource.getConnection();
				java.io.InputStream plantilla = getClass().getResourceAsStream("/reports/rpt_nota_credito.jrxml")) {
			net.sf.jasperreports.engine.JasperReport reporte = net.sf.jasperreports.engine.JasperCompileManager.compileReport(plantilla);
			net.sf.jasperreports.engine.JasperPrint impresion = net.sf.jasperreports.engine.JasperFillManager.fillReport(reporte, params, con);
			return net.sf.jasperreports.engine.JasperExportManager.exportReportToPdf(impresion);
		} catch (Exception e) {
			throw new ReglaNegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo generar el comprobante de la nota de crédito: " + e.getMessage());
		}
	}
}
