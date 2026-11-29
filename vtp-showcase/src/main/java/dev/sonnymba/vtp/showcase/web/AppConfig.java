package dev.sonnymba.vtp.showcase.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    OpenAPI vtpOpenApi() {
        return new OpenAPI().info(new Info()
                .title("VTP Showcase API")
                .version("1.0.0")
                .description("Virtual Type Projections: live playground and a catalogue API built with generated immutable records.")
                .license(new License().name("MIT")));
    }
}
