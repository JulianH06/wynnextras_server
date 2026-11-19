package com.julianh06.wynnextras_server.controller;

import com.julianh06.wynnextras_server.service.ProfileTitleService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class ProfileTitleController {
    private final ProfileTitleService profileTitleService;

    public ProfileTitleController(ProfileTitleService profileTitleService) {
        this.profileTitleService = profileTitleService;
    }

    @GetMapping(value = "/profile-titles", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> getProfileTitles() {
        return profileTitleService.getProfileTitles();
    }
}