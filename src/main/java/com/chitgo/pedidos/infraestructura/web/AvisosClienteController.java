package com.chitgo.pedidos.infraestructura.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.chitgo.pedidos.aplicacion.AvisosClienteService;
import com.chitgo.pedidos.aplicacion.dto.AvisoDto;

@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Cliente en la mesa",
        description = "Público, por el QR: la mesa, la carta, los pedidos, los avisos y las fotos de los platos.")
public class AvisosClienteController {
    private final AvisosClienteService servicio;

    public AvisosClienteController(AvisosClienteService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/avisos/llamar-mozo")
    @Operation(summary = "Llama al mozo a la mesa",
            description = "Público: se identifica con el X-Session-Token de su sesión en la mesa, no con la cookie "
                    + "del personal. Lo puede hacer cualquier comensal. Si ya hay un llamado pendiente o la cuenta "
                    + "está cerrada, da 409.")
    @ResponseStatus(HttpStatus.CREATED)
    public AvisoDto llamar(@RequestHeader(value = "X-Session-Token", required = false) String token) {
        return servicio.llamarMozo(token);
    }

    @PostMapping("/cuenta/solicitar")
    @Operation(summary = "Pide la cuenta",
            description = "Público: se identifica con el X-Session-Token de su sesión en la mesa, no con la cookie "
                    + "del personal. Solo quien tiene la mesa (si no, 403). Con pedidos sin servir o la cuenta "
                    + "cerrada, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void solicitar(@RequestHeader(value = "X-Session-Token", required = false) String token) {
        servicio.solicitarCuenta(token);
    }
}
