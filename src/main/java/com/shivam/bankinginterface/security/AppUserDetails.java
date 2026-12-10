package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.model.AppUser;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/** Exposes a banking login to Spring Security. */
public class AppUserDetails implements UserDetails {
    private final AppUser user;

    /** Wraps the stored user for authentication. */
    public AppUserDetails(AppUser user) {
        this.user = user;
    }

    /** Returns the banking user linked to this login. */
    public AppUser user() {
        return user;
    }

    /** Converts the banking role to a Spring Security authority. */
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.role()));
    }
    /** Returns the stored password hash for sign-in checks. */
    @Override public String getPassword() { return user.passwordHash(); }
    /** Returns the username used to sign in. */
    @Override public String getUsername() { return user.username(); }
    /** Treats logins as having no expiry date. */
    @Override public boolean isAccountNonExpired() { return true; }
    /** Treats logins as unlocked. */
    @Override public boolean isAccountNonLocked() { return true; }
    /** Treats passwords as having no expiry date. */
    @Override public boolean isCredentialsNonExpired() { return true; }
    /** Treats every stored login as enabled. */
    @Override public boolean isEnabled() { return true; }
}