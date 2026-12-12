package com.chitgo.pedidos.infraestructura.web;

import java.util.List;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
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
    @Operation(summary = "Envía un pedido",
            description = "Público: se identifica con el X-Session-Token de su sesión en la mesa, no con la cookie "
                    + "del personal. Solo quien tiene la mesa (si no, 403). Un reintento con el mismo uuidCliente "
                    + "devuelve el mismo pedido con 200 (RNF-09). Un plato apagado o la cuenta cerrada da 409.")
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
    @Operation(summary = "Cancela un pedido que Caja todavía no aprobó",
            description = "Público: se identifica con el X-Session-Token de su sesión en la mesa, no con la cookie "
                    + "del personal. Solo cancela quien tiene la mesa (si no, 403); si ya no está pendiente, 409.")
    public PedidoDto cancelar(@RequestHeader(value = TOKEN, required = false) String tokenSesion,
            @PathVariable("id") Long id) {
        return cancelarPedido.cancelar(tokenSesion, id);
    }

    /** "Me voy": el anfitrión le pasa la mesa a otra sesión conectada de la cuenta (ST-36). */
    @PostMapping("/sesion/salir")
    @Operation(summary = "Se va de la mesa y le pasa el lugar a otra sesión",
            description = "Público: se identifica con el X-Session-Token de su sesión en la mesa, no con la cookie "
                    + "del personal. Solo quien tiene la mesa (si no, 403). Si no hay nadie más conectado o la "
                    + "cuenta está cerrada, da 409 (ST-36).")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void salir(@RequestHeader(value = TOKEN, required = false) String tokenSesion) {
        salirDeLaMesa.salir(tokenSesion);
    }

    /** El estado completo y actual, para reconectar sin repetir eventos. */
    @GetMapping("/sesion/estado")
    @Operation(summary = "Devuelve el estado completo de la sesión",
            description = "Público: se identifica con el X-Session-Token de su sesión en la mesa, no con la cookie "
                    + "del personal. La cuenta y sus pedidos, para reconectar sin repetir eventos (RNF-08).")
    public EstadoDeSesionDto estado(@RequestHeader(value = TOKEN, required = false) String tokenSesion) {
        return consultarEstado.consultar(tokenSesion);
    }
}
