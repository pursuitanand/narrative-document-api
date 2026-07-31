package com.company.documents.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;

/**
 * Typed access to the {@code nds.*} configuration block.
 *
 * <p>{@code @Validated} is not decoration: the constraints below are checked at startup, so a deployment with a
 * blank user header or a nonsensical payload limit fails immediately with a clear message rather than surfacing
 * hours later as unattributable audit entries or an exhausted audit table.</p>
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "nds")
public class NdsProperties {

    /** Caller-identity resolution. */
    @Valid
    private final Security security = new Security();

    /** Narrative payload guard rails. */
    @Valid
    private final Narrative narrative = new Narrative();

    /** Pre-fill provider gateway. */
    @Valid
    private final PreFill prefill = new PreFill();

    /**
     * How the acting user is determined until a real authentication stack exists.
     */
    @Getter
    @Setter
    public static class Security {

        /**
         * Request header carrying the caller's identity. Trusted only because an upstream component is expected
         * to have established it; see {@code CurrentUserProvider}.
         */
        @NotBlank
        private String userHeader = "X-User-Id";

        /**
         * Identity recorded when the header is absent, for example on a startup task.
         *
         * <p>A default exists rather than a failure because an unattributed change is still better recorded than
         * not recorded at all &mdash; but it is deliberately a recognisable, non-human value so that
         * "who did this?" never has a plausible-looking wrong answer.</p>
         */
        @NotBlank
        private String defaultUser = "SYSTEM";
    }

    /**
     * Limits applied to narrative content.
     */
    @Getter
    @Setter
    public static class Narrative {

        /**
         * Largest accepted payload, in bytes.
         *
         * <p>This bounds the audit table, not just the request: every update snapshots the payload twice (before
         * and after), so an unbounded payload is an unbounded history. The lower bound of 1 KiB exists to catch a
         * misconfiguration that would reject every real document.</p>
         */
        @Min(1024)
        @Max(67108864)
        private int maxPayloadBytes = 1048576;
    }

    /**
     * Where pre-fill providers are reached.
     */
    @Getter
    @Setter
    public static class PreFill {

        /**
         * Root address the configured {@code serviceName} of each document type is resolved against.
         *
         * <p>Deliberately has no default. An unset gateway makes pre-fill requests fail with a message naming the
         * missing configuration, which is the correct outcome for an environment where no provider exists &mdash;
         * whereas a default such as {@code localhost} would produce connection errors that look like an outage
         * instead of a configuration gap.</p>
         */
        private String baseUrl;

        /** TCP connect timeout in milliseconds. */
        @Min(100)
        @Max(60000)
        private int connectTimeoutMillis = 2000;

        /**
         * Response read timeout in milliseconds.
         *
         * <p>Bounded low on purpose: a document creation blocks a request thread while it waits, so a slow provider
         * must fail fast rather than exhaust the container's threads and take the whole service down with it.</p>
         */
        @Min(100)
        @Max(60000)
        private int readTimeoutMillis = 5000;
    }
}
