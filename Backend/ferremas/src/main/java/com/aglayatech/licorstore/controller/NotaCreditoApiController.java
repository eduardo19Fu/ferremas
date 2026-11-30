package com.aglayatech.licorstore.controller;

import com.aglayatech.licorstore.generics.ErroresHandler;
import com.aglayatech.licorstore.generics.ReglaNegocioException;
import com.aglayatech.licorstore.model.Estado;
import com.aglayatech.licorstore.model.MovimientoProducto;
import com.aglayatech.licorstore.model.NotaCredito;
import com.aglayatech.licorstore.model.DetalleNotaCredito;
import com.aglayatech.licorstore.model.Producto;
import com.aglayatech.licorstore.service.IEstadoService;
import com.aglayatech.licorstore.service.IMovimientoProductoService;
import com.aglayatech.licorstore.service.INotaCreditoService;
import com.aglayatech.licorstore.service.IProductoService;
import com.aglayatech.licorstore.service.IUsuarioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@CrossOrigin(origins = {"${ferremas.origins}"})
@RestController
@RequestMapping("/api")
public class NotaCreditoApiController {

    private final static Logger logger = LoggerFactory.getLogger(NotaCreditoApiController.class);

    @Autowired
    private INotaCreditoService notaCreditoService;

    @Autowired
    private IEstadoService estadoService;

    @Autowired
    private IUsuarioService usuarioService;

    @Autowired
    private IProductoService serviceProducto;

    @Autowired
    private IMovimientoProductoService serviceMovimiento;

    @GetMapping(value = "/notas-credito")
    public List<NotaCredito> getNotasCredito() {
        return notaCreditoService.findNotas();
    }

    @GetMapping(value = "/notas-credito/{id}")
    public ResponseEntity<?> getNotaCredito(@PathVariable("id") Integer idnota) {

        Map<String, Object> response = new HashMap<>();
        NotaCredito notaCredito = null;

        try {
            notaCredito = notaCreditoService.findNota(idnota);
        } catch(DataAccessException e) {
            logger.error("Error durante el consumo del API => {}", e.getMessage());
            response.put("mensaje", "¡Ha ocurrido un error en la base de datos!");
            response.put("error", e.getMessage().concat(": ").concat(e.getMostSpecificCause().getMessage()));
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }

        if(notaCredito == null) {
            logger.warn("No se pudo localizar la nota con ID: {}", idnota);
            response.put("mensaje", "¡La nota de credito no se encuentra registrada en la base de datos!");
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.NOT_FOUND);
        }

        return new ResponseEntity<NotaCredito>(notaCredito, HttpStatus.OK);
    }

    @GetMapping(value = "/notas-credito/activas")
    public ResponseEntity<?> getNotasCreditoActivas() {

        Map<String, Object> response = new HashMap<>();
        Estado estado = null;
        List<NotaCredito> notasCreditoActivas = new ArrayList<>();

        try{
            estado = estadoService.findById(1);
            logger.debug("Estado obtenido: {}", estado);
            notasCreditoActivas = notaCreditoService.findNotasActivas(estado);
            logger.debug("Listado de Notas de Credito activas: {}", notasCreditoActivas);
        } catch(DataAccessException e) {
            logger.error("Error durante el consumo del API => {}", e.getMessage());
            response.put("mensaje", "¡Ha ocurrido un error en la base de datos!");
            response.put("error", e.getMessage().concat(": ").concat(e.getMostSpecificCause().getMessage()));
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }

        return new ResponseEntity<List<NotaCredito>>(notasCreditoActivas, HttpStatus.OK);
    }

    /**
     * Anula una nota de credito y devuelve sus productos al inventario. El usuario que anula se toma del token,
     * no de la peticion, para que no pueda suplantarse.
     */
    @org.springframework.security.access.annotation.Secured("ROLE_ADMIN")
    @org.springframework.web.bind.annotation.PutMapping(value = "/notas-credito/{id}/anular")
    public ResponseEntity<?> anular(@PathVariable("id") Integer idnota,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt) {

        Map<String, Object> response = new HashMap<>();

        try {
            Integer idUsuario = com.aglayatech.licorstore.auth.TokenUsuario.idUsuario(jwt);
            com.aglayatech.licorstore.model.Usuario usuario = idUsuario == null ? null : usuarioService.findById(idUsuario);

            NotaCredito anulada = notaCreditoService.anular(idnota, usuario);
            logger.info("Nota de credito {} anulada por {}", idnota, usuario == null ? "desconocido" : usuario.getUsuario());

            response.put("mensaje", "¡Nota de crédito anulada!");
            response.put("notaCredito", anulada);
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.OK);
        } catch (ReglaNegocioException e) {
            response.put("mensaje", "No se pudo anular la nota de crédito");
            response.put("error", e.getMessage());
            return new ResponseEntity<Map<String, Object>>(response, e.getStatus());
        } catch (DataAccessException e) {
            logger.error("Error durante el consumo del API => {}", e.getMessage());
            response.put("mensaje", "¡Ha ocurrido un error en la base de datos!");
            response.put("error", e.getMessage().concat(": ").concat(e.getMostSpecificCause().getMessage()));
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(value = "/notas-credito")
    public ResponseEntity<?> create(@RequestBody NotaCredito notaCredito, BindingResult result) {

        Map<String, Object> response = new HashMap<>();
        NotaCredito newNotaCredito = null;

        if (result.hasErrors()) {
            return new ResponseEntity<Map<String, Object>>(ErroresHandler.bingingResultErrorsHandler(result), HttpStatus.NOT_ACCEPTABLE);
        }

        try {
            Estado estado = estadoService.findById(1);
            logger.info("Estado obtenido -> {}", estado);
            notaCredito.setEstado(estado);
            logger.info("Nota de Credito a operar -> {}", notaCredito);
            newNotaCredito = notaCreditoService.save(notaCredito);
            logger.info("Nota de credito guardada en base de datos: {}", newNotaCredito);

            // Actualiza el stock de los productos que forman parte de cada una de las lineas de la factura
            for (DetalleNotaCredito item : newNotaCredito.getItems()) {
                if (this.updateExistencias(item.getProducto(), item.getCantidad(), "nota".toUpperCase())){
                    this.movimiento(item.getProducto(), newNotaCredito, item.getCantidad(), "nota".toUpperCase());
                }
            }
        } catch(DataAccessException e) {
            logger.error("Error durante el consumo del API => {}", e.getMessage());
            response.put("mensaje", "¡Ha ocurrido un error en la base de datos!");
            response.put("error", e.getMessage().concat(": ").concat(e.getMostSpecificCause().getMessage()));
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.INTERNAL_SERVER_ERROR);
        }

        if (newNotaCredito == null) {
            logger.error("Nota de credito {}" + notaCredito + " no fue guardada en base de datos.");
            response.put("mensaje", "Nota de credito no fue creada en la base de datos.");
            return new ResponseEntity<Map<String, Object>>(response, HttpStatus.BAD_REQUEST);
        }

        response.put("mensaje", "¡Nota de crédtio guardad con éxito!");
        response.put("notaCredito", newNotaCredito);
        return new ResponseEntity<Map<String, Object>>(response, HttpStatus.CREATED);
    }

    /**
     * Método que realiza la actualización de productos dependiendo del tipo de operación que se esté realizando
     * en producción.
     * @param producto objeto del tipo Producto para realizar la operación.
     * @param cantidad variable de tipo entera que indica la cantidad de existencias del Producto a operar.
     * @param tipoMovimiento objeto de tipo String que indica el tipo de operación a realizarse
     * @return boolean
     * */
    private boolean updateExistencias(Producto producto, int cantidad, String tipoMovimiento) {
        Producto productoUpdated = new Producto();

        if (tipoMovimiento.equals("nota".toUpperCase())) {
            producto.setStock(producto.getStock() - cantidad);
        } else if (tipoMovimiento.equals("anulacion nota".toUpperCase())) {
            producto.setStock(producto.getStock() + cantidad);
        }

        productoUpdated = serviceProducto.save(producto);
        return (productoUpdated != null ? true : false);
    }

    /**
     * Método encargado de llevar a cabo el procesamiento del tipo de movimiento realizandose durante la operación de creación
     * de la nota de crédito.
     * @param producto objeto de tipo Producto
     * */
    private void movimiento(Producto producto, NotaCredito notaCredito, int cantidad, String tipoMovimiento) {

        MovimientoProducto movimiento = new MovimientoProducto();

        movimiento.setTipoMovimiento(serviceMovimiento.findTipoMovimiento(tipoMovimiento));
        movimiento.setUsuario(notaCredito.getUsuario());
        movimiento.setProducto(producto);
        movimiento.setStockInicial(producto.getStock());
        movimiento.setCantidad(cantidad);

        serviceMovimiento.save(movimiento);
    }

	private static final java.util.Map<String, String> SORT_NOTA = com.aglayatech.licorstore.generics.SortParam.keys("idNotaCredito", "cliente.nombre", "abono", "total", "restante", "usuario.usuario", "fechaCreacion", "fechaPagoLimite", "estado.estado");

	private static final java.util.Map<String, String> SORT_DETALLE_NOTA = java.util.Map.of(
			"idNotaDetalle", "idNotaDetalle", "codProducto", "p.codProducto", "nombreProducto", "p.nombre",
			"cantidad", "cantidad", "descuento", "descuento", "subTotal", "subTotal", "subTotalDescuento", "subTotalDescuento");

	/** Detalle de una nota de credito (sus productos), paginado y ordenable; lo usa el modal de detalle. */
	@org.springframework.security.access.annotation.Secured({"ROLE_ADMIN", "ROLE_COBRADOR"})
	@GetMapping("/notas-credito/{id}/detalle")
	public org.springframework.data.domain.Page<com.aglayatech.licorstore.model.dto.DetalleNotaCreditoItem> detalle(
			@PathVariable("id") Integer idNota,
			@org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") int page,
			@org.springframework.web.bind.annotation.RequestParam(defaultValue = "10") int size,
			@org.springframework.web.bind.annotation.RequestParam(required = false) String sort) {
		int pageSize = Math.min(Math.max(size, 1), 100);
		org.springframework.data.domain.Sort order = com.aglayatech.licorstore.generics.SortParam.parse(sort, SORT_DETALLE_NOTA, org.springframework.data.domain.Sort.by("idNotaDetalle").ascending(), "idNotaDetalle");
		return notaCreditoService.findDetalle(idNota, org.springframework.data.domain.PageRequest.of(Math.max(page, 0), pageSize, order));
	}

	/** Comprobante (PDF, media carta) de una nota de credito. */
	@org.springframework.security.access.annotation.Secured({"ROLE_ADMIN", "ROLE_COBRADOR"})
	@GetMapping("/notas-credito/{id}/pdf")
	public ResponseEntity<byte[]> comprobante(@PathVariable("id") Integer idNota) {
		byte[] pdf = notaCreditoService.generarComprobante(idNota);
		return ResponseEntity.ok()
				.header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "inline; filename=nota-credito-" + idNota + ".pdf")
				.contentType(org.springframework.http.MediaType.APPLICATION_PDF)
				.body(pdf);
	}

	@GetMapping("/notas-credito/paginado")
	public org.springframework.data.domain.Page<NotaCredito> paginado(@org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") int page,
			@org.springframework.web.bind.annotation.RequestParam(defaultValue = "10") int size,
			@org.springframework.web.bind.annotation.RequestParam(required = false) String search,
			@org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean activas,
			@org.springframework.web.bind.annotation.RequestParam(required = false) String sort) {
		int pageSize = Math.min(Math.max(size, 1), 100);
		org.springframework.data.domain.Sort order = com.aglayatech.licorstore.generics.SortParam.parse(sort, SORT_NOTA, org.springframework.data.domain.Sort.by("idNotaCredito").descending(), "idNotaCredito");
		org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(Math.max(page, 0), pageSize, order);
		if (activas) {
			return notaCreditoService.searchByEstado(search, estadoService.findById(1), pageable);
		}
		return notaCreditoService.search(search, pageable);
	}
}
