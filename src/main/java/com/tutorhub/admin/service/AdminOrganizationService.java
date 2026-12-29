package com.tutorhub.admin.service;

import com.tutorhub.admin.dto.AdminDtos.OrganizationPage;
import com.tutorhub.admin.dto.AdminDtos.OrganizationRow;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.plan.entity.PlanCode;
import com.tutorhub.plan.entity.Subscription;
import com.tutorhub.plan.repository.SubscriptionRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOrganizationService {

    private static final int MAX_PAGE_SIZE = 100;

    private final OrganizationRepository organizations;
    private final SubscriptionRepository subscriptions;

    public AdminOrganizationService(OrganizationRepository organizations, SubscriptionRepository subscriptions) {
        this.organizations = organizations;
        this.subscriptions = subscriptions;
    }

    @Transactional(readOnly = true)
    public OrganizationPage list(int page, int size) {
        Page<Organization> result = organizations.findAll(PageRequest.of(Math.max(page, 0),
                Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        Instant now = Instant.now();
        Map<UUID, Subscription> running = subscriptions
                .findByOrgIdInAndActiveMarkerTrue(result.map(Organization::getId).getContent()).stream()
                .filter(s -> s.getEndsAt().isAfter(now))
                .collect(Collectors.toMap(Subscription::getOrgId, Function.identity()));
        return new OrganizationPage(result.map(o -> {
            Subscription s = running.get(o.getId());
            return new OrganizationRow(o.getId(), o.getName(), o.getModel(), o.getStatus(),
                    s == null ? PlanCode.FREE : s.getPlanCode(), s == null ? null : s.getEndsAt(), o.getCreatedAt());
        }).getContent(), result.getNumber(), result.getSize(), result.getTotalElements());
    }
}
