package com.sigem.backend.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MovilEtiquetaTest {

    private static Movil movil(String base, String interno, String patente) {
        Movil m = new Movil();
        m.setId(7L);
        m.setBaseOperativa(base);
        m.setNumeroInterno(interno);
        m.setPatente(patente);
        return m;
    }

    @Test
    void muestraLaBaseYElNumeroInternoSeparadosPorGuion() {
        assertEquals("Base Central - M-01", movil(" Base Central ", "M-01 ", "AB123CD").etiqueta());
    }

    @Test
    void sinBaseMuestraSoloElNumeroInterno() {
        assertEquals("M-01", movil("  ", "M-01", "AB123CD").etiqueta());
    }

    @Test
    void sinBaseNiNumeroInternoMuestraLaPatente() {
        assertEquals("AB123CD", movil(null, null, "AB123CD").etiqueta());
    }

    @Test
    void unMovilNuloNoTieneEtiqueta() {
        assertNull(Movil.etiquetaDe(null));
    }
}
