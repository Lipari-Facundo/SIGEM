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
    private boolean logCredenciales = false;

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

    /** Solo para desarrollo local sin Brevo: escribe la contraseña temporal en el log. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setLogCredenciales(@Value("${sigem.mail.log-credenciales:false}") boolean logCredenciales) {
        this.logCredenciales = logCredenciales;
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
            if (logCredenciales) {
                // Solo desarrollo local (SIGEM_MAIL_LOG_CREDENCIALES=true, lo activa run-local-docker.ps1).
                log.warn("Mail NO enviado (Brevo sin configurar). Credenciales para {} <{}>: contraseña temporal {}",
                        usuario.getUsername(), usuario.getEmail(), passwordTemporal);
            } else {
                // Nunca escribir la contraseña en el log de producción.
                log.error("Mail de credenciales NO enviado a {}: falta configurar SIGEM_BREVO_API_KEY y/o SIGEM_MAIL_FROM",
                        usuario.getEmail());
            }
            return ResultadoEnvio.SIMULADO;
        }

        String html = encabezadoHtml() + """
                <p>Hola %s:</p>
                <p>Se creó tu usuario en <strong>SIGEM</strong>.</p>
                <p>Usuario: <strong>%s</strong><br>Contraseña temporal: <strong>%s</strong></p>
                <p>Ingresá en <a href="%s">%s</a>. En el primer ingreso vas a tener que elegir una contraseña nueva.</p>
                <p style="color:#666">Si no esperabas este mail, avisá al administrador del sistema.</p>
                """.formatted(HtmlUtils.htmlEscape(nombre), HtmlUtils.htmlEscape(usuario.getUsername()),
                HtmlUtils.htmlEscape(passwordTemporal), HtmlUtils.htmlEscape(urlApp), HtmlUtils.htmlEscape(urlApp));
        return enviar(usuario, asunto, html, texto, "credenciales");
    }

    /** Mail con el enlace para restablecer la contraseña (vence en 30 minutos). */
    public ResultadoEnvio enviarRecuperacion(Usuario usuario, String token) {
        String enlace = urlApp.replaceAll("/+$", "") + "/restablecer-password?token=" + token;
        String nombre = (usuario.getNombre() == null ? "" : usuario.getNombre()).trim();
        String asunto = "SIGEM: restablecer tu contraseña";
        String texto = """
                Hola %s:

                Pediste restablecer la contraseña de tu usuario %s en SIGEM.
                Abrí este enlace (vence en 30 minutos y sirve una sola vez):
                %s

                Si no lo pediste, ignorá este mail: tu contraseña actual sigue funcionando.
                """.formatted(nombre, usuario.getUsername(), enlace);

        if (!envioConfigurado()) {
            if (logCredenciales) {
                // Solo desarrollo local: el enlace equivale a una credencial.
                log.warn("Mail NO enviado (Brevo sin configurar). Enlace de recuperación para {}: {}",
                        usuario.getUsername(), enlace);
            } else {
                log.error("Mail de recuperación NO enviado a {}: falta configurar SIGEM_BREVO_API_KEY y/o SIGEM_MAIL_FROM",
                        usuario.getEmail());
            }
            return ResultadoEnvio.SIMULADO;
        }

        String html = encabezadoHtml() + """
                <p>Hola %s:</p>
                <p>Pediste restablecer la contraseña de tu usuario <strong>%s</strong> en SIGEM.</p>
                <p><a href="%s" style="display:inline-block;padding:10px 18px;background:#117d79;color:#fff;border-radius:6px;text-decoration:none">Elegir una contraseña nueva</a></p>
                <p style="color:#666">El enlace vence en 30 minutos y sirve una sola vez. Si no lo pediste, ignorá este mail: tu contraseña actual sigue funcionando.</p>
                """.formatted(HtmlUtils.htmlEscape(nombre), HtmlUtils.htmlEscape(usuario.getUsername()),
                HtmlUtils.htmlEscape(enlace));
        return enviar(usuario, asunto, html, texto, "recuperación");
    }

    /** Logo y nombre de la app arriba de cada mail. */
    private String encabezadoHtml() {
        String logo = HtmlUtils.htmlEscape(urlApp.replaceAll("/+$", "") + "/favicon1.svg");
        return """
                <div style="display:flex;align-items:center;gap:10px;margin-bottom:16px">
                  <img src="%s" alt="SIGEM" width="40" height="40" style="display:block">
                  <strong style="font-size:20px;color:#0f2a2a">SIGEM</strong>
                </div>
                """.formatted(logo);
    }

    private ResultadoEnvio enviar(Usuario usuario, String asunto, String html, String texto, String tipo) {
        String nombre = (usuario.getNombre() == null ? "" : usuario.getNombre()).trim();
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
            log.info("Mail de {} enviado a {}", tipo, usuario.getEmail());
            return ResultadoEnvio.ENVIADO;
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el mail de {} a {}: {}", tipo, usuario.getEmail(), e.getMessage());
            return ResultadoEnvio.FALLIDO;
        }
    }
}
