package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.repository.UserRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

@Component
class ReturnActorResolver {

    private final UserRepository users;

    ReturnActorResolver(UserRepository users) {
        this.users = users;
    }

    User requireReturnUser() {
        var authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || !(authentication.getPrincipal() instanceof UserDetails principal)
                || !principal.isEnabled()
                || principal.getUsername() == null
                || principal.getUsername().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException(
                    "An authenticated user is required to process a return");
        }

        return users.findByEmail(principal.getUsername())
                .filter(user -> user.isActive()
                        && user.getId() != null
                        && user.getId() > 0)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException(
                        "The return-processing user is unavailable"));
    }
}
