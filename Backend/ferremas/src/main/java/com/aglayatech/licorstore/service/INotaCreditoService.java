package com.aglayatech.licorstore.service;

import com.aglayatech.licorstore.model.Estado;
import com.aglayatech.licorstore.model.NotaCredito;

import java.util.List;

public interface INotaCreditoService {

    public List<NotaCredito> findNotas();

    public List<NotaCredito> findNotasActivas(Estado estado);

    public NotaCredito findNota(Integer idNota);

    public NotaCredito save(NotaCredito notaCredito);

	/**
	 * Crea una nota de credito activa y descuenta del inventario las existencias de sus productos, registrando un
	 * movimiento "NOTA" por cada linea. Todo en una sola transaccion: si algo falla no queda nada guardado.
	 * El stock se lee de la base (bloqueado), no del producto que llega en la peticion.
	 *
	 * @throws com.aglayatech.licorstore.generics.ReglaNegocioException si la nota no tiene lineas validas, un producto no
	 *         existe o no hay existencias suficientes
	 */
	public NotaCredito crear(NotaCredito notaCredito);

    public void delete(Integer idNota);

	/**
	 * Anula una nota de credito: la marca como ANULADO y devuelve al inventario las existencias de sus productos,
	 * registrando un movimiento "ANULACION NOTA" por cada linea. Todo en una sola transaccion.
	 *
	 * @param usuario quien realiza la anulacion (queda en los movimientos de inventario)
	 * @throws com.aglayatech.licorstore.generics.ReglaNegocioException si la nota no existe, no esta activa o tiene abonos
	 */
	public NotaCredito anular(Integer idNota, com.aglayatech.licorstore.model.Usuario usuario);

	public org.springframework.data.domain.Page<NotaCredito> search(String termino, org.springframework.data.domain.Pageable pageable);

	/** Detalle (productos) de una nota de credito, paginado. */
	public org.springframework.data.domain.Page<com.aglayatech.licorstore.model.dto.DetalleNotaCreditoItem> findDetalle(Integer idNota, org.springframework.data.domain.Pageable pageable);

	/**
	 * Comprobante (PDF, media carta) de una nota de credito.
	 *
	 * @throws com.aglayatech.licorstore.generics.ReglaNegocioException si la nota no existe o el reporte no se pudo generar
	 */
	public byte[] generarComprobante(Integer idNota);

    public org.springframework.data.domain.Page<NotaCredito> searchByEstado(String termino, Estado estado, org.springframework.data.domain.Pageable pageable);
}
