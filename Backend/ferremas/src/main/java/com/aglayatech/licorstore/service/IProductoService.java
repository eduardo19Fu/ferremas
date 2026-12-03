package com.aglayatech.licorstore.service;

import java.io.FileNotFoundException;
import java.sql.SQLException;
import java.text.ParseException;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.aglayatech.licorstore.model.Estado;
import com.aglayatech.licorstore.model.Producto;

import net.sf.jasperreports.engine.JRException;

public interface IProductoService {
	
	public List<Producto> findAll();
	
	public List<Producto> findAllByEstado(Estado estado);
	
	public Page<Producto> findAll(Pageable pageable);

	public Page<Producto> search(String termino, Pageable pageable);
	
	public Producto findById(Integer idproducto);

	/** Producto bloqueado para escritura hasta el fin de la transaccion en curso (debe llamarse dentro de una). */
	public Producto findByIdForUpdate(Integer idproducto);
	
	public Producto save(Producto producto);
	
	public void delete(Integer idproducto);

	public Integer getMaxProductos();
	
	// Busqueda de Productos desde el frontend
	public List<Producto> findByName(String name);
	
	public Producto findByCodigo(String codigo);
	
	// Listado de productos caducados
	public List<Producto> findCaducados();
	
	// SERVICIOS DE REPORTES
	public String reportExpired() throws JRException, FileNotFoundException, SQLException;

	public byte[] reportInventory(String fecha) throws JRException, FileNotFoundException, SQLException, ParseException;

	public org.springframework.data.domain.Page<Producto> searchByEstado(String termino, Estado estado, org.springframework.data.domain.Pageable pageable);
}
