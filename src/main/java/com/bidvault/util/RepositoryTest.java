package com.bidvault.util;

import com.bidvault.DATA.UserRepository;

public class RepositoryTest {

    public static void main(String[] args) {
        UserRepository repo = new UserRepository();

        var user = repo.findByUsername("testuser");
        System.out.println("findByUsername: " + user);

        boolean exists = repo.existsByUsername("testuser");
        System.out.println("existsByUsername: " + exists);
    }
}
