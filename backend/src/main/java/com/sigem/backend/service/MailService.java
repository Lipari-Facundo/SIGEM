package com.sigem.backend.service;

import com.sigem.backend.model.Usuario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.Map;

/**
 * Envío de mails transaccionales por la API HTTP de Brevo (Render bloquea SMTP en el plan free).
 * Sin API key configurada (entorno local) no se envía nada y el contenido se escribe en el log.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final String URL_BREVO = "https://api.brevo.com/v3/smtp/email";

    public enum ResultadoEnvio { ENVIADO, SIMULADO, FALLIDO }

    private final RestClient restClient;
    private final String apiKey;
    private final String remitente;
    private final String nombreRemitente;
    private final String urlApp;

    public MailService(RestClient.Builder builder,
                       @Value("${sigem.mail.brevo-api-key:}") String apiKey,
                       @Value("${sigem.mail.from:}") String remitente,
                       @Value("${sigem.mail.from-nombre:SIGEM}") String nombreRemitente,
                       @Value("${sigem.app.url:http://localhost:5173}") String urlApp) {
        this.restClient = builder.build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.remitente = remitente == null ? "" : remitente.trim();
        this.nombreRemitente = nombreRemitente;
        this.urlApp = urlApp;
    }

    public boolean envioConfigurado() {
        return !apiKey.isEmpty() && !remitente.isEmpty();
    }

    /** Envía usuario y contraseña temporal. Nunca lanza excepción: el alta del usuario no depende del mail. */
    public ResultadoEnvio enviarCredenciales(Usuario usuario, String passwordTemporal) {
        String asunto = "SIGEM: tus datos de acceso";
        String nombre = (usuario.getNombre() == null ? "" : usuario.getNombre()).trim();
        String texto = """
                Hola %s:

                Se creó tu usuario en SIGEM.
                Usuario: %s
                Contraseña temporal: %s

                Ingresá en %s. En el primer ingreso vas a tener que elegir una contraseña nueva.
                Si no esperabas este mail, avisá al administrador del sistema.
                """.formatted(nombre, usuario.getUsername(), passwordTemporal, urlApp);

        if (!envioConfigurado()) {
            // Solo en entornos sin Brevo (desarrollo local): permite entrar con el usuario creado.
            log.warn("Mail NO enviado (falta SIGEM_BREVO_API_KEY o SIGEM_MAIL_FROM). Credenciales para {} <{}>: contraseña temporal {}",
                    usuario.getUsername(), usuario.getEmail(), passwordTemporal);
            return ResultadoEnvio.SIMULADO;
        }

        String html = """
                <p>Hola %s:</p>
                <p>Se creó tu usuario en <strong>SIGEM</strong>.</p>
                <p>Usuario: <strong>%s</strong><br>Contraseña temporal: <strong>%s</strong></p>
                <p>Ingresá en <a href="%s">%s</a>. En el primer ingreso vas a tener que elegir una contraseña nueva.</p>
                <p style="color:#666">Si no esperabas este mail, avisá al administrador del sistema.</p>
                """.formatted(HtmlUtils.htmlEscape(nombre), HtmlUtils.htmlEscape(usuario.getUsername()),
                HtmlUtils.htmlEscape(passwordTemporal), HtmlUtils.htmlEscape(urlApp), HtmlUtils.htmlEscape(urlApp));

        Map<String, Object> cuerpo = Map.of(
                "sender", Map.of("name", nombreRemitente, "email", remitente),
                "to", List.of(Map.of("email", usuario.getEmail(), "name", (nombre + " " + (usuario.getApellido() == null ? "" : usuario.getApellido())).trim())),
                "subject", asunto,
                "htmlContent", html,
                "textContent", texto);
        try {
            restClient.post()
                    .uri(URL_BREVO)
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(cuerpo)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Mail de credenciales enviado a {}", usuario.getEmail());
            return ResultadoEnvio.ENVIADO;
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el mail de credenciales a {}: {}", usuario.getEmail(), e.getMessage());
            return ResultadoEnvio.FALLIDO;
        }
    }
}
