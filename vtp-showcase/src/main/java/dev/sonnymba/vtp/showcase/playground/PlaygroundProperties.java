package dev.sonnymba.vtp.showcase.playground;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Guardrails of the live playground.
 *
 * @param maxSourceChars maximum size of each pasted source
 * @param maxConcurrent  simultaneous compilations
 * @param timeout        maximum duration of a compilation
 */
@ConfigurationProperties("vtp.playground")
public record PlaygroundProperties(@DefaultValue("20000") int maxSourceChars,
                                   @DefaultValue("2") int maxConcurrent,
                                   @DefaultValue("10s") Duration timeout) {
}
