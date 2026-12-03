package com.chitgo.usuarios.dominio;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.chitgo.compartido.dominio.SolicitudInvalidaException;

/** Restaurante. Su propietario es el Gerente/Dueño (RF-29). */
@Entity
@Table(name = "local")
public class Local {

    /**
     * El rango del T de inactividad (RNF-14, decidido el 02/12): menos de 5 se vuelve molesto y más de una hora deja
     * abierta una tablet compartida mucho tiempo.
     */
    public static final int MINUTOS_MINIMOS = 5;
    public static final int MINUTOS_MAXIMOS = 60;
    public static final String MINUTOS_FUERA_DE_RANGO =
            "El tiempo de inactividad tiene que ser un número entero de 5 a 60 minutos";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long propietarioUsuarioId;

    private String nombre;

    private String direccion;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private String tokenStaff;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private String tokenPantalla = UUID.randomUUID().toString();

    private short minutosInactividadSesion = 10;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant creadoEn;

    protected Local() {
    }

    public Local(Long propietarioUsuarioId, String nombre, String direccion, String tokenStaff) {
        this.propietarioUsuarioId = propietarioUsuarioId;
        this.nombre = nombre;
        this.direccion = direccion;
        this.tokenStaff = tokenStaff;
    }

    public Long getId() {
        return id;
    }

    public Long getPropietarioUsuarioId() {
        return propietarioUsuarioId;
    }

    public String getNombre() {
        return nombre;
    }

    public String getDireccion() {
        return direccion;
    }

    public String getTokenStaff() {
        return tokenStaff;
    }

    public String getTokenPantalla() { return tokenPantalla; }

    public short getMinutosInactividadSesion() {
        return minutosInactividadSesion;
    }

    /**
     * CU-30: el Admin cambia el T del local. Vale para todos los que lo usan (Mozo, Cocina y Admin) desde su próximo
     * request, porque la renovación lee el local de la base. Caja y el Gerente/Dueño tienen su propio T.
     */
    public void cambiarMinutosInactividad(int minutos) {
        if (minutos < MINUTOS_MINIMOS || minutos > MINUTOS_MAXIMOS) {
            throw new SolicitudInvalidaException(MINUTOS_FUERA_DE_RANGO);
        }
        this.minutosInactividadSesion = (short) minutos;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }
}
