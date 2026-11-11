package com.bloodlink.matching.client;

import com.bloodlink.matching.domain.GroupeSanguin;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Set;

@FeignClient(name = "donor-service", fallbackFactory = DonorClientFallbackFactory.class)
public interface DonorClient {

    /** GET /api/donors?groupes=O_NEGATIF&groupes=A_NEGATIF... */
    @GetMapping("/api/donors")
    List<DonneurDto> rechercherParGroupes(@RequestParam("groupes") Set<GroupeSanguin> groupes);
}