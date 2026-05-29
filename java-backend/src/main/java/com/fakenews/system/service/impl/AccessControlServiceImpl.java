package com.fakenews.system.service.impl;

import com.fakenews.system.error.ApiStatusException;
import com.fakenews.system.service.AccessControlService;
import com.fakenews.system.support.CurrentUserHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Set;

@Service
public class AccessControlServiceImpl implements AccessControlService {

    private static final Set<String> ADMIN_ROLES = Set.of("ADMIN", "SUPER_ADMIN");

    public CurrentUserHolder.CurrentUser requireCurrentUser() {
        CurrentUserHolder.CurrentUser currentUser = CurrentUserHolder.get();
        if (currentUser == null) {
            throw new ApiStatusException(HttpStatus.UNAUTHORIZED, "Login required.");
        }
        return currentUser;
    }

    public CurrentUserHolder.CurrentUser requireAdmin() {
        CurrentUserHolder.CurrentUser currentUser = requireCurrentUser();
        if (!hasAnyRole(currentUser, ADMIN_ROLES.toArray(String[]::new))) {
            throw new ApiStatusException(HttpStatus.FORBIDDEN, "Administrator access is required.");
        }
        return currentUser;
    }

    public boolean hasAnyRole(CurrentUserHolder.CurrentUser currentUser, String... roles) {
        if (currentUser == null || currentUser.roleCodes() == null || roles == null) {
            return false;
        }
        return Arrays.stream(roles).anyMatch(role -> currentUser.roleCodes().contains(role));
    }
}
