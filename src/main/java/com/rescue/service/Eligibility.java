package com.rescue.service;

import com.rescue.common.Problem;
import com.rescue.mapper.SystemMapper;
import org.springframework.stereotype.Component;

@Component
public class Eligibility {
    private final SystemMapper mapper;
    public Eligibility(SystemMapper mapper) { this.mapper = mapper; }

    public void requireVolunteer(long userId) {
        if (!mapper.hasVolunteerProfile(userId)) throw Problem.forbidden("志愿资格无效");
    }

    public void requireAdoptionEligible(long userId) {
        if (!mapper.hasIdentity(userId) || mapper.hasAdoptionBlacklist(userId)) {
            throw Problem.forbidden("当前账号不符合领养申请条件");
        }
    }
}

