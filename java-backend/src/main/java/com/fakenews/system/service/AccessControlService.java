package com.fakenews.system.service;

import com.fakenews.system.support.CurrentUserHolder;

public interface AccessControlService {

    CurrentUserHolder.CurrentUser requireCurrentUser();

    CurrentUserHolder.CurrentUser requireAdmin();

    boolean hasAnyRole(CurrentUserHolder.CurrentUser currentUser, String... roles);
}
