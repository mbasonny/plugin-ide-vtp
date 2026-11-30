package dev.sonnymba.vtp.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Adds a field to the compile-time blacklist: any projection that tries to extract it
 * fails the build. Fields whose name contains a sensitive word (password, motDePasse,
 * token, secret, apiKey...) are blacklisted automatically.
 *
 * <p>Retention is {@link RetentionPolicy#CLASS} so that the blacklist still applies when the
 * entity comes from another module's jar. Nothing is needed at runtime.</p>
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.FIELD)
public @interface VtpSensitive {
}
