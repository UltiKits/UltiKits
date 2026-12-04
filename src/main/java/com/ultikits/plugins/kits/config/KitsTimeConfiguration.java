package com.ultikits.plugins.kits.config;

import com.ultikits.ultitools.annotations.Bean;
import com.ultikits.ultitools.annotations.Configuration;

import java.time.Clock;

@Configuration
public class KitsTimeConfiguration {
    @Bean
    public Clock kitsClock() {
        return Clock.systemUTC();
    }
}
