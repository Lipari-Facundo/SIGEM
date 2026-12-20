package com.sigem.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final EventosDeCambiosInterceptor eventosDeCambiosInterceptor;

    public WebMvcConfig(EventosDeCambiosInterceptor eventosDeCambiosInterceptor) {
        this.eventosDeCambiosInterceptor = eventosDeCambiosInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(eventosDeCambiosInterceptor).addPathPatterns("/api/**");
    }
}
