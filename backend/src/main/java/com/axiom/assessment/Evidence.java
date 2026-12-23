package com.axiom.assessment;

import java.util.UUID;

/** What the Mastery rules need to know about an Evidence. {@code diagnosticAnswer} is set only for DIAGNOSTIC. */
record Evidence(UUID id, EvidenceType type, DiagnosticAnswer diagnosticAnswer) {
}
