package com.api.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "BearerAuth";

    @Bean
    public OpenAPI fullFastOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("FullFast API")
                        .description("""
                                API da plataforma FullFast para autenticação, gerenciamento de aplicações,
                                variáveis de ambiente e ciclo de vida de deploys.

                                Para testar operações protegidas, faça login em `POST /api/auth/github`,
                                copie o JWT da resposta e clique em **Authorize** para informar o token.
                                """)
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("FullFast")))
                .servers(List.of(
                        new Server()
                                .url("/")
                                .description("Servidor atual")))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_AUTH_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("JWT retornado por POST /api/auth/github")));
    }
}
