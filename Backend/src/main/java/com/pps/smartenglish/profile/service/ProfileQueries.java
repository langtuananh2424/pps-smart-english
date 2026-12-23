package com.pps.smartenglish.profile.service;

import com.pps.smartenglish.profile.api.ProfileReader;
import com.pps.smartenglish.profile.repository.UserProfileRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class ProfileQueries implements ProfileReader {

    private final UserProfileRepository profiles;

    ProfileQueries(UserProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Optional<String> displayName(long userId) {
        return profiles.findById(userId).map(p -> p.getDisplayName());
    }
}
