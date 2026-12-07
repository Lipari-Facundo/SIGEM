package com.sigem.backend.config;

import com.sigem.backend.H2TestDataSourceGuard;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Import(H2TestDataSourceGuard.class)
class DataInitializerTest {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Test
    void creaUnAdminValidoYEsIdempotente() throws Exception {
        var runner = new DataInitializer().initData(usuarioRepository, new BCryptPasswordEncoder());

        runner.run();
        runner.run();

        assertEquals(1, usuarioRepository.count());
        Usuario admin = usuarioRepository.findByUsername("admin").orElseThrow();
        assertEquals(Rol.ADM, admin.getRol());
        assertTrue(admin.isActivo());
    }
}
