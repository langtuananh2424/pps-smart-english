package com.pps.smartenglish.profile.api;

import java.util.Optional;

public interface ProfileReader {

    Optional<String> displayName(long userId);
}
