package com.chitgo.pedidos.infraestructura.web;

import java.util.List;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.pedidos.aplicacion.CancelarPedidoService;
import com.chitgo.pedidos.aplicacion.ConsultarEstadoDeSesionService;
import com.chitgo.pedidos.aplicacion.EnviarPedidoService;
import com.chitgo.pedidos.aplicacion.SalirDeLaMesaService;
import com.chitgo.pedidos.aplicacion.dto.EstadoDeSesionDto;
import com.chitgo.pedidos.aplicacion.dto.ItemSolicitado;
import com.chitgo.pedidos.aplicacion.dto.PedidoDto;
import com.chitgo.pedidos.aplicacion.dto.ResultadoDeEnvio;

/** HU-02. El cliente se identifica con el header X-Session-Token. Sin lógica de negocio. */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Cliente en la mesa",
        description = "Público, por el QR: la mesa, la carta, los pedidos, los avisos y las fotos de los platos.")
public class PedidoClienteController {

    private static final String TOKEN = "X-Session-Token";

    private final EnviarPedidoService enviarPedido;
    private final CancelarPedidoService cancelarPedido;
    private final ConsultarEstadoDeSesionService consultarEstado;
    private final SalirDeLaMesaService salirDeLaMesa;

    public PedidoClienteController(EnviarPedidoService enviarPedido, CancelarPedidoService cancelarPedido,
            ConsultarEstadoDeSesionService consultarEstado, SalirDeLaMesaService salirDeLaMesa) {
        this.enviarPedido = enviarPedido;
        this.cancelarPedido = cancelarPedido;
        this.consultarEstado = consultarEstado;
        this.salirDeLaMesa = salirDeLaMesa;
    }

    /** 201 si se creó, 200 si era un reintento y se devuelve el pedido que ya existía (RNF-09). */
    @PostMapping("/pedidos")
    public ResponseEntity<PedidoDto> enviar(@RequestHeader(value = TOKEN, required = false) String tokenSesion,
            @Valid @RequestBody EnviarPedidoRequest cuerpo) {
        List<ItemSolicitado> items = cuerpo.items().stream()
                .map(i -> new ItemSolicitado(i.platoId(), i.cantidad(), i.observacion()))
                .toList();
        ResultadoDeEnvio resultado = enviarPedido.enviar(tokenSesion, cuerpo.uuidCliente(), items);
        HttpStatus estado = resultado.creado() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(resultado.pedido());
    }

    @PostMapping("/pedidos/{id}/cancelar")
    public PedidoDto cancelar(@RequestHeader(value = TOKEN, required = false) String tokenSesion,
            @PathVariable("id") Long id) {
        return cancelarPedido.cancelar(tokenSesion, id);
    }

    /** "Me voy": el anfitrión le pasa la mesa a otra sesión conectada de la cuenta (ST-36). */
    @PostMapping("/sesion/salir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void salir(@RequestHeader(value = TOKEN, required = false) String tokenSesion) {
        salirDeLaMesa.salir(tokenSesion);
    }

    /** El estado completo y actual, para reconectar sin repetir eventos. */
    @GetMapping("/sesion/estado")
    public EstadoDeSesionDto estado(@RequestHeader(value = TOKEN, required = false) String tokenSesion) {
        return consultarEstado.consultar(tokenSesion);
    }
}
