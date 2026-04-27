package com.noads.service;

import com.noads.config.NoadsProperties;
import com.noads.entity.User;
import com.noads.exception.NotFoundException;
import com.noads.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository repo;
    private final PasswordEncoder encoder;
    private final NoadsProperties props;

    public UserService(UserRepository repo, PasswordEncoder encoder, NoadsProperties props) {
        this.repo = repo;
        this.encoder = encoder;
        this.props = props;
    }

    /**
     * MVP single-user mode requires a user_id=1 row to exist. We seed it once
     * at startup. Multi-user mode skips the bootstrap; first POST /auth/register
     * gets id=1 instead.
     */
    @PostConstruct
    @Transactional
    public void bootstrapDefaultUser() {
        if (!props.getSecurity().isSingleUser()) return;
        String username = props.getSecurity().getDefaultUsername();
        if (repo.existsByUsername(username)) return;
        User u = new User();
        u.setUsername(username);
        u.setDisplayName("默认用户");
        repo.save(u);
        log.info("[user] seeded default user '{}' for single-user mode", username);
    }

    public User get(Long id) {
        return repo.findById(id).orElseThrow(
                () -> new NotFoundException("user " + id + " not found")
        );
    }

    @Transactional
    public User register(String username, String rawPassword, String displayName) {
        if (repo.existsByUsername(username)) {
            throw new IllegalArgumentException("username already taken");
        }
        User u = new User();
        u.setUsername(username);
        u.setDisplayName(displayName == null ? username : displayName);
        u.setPasswordHash(rawPassword == null ? null : encoder.encode(rawPassword));
        return repo.save(u);
    }

    public User login(String username, String rawPassword) {
        User u = repo.findByUsername(username).orElseThrow(
                () -> new NotFoundException("user not found")
        );
        if (u.getPasswordHash() != null) {
            if (rawPassword == null || !encoder.matches(rawPassword, u.getPasswordHash())) {
                throw new IllegalArgumentException("password mismatch");
            }
        }
        return u;
    }
}
