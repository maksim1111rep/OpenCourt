package com.example.opencourt.auth.service;

import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.AppUserRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository appUserRepository;

    public AppUserDetailsService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        Optional<AppUserEntity> optionalAppUserEntity = appUserRepository.findByUsername(username);
        if (optionalAppUserEntity.isEmpty()) {
            throw new UsernameNotFoundException(username);
        }
        AppUserEntity user = optionalAppUserEntity.get();
        return User.withUsername(user.getUsername())
                .password(user.getPasswordHash())
                .roles(user.getRole().name())
                .build();
    }
}
