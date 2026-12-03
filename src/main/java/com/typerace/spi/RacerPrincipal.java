package com.typerace.spi;

import com.typerace.domain.RacerRole;
import java.security.Principal;
import java.util.UUID;

public record RacerPrincipal(
        UUID racerId,
        String displayName,
        RacerRole role
) implements Principal {

    @Override
    public String getName() {
        return racerId.toString();
    }
}
