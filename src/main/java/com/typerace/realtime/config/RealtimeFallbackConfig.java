package com.typerace.realtime.config;

import com.typerace.realtime.auth.DefaultWsTokenAuthenticator;
import com.typerace.realtime.fallback.DefaultScoringEngine;
import com.typerace.spi.ScoringEngine;
import com.typerace.spi.WsTokenAuthenticator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RealtimeFallbackConfig {

    @Bean
    @ConditionalOnMissingBean(WsTokenAuthenticator.class)
    public WsTokenAuthenticator defaultWsTokenAuthenticator() {
        return new DefaultWsTokenAuthenticator();
    }

    @Bean
    @ConditionalOnMissingBean(ScoringEngine.class)
    public ScoringEngine defaultScoringEngine() {
        return new DefaultScoringEngine();
    }
}
