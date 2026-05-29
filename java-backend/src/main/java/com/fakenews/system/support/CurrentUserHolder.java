package com.fakenews.system.support;

import java.util.List;

public final class CurrentUserHolder {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private CurrentUserHolder() {
    }

    public static void set(CurrentUser currentUser) {
        HOLDER.set(currentUser);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    public static Long getUserId() {
        CurrentUser currentUser = HOLDER.get();
        return currentUser == null ? null : currentUser.userId();
    }

    public static String getPrimaryRole() {
        CurrentUser currentUser = HOLDER.get();
        return currentUser == null ? null : currentUser.primaryRole();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public record CurrentUser(
            Long userId,
            String username,
            String realName,
            String tokenId,
            List<String> roleCodes,
            String primaryRole
    ) {
    }
}
