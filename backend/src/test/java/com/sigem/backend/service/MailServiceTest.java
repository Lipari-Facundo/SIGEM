package com.sigem.backend.service;

import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MailServiceTest {

    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        usuario.setUsername("nora");
        usuario.setNombre("Nora");
        usuario.setApellido("Sosa");
        usuario.setEmail("nora@sigem.test");
        usuario.setRol(Rol.ENF);
    }

    @Test
    void sinApiKeyNoSeEnviaNadaYSeInformaComoSimulado() {
        MailService service = new MailService(RestClient.builder(), "", "sigem@ejemplo.com", "SIGEM", "http://localhost:5173");

        assertEquals(MailService.ResultadoEnvio.SIMULADO, service.enviarCredenciales(usuario, "Temporal1abc"));
    }

    @Test
    void conApiKeyEnviaLasCredencialesPorLaApiDeBrevo() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "clave-de-prueba"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("nora@sigem.test")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Temporal1abc")))
                .andRespond(withSuccess("{\"messageId\":\"1\"}", MediaType.APPLICATION_JSON));
        MailService service = new MailService(builder, "clave-de-prueba", "sigem@ejemplo.com", "SIGEM", "http://localhost:5173");

        assertEquals(MailService.ResultadoEnvio.ENVIADO, service.enviarCredenciales(usuario, "Temporal1abc"));
        servidor.verify();
    }

    @Test
    void siBrevoFallaElErrorNoSePropagaYSeInformaComoFallido() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        MailService service = new MailService(builder, "clave-mala", "sigem@ejemplo.com", "SIGEM", "http://localhost:5173");

        assertEquals(MailService.ResultadoEnvio.FALLIDO, service.enviarCredenciales(usuario, "Temporal1abc"));
    }

    @Test
    void sinApiKeyLaContrasenaTemporalNoSeEscribeEnElLogSalvoQueSeActiveParaDesarrollo() {
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(MailService.class);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender = new ch.qos.logback.core.read.ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            MailService produccion = new MailService(RestClient.builder(), "", "", "SIGEM", "http://localhost:5173");
            produccion.enviarCredenciales(usuario, "Temporal1abc");
            org.junit.jupiter.api.Assertions.assertTrue(appender.list.stream().noneMatch(e -> e.getFormattedMessage().contains("Temporal1abc")));

            MailService local = new MailService(RestClient.builder(), "", "", "SIGEM", "http://localhost:5173");
            local.setLogCredenciales(true);
            local.enviarCredenciales(usuario, "Temporal1abc");
            org.junit.jupiter.api.Assertions.assertTrue(appender.list.stream().anyMatch(e -> e.getFormattedMessage().contains("Temporal1abc")));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
