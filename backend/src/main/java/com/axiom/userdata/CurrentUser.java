package com.axiom.userdata;

import java.util.UUID;

/** The user making the current request. Implemented by the identity module. */
public interface CurrentUser {

    /**
     * Never null. Without an authenticated user it throws, and the request is answered with 401.
     */
    UUID id();
}
