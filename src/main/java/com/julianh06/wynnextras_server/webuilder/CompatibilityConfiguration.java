package com.julianh06.wynnextras_server.webuilder;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class CompatibilityConfiguration {
    @Bean
    Clock compatibilityClock() {
        return Clock.systemUTC();
    }
}
