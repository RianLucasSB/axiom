package com.axiom.identity;

import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/** Principal kept in the session. Its name is the user id, which Spring Session indexes for revocation. */
record AuthenticatedUser(UUID id) implements Principal, Serializable {

    @Override
    public String getName() {
        return id.toString();
    }
}
