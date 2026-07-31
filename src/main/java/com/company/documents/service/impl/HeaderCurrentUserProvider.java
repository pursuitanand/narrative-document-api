package com.company.documents.service.impl;

import com.company.documents.config.NdsProperties;
import com.company.documents.service.CurrentUserProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;

/**
 * Resolves the acting user from a configured request header.
 *
 * <p>An interim implementation, and the only place that knows it is interim. Replacing it with one that reads an
 * authenticated principal is the entire change needed to move this service onto Spring Security.</p>
 *
 * <h2>Sanitisation is the point</h2>
 * <p>The returned value is written to the {@code created_by} / {@code modified_by} columns and to every audit log
 * line, so it is untrusted input flowing into two places that matter. Two defences apply:</p>
 * <ul>
 *     <li><b>Control characters are stripped.</b> A header value containing {@code \r\n} would otherwise let a
 *         caller forge additional log lines &mdash; inventing an audit trail inside the log of the system meant to
 *         prove what happened.</li>
 *     <li><b>The value is truncated to the column width.</b> A 64-character limit enforced here fails the request
 *         cleanly instead of letting the database truncate silently, or reject the whole transaction after the work
 *         is already done.</li>
 * </ul>
 */
@Slf4j
@Component
public class HeaderCurrentUserProvider implements CurrentUserProvider {

    /** Matches {@code created_by} / {@code modified_by} in the schema. */
    private static final int MAX_USER_LENGTH = 64;

    private final NdsProperties properties;

    public HeaderCurrentUserProvider(NdsProperties properties) {
        this.properties = properties;
    }

    @Override
    public String currentUser() {
        String headerName = properties.getSecurity().getUserHeader();
        String fallback = properties.getSecurity().getDefaultUser();

        HttpServletRequest request = currentRequest();
        if (request == null) {
            // No request in scope: a startup migration or a scheduled task. Attributable to the system, and
            // deliberately not an error, but worth noticing if it appears on a request-serving path.
            log.debug("No request bound to this thread; attributing action to {}", fallback);
            return fallback;
        }

        String raw = request.getHeader(headerName);
        String sanitised = sanitise(raw);
        if (sanitised == null) {
            log.debug("Header {} absent or unusable; attributing action to {}", headerName, fallback);
            return fallback;
        }
        return sanitised;
    }

    /**
     * @return the request bound to this thread, or {@code null} when none is
     */
    private HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes) {
            return ((ServletRequestAttributes) attributes).getRequest();
        }
        return null;
    }

    /**
     * Reduces a header value to something safe to log and store.
     *
     * @param raw header value as received, may be {@code null}
     * @return a trimmed, control-character-free, length-limited identity, or {@code null} when nothing usable
     *         remains
     */
    private String sanitise(String raw) {
        if (raw == null) {
            return null;
        }
        StringBuilder cleaned = new StringBuilder(Math.min(raw.length(), MAX_USER_LENGTH));
        for (int i = 0; i < raw.length() && cleaned.length() < MAX_USER_LENGTH; i++) {
            char c = raw.charAt(i);
            // Printable ASCII and above only: excludes CR, LF, TAB and every other control character.
            if (c >= 0x20 && c != 0x7F) {
                cleaned.append(c);
            }
        }
        String result = cleaned.toString().trim();
        return result.isEmpty() ? null : result;
    }
}
