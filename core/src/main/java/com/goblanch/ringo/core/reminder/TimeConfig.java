package com.goblanch.ringo.core.reminder;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TimeConfig {

    public static final ZoneId APP_ZONE = ZoneId.of("Europe/Madrid");

    @Bean
    public Clock clock(){
        return Clock.system(APP_ZONE);
    }
}
