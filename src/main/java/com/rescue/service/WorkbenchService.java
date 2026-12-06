package com.rescue.service;

import com.rescue.mapper.AdoptionMapper;
import com.rescue.mapper.AnimalMapper;
import com.rescue.mapper.DonationMapper;
import com.rescue.mapper.InventoryMapper;
import com.rescue.mapper.VolunteerMapper;
import com.rescue.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class WorkbenchService {
    private final VolunteerMapper qualifications;
    private final AnimalMapper animals;
    private final AdoptionMapper adoption;
    private final InventoryMapper stock;
    private final DonationMapper donations;
    private final Eligibility eligibility;

    public WorkbenchService(VolunteerMapper qualifications,AnimalMapper animals,AdoptionMapper adoption,
                            InventoryMapper stock,Eligibility eligibility,DonationMapper donations) {
        this.qualifications=qualifications;
        this.animals=animals;
        this.adoption=adoption;
        this.stock=stock;
        this.donations=donations;
        this.eligibility=eligibility;
    }

    public Map<String,Long> admin(Principal actor) {
        var result=new LinkedHashMap<String,Long>();
        add(result,actor,"qualification","volunteer:review",()->qualifications.applicationCount(null,null,0,false));
        add(result,actor,"rescue","animal:rescue:review",()->animals.rescueCount(null,0));
        add(result,actor,"medical","animal:medical:review",()->animals.medicalCount(null,0));
        if (actor.permissions().contains("adoption:case:read")) {
            add(result,actor,"initial","adoption:review",()->adoption.applicationCount(null,0,false));
            add(result,actor,"homeAssign","adoption:home-visit:assign",()->adoption.applicationCount(null,1,true));
            add(result,actor,"homeReview","adoption:review",()->adoption.applicationCount(null,2,false));
            add(result,actor,"agreement","adoption:review",()->adoption.applicationCount(null,3,false));
        }
        add(result,actor,"homeReassign","adoption:home-visit:assign",()->adoption.homeCount(null,null,"reassign"));
        add(result,actor,"followReview","adoption:followup:manage",()->adoption.followCount(null,null,"review"));
        add(result,actor,"followReassign","adoption:followup:manage",()->adoption.followCount(null,null,"reassign"));
        add(result,actor,"inbound","inventory:inbound:review",()->stock.inboundCount(null,0,null,null,null,null));
        add(result,actor,"outbound","inventory:outbound:review",()->stock.outboundCount(null,0,null,null,null,null,1));
        add(result,actor,"disposal","inventory:outbound:review",()->stock.outboundCount(null,0,null,null,null,null,2));
        if (actor.permissions().contains(DonationService.ADMIN)) {
            add(result,actor,"donationReview",DonationService.REVIEW,()->donations.queueCount(null,DonationService.PENDING));
            add(result,actor,"donationFunds",DonationService.CONFIRM,()->donations.queueCount(DonationService.FUNDS,DonationService.ACCEPTED));
            add(result,actor,"donationGoods",DonationService.CONFIRM,()->donations.queueCount(DonationService.GOODS,DonationService.ACCEPTED));
            add(result,actor,"donationInbound",DonationService.LINK,()->donations.queueCount(DonationService.GOODS,DonationService.RECEIVED));
        }
        return result;
    }

    public Map<String,Long> volunteer(Principal actor) {
        long user=actor.id();
        eligibility.requireVolunteer(user);
        var result=new LinkedHashMap<String,Long>();
        add(result,actor,"home","adoption:home-visit:execute",()->adoption.homeCount(user,null,"work"));
        add(result,actor,"follow","adoption:followup:execute",()->adoption.followCount(user,null,"work"));
        add(result,actor,"rescue","animal:rescue:submit",()->animals.rescueCount(user,0));
        add(result,actor,"medical","animal:medical:submit",()->animals.medicalCount(user,0));
        add(result,actor,"inbound","inventory:own:read",()->stock.inboundCount(user,0,null,null,null,null));
        add(result,actor,"outbound","inventory:own:read",()->stock.outboundCount(user,0,null,null,null,null,null));
        return result;
    }

    private static void add(Map<String,Long> results,Principal actor,String key,String permission,LongSupplier count) {
        if (actor.permissions().contains(permission)) results.put(key,count.getAsLong());
    }
}

