package com.aglayatech.licorstore.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import com.aglayatech.licorstore.generics.ReglaNegocioException;
import com.aglayatech.licorstore.model.DetalleNotaCredito;
import com.aglayatech.licorstore.model.Estado;
import com.aglayatech.licorstore.model.MovimientoProducto;
import com.aglayatech.licorstore.model.NotaCredito;
import com.aglayatech.licorstore.model.Producto;
import com.aglayatech.licorstore.repository.INotaCreditoRepository;
import com.aglayatech.licorstore.service.IEstadoService;
import com.aglayatech.licorstore.service.IMovimientoProductoService;
import com.aglayatech.licorstore.service.IProductoService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotaCreditoServiceImplTest {

	@Mock
	private INotaCreditoRepository notaCreditoRepository;
	@Mock
	private IEstadoService estadoService;
	@Mock
	private IProductoService productoService;
	@Mock
	private IMovimientoProductoService movimientoService;

	@InjectMocks
	private NotaCreditoServiceImpl service;

	private Estado activo;

	@BeforeEach
	void preparar() {
		activo = new Estado();
		activo.setIdEstado(1);
		when(estadoService.findById(1)).thenReturn(activo);
		when(notaCreditoRepository.save(any(NotaCredito.class))).thenAnswer(i -> i.getArgument(0));
		when(productoService.save(any(Producto.class))).thenAnswer(i -> i.getArgument(0));
	}

	private Producto producto(int id, int stock) {
		Producto p = new Producto();
		p.setIdProducto(id);
		p.setNombre("Producto " + id);
		p.setStock(stock);
		return p;
	}

	private DetalleNotaCredito linea(int idProducto, int cantidad) {
		Producto enPeticion = new Producto();
		enPeticion.setIdProducto(idProducto);
		enPeticion.setStock(9999); // stock desactualizado que manda el navegador: no debe usarse
		DetalleNotaCredito d = new DetalleNotaCredito();
		d.setProducto(enPeticion);
		d.setCantidad(cantidad);
		return d;
	}

	private NotaCredito nota(DetalleNotaCredito... lineas) {
		NotaCredito n = new NotaCredito();
		n.setItems(List.of(lineas));
		return n;
	}

	@Test
	void descuentaElStockDeLaBaseYRegistraElMovimientoConElStockInicial() {
		Producto enBase = producto(1, 10);
		when(productoService.findByIdForUpdate(1)).thenReturn(enBase);

		NotaCredito creada = service.crear(nota(linea(1, 4)));

		assertEquals(6, enBase.getStock());
		assertEquals(activo, creada.getEstado());
		assertEquals(enBase, creada.getItems().get(0).getProducto());
		ArgumentCaptor<MovimientoProducto> mov = ArgumentCaptor.forClass(MovimientoProducto.class);
		verify(movimientoService).save(mov.capture());
		assertEquals(10, mov.getValue().getStockInicial());
		assertEquals(4, mov.getValue().getCantidad());
	}

	@Test
	void rechazaLaNotaSiNoHayExistenciasSuficientes() {
		when(productoService.findByIdForUpdate(1)).thenReturn(producto(1, 3));

		ReglaNegocioException e = assertThrows(ReglaNegocioException.class, () -> service.crear(nota(linea(1, 4))));

		assertEquals(HttpStatus.CONFLICT, e.getStatus());
		verify(notaCreditoRepository, never()).save(any());
		verify(movimientoService, never()).save(any());
	}

	@Test
	void unProductoRepetidoEnVariasLineasAcumulaSuDescuento() {
		Producto enBase = producto(1, 10);
		when(productoService.findByIdForUpdate(1)).thenReturn(enBase);

		// 6 + 6 = 12 > 10: la segunda linea ya ve el stock descontado por la primera
		ReglaNegocioException e = assertThrows(ReglaNegocioException.class,
				() -> service.crear(nota(linea(1, 6), linea(1, 6))));

		assertEquals(HttpStatus.CONFLICT, e.getStatus());
	}

	@Test
	void rechazaNotasSinLineasOConCantidadInvalida() {
		assertEquals(HttpStatus.BAD_REQUEST,
				assertThrows(ReglaNegocioException.class, () -> service.crear(new NotaCredito())).getStatus());

		when(productoService.findByIdForUpdate(1)).thenReturn(producto(1, 10));
		assertEquals(HttpStatus.BAD_REQUEST,
				assertThrows(ReglaNegocioException.class, () -> service.crear(nota(linea(1, 0)))).getStatus());
	}

	@Test
	void rechazaUnProductoQueNoExiste() {
		when(productoService.findByIdForUpdate(7)).thenReturn(null);

		assertEquals(HttpStatus.NOT_FOUND,
				assertThrows(ReglaNegocioException.class, () -> service.crear(nota(linea(7, 1)))).getStatus());
	}
}
