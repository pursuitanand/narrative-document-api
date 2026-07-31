package com.company.documents.service;

/**
 * Resolves the identity recorded against every change.
 *
 * <h2>Why this exists as an interface today</h2>
 * <p>This service has no authentication stack yet, so the caller is taken from a configured request header
 * ({@code nds.security.user-header}). That is a deployment-time arrangement, not a design: the header is trusted
 * only because something upstream is expected to have established it.</p>
 *
 * <p>Isolating it behind one interface has a concrete payoff. Introducing Spring Security later replaces one
 * implementation with one that reads the authenticated principal, and nothing else changes &mdash; whereas reading a
 * header inline in each controller would scatter the same assumption across every endpoint and leave the audit trail
 * quietly depending on it. The audit trail is only as trustworthy as this resolution, which is reason enough for it
 * to have a single, replaceable definition.</p>
 */
public interface CurrentUserProvider {

    /**
     * Returns the acting user for the request in progress.
     *
     * <p>Never returns {@code null} or blank: a change with no attributable actor cannot be audited, so an
     * implementation either resolves a real identity or falls back to the configured default. Returning an empty
     * identity would push the problem into the audit trail, where it would be discovered far too late.</p>
     *
     * @return the acting user's identifier; never {@code null} or blank
     */
    String currentUser();
}
