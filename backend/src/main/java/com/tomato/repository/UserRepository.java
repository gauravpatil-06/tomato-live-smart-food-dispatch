package com.tomato.repository;

import java.util.Optional;

import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserRepository extends MongoRepository<User, Long>
{
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    java.util.List<User> findByIdInAndRole(java.util.Collection<Long> ids, UserRole role);
}
