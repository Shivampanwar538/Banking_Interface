package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.repository.AppUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads banking logins for Spring Security. */
@Service
public class DbUserDetailsService implements UserDetailsService {
    private final AppUserRepository users;

    /** Uses stored login records to look up users. */
    public DbUserDetailsService(AppUserRepository users) {
        this.users = users;
    }

    /** Finds the trimmed username or reports that the login is unknown. */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return users.findByUsername(username == null ? "" : username.trim())
                .map(AppUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }
}