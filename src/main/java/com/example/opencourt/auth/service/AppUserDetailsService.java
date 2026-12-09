package com.example.opencourt.auth.service;

import com.example.opencourt.user.persistence.AppUserEntity;
import com.example.opencourt.user.repository.AppUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository appUserRepository;

    public AppUserDetailsService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    @Transactional
    public UserDetails loadUserByUsername(String username) {
        AppUserEntity appUserEntity = appUserRepository.findByUsernameForShare(username)
                .orElseThrow(() -> new UsernameNotFoundException(username));
        return new AppUserDetails(appUserEntity);
    }
}
