package com.axiom.identity;

import java.time.Instant;
import java.util.UUID;

/** A person using Axiom. How they sign in lives in {@code login_identities} (ADR-0004). */
record User(UUID id, String email, String name, String timezone, Instant createdAt) {
}
