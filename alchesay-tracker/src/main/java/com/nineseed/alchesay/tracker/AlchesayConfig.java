package com.nineseed.alchesay.tracker;

import com.nineseed.alchesay.tracker.event.EventCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class AlchesayConfig {

    @Bean
    public EventCache eventCache(@Value("${alchesay.eventcache.timeoutSeconds:300}") int eventCacheTimeoutSeconds) {
        return new EventCache(Duration.ofSeconds(eventCacheTimeoutSeconds));
    }
}
