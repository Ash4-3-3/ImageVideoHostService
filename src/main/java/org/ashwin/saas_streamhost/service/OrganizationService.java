package org.ashwin.saas_streamhost.service;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.Repository.OrganizationInviteRepo;
import org.ashwin.saas_streamhost.Repository.OrganizationMemberRepo;
import org.ashwin.saas_streamhost.Repository.OrganizationRepo;
import org.ashwin.saas_streamhost.Repository.UserRepo;
import org.ashwin.saas_streamhost.dto.OrganizationInviteResponse;
import org.ashwin.saas_streamhost.dto.OrganizationMemberResponse;
import org.ashwin.saas_streamhost.dto.OrganizationResponse;
import org.ashwin.saas_streamhost.exception.ResourceNotFoundException;
import org.ashwin.saas_streamhost.model.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepo organizationRepo;
    private final OrganizationMemberRepo organizationMemberRepo;
    private final OrganizationInviteRepo organizationInviteRepo;
    private final UserRepo userRepo;

    @Transactional
    public OrganizationResponse createOrganization(User owner, String name, String slug, String allowedEmbedDomains) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Organization name is required");
        }
        String resolvedSlug = normalizeSlug((slug != null && !slug.isBlank()) ? slug : name);
        if (organizationRepo.existsBySlug(resolvedSlug)) {
            resolvedSlug = resolvedSlug + "-" + UUID.randomUUID().toString().substring(0, 6);
        }

        Organization org = new Organization();
        org.setName(name.trim());
        org.setSlug(resolvedSlug);
        org.setAllowedEmbedDomains(normalizeDomains(allowedEmbedDomains));
        org.setOwner(owner);
        Organization savedOrg = organizationRepo.save(org);

        OrganizationMember ownerMember = new OrganizationMember();
        ownerMember.setOrganization(savedOrg);
        ownerMember.setUser(owner);
        ownerMember.setRole(OrgRole.OWNER);
        organizationMemberRepo.save(ownerMember);

        return OrganizationResponse.from(savedOrg, OrgRole.OWNER, 1);
    }

    @Transactional(readOnly = true)
    public List<OrganizationResponse> listMyOrganizations(User user) {
        return organizationMemberRepo.findByUserIdOrderByCreatedAtAsc(user.getId()).stream()
                .map(membership -> {
                    Organization org = membership.getOrganization();
                    int memberCount = organizationMemberRepo.findByOrganizationIdOrderByCreatedAtAsc(org.getId()).size();
                    return OrganizationResponse.from(org, membership.getRole(), memberCount);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationResponse getOrganization(User user, Long orgId) {
        OrganizationMember member = requireMembership(user, orgId, OrgRole.VIEWER);
        int memberCount = organizationMemberRepo.findByOrganizationIdOrderByCreatedAtAsc(orgId).size();
        return OrganizationResponse.from(member.getOrganization(), member.getRole(), memberCount);
    }

    @Transactional
    public OrganizationResponse updateOrganization(User actor, Long orgId, String name, String allowedEmbedDomains) {
        OrganizationMember member = requireMembership(actor, orgId, OrgRole.ADMIN);
        Organization org = member.getOrganization();
        if (name != null && !name.isBlank()) {
            org.setName(name.trim());
        }
        if (allowedEmbedDomains != null) {
            org.setAllowedEmbedDomains(normalizeDomains(allowedEmbedDomains));
        }
        Organization saved = organizationRepo.save(org);
        int memberCount = organizationMemberRepo.findByOrganizationIdOrderByCreatedAtAsc(orgId).size();
        return OrganizationResponse.from(saved, member.getRole(), memberCount);
    }

    @Transactional(readOnly = true)
    public List<OrganizationMemberResponse> listMembers(User user, Long orgId) {
        requireMembership(user, orgId, OrgRole.VIEWER);
        return organizationMemberRepo.findByOrganizationIdOrderByCreatedAtAsc(orgId).stream()
                .map(OrganizationMemberResponse::from)
                .toList();
    }

    @Transactional
    public OrganizationMemberResponse addMemberByEmail(User actor, Long orgId, String email, OrgRole role) {
        OrganizationMember actorMember = requireMembership(actor, orgId, OrgRole.ADMIN);
        OrgRole targetRole = (role != null) ? role : OrgRole.EDITOR;
        if (targetRole == OrgRole.OWNER) {
            throw new IllegalArgumentException("Cannot assign OWNER role directly");
        }
        if (targetRole == OrgRole.ADMIN && actorMember.getRole() != OrgRole.OWNER) {
            throw new AccessDeniedException("Only the organization OWNER can add ADMIN members");
        }

        User targetUser = userRepo.findByEmail(email.trim())
                .orElseThrow(() -> new ResourceNotFoundException("No registered user found with email: " + email));

        if (organizationMemberRepo.existsByOrganizationIdAndUserId(orgId, targetUser.getId())) {
            throw new IllegalArgumentException("User is already a member of this organization");
        }

        OrganizationMember newMember = new OrganizationMember();
        newMember.setOrganization(actorMember.getOrganization());
        newMember.setUser(targetUser);
        newMember.setRole(targetRole);
        return OrganizationMemberResponse.from(organizationMemberRepo.save(newMember));
    }

    @Transactional
    public OrganizationMemberResponse updateMemberRole(User actor, Long orgId, Long memberId, OrgRole newRole) {
        OrganizationMember actorMember = requireMembership(actor, orgId, OrgRole.ADMIN);
        if (newRole == null || newRole == OrgRole.OWNER) {
            throw new IllegalArgumentException("Invalid role assignment");
        }
        OrganizationMember target = organizationMemberRepo.findById(memberId)
                .filter(m -> m.getOrganization().getId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Member not found in organization"));

        if (target.getRole() == OrgRole.OWNER) {
            throw new IllegalArgumentException("Cannot change the organization owner's role");
        }
        if ((newRole == OrgRole.ADMIN || target.getRole() == OrgRole.ADMIN) && actorMember.getRole() != OrgRole.OWNER) {
            throw new AccessDeniedException("Only the organization OWNER can modify ADMIN roles");
        }

        target.setRole(newRole);
        return OrganizationMemberResponse.from(organizationMemberRepo.save(target));
    }

    @Transactional
    public void removeMember(User actor, Long orgId, Long memberId) {
        OrganizationMember actorMember = requireMembership(actor, orgId, OrgRole.VIEWER);
        OrganizationMember target = organizationMemberRepo.findById(memberId)
                .filter(m -> m.getOrganization().getId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Member not found in organization"));

        if (target.getRole() == OrgRole.OWNER) {
            throw new IllegalArgumentException("Cannot remove the organization owner");
        }

        boolean isSelf = target.getUser().getId().equals(actor.getId());
        if (!isSelf && !actorMember.getRole().hasAtLeast(OrgRole.ADMIN)) {
            throw new AccessDeniedException("Insufficient permissions to remove member");
        }
        if (!isSelf && target.getRole() == OrgRole.ADMIN && actorMember.getRole() != OrgRole.OWNER) {
            throw new AccessDeniedException("Only the organization OWNER can remove an ADMIN");
        }

        organizationMemberRepo.delete(target);
    }

    @Transactional
    public OrganizationInviteResponse createInvite(User actor, Long orgId, OrgRole role) {
        OrganizationMember actorMember = requireMembership(actor, orgId, OrgRole.ADMIN);
        OrgRole targetRole = (role != null) ? role : OrgRole.EDITOR;
        if (targetRole == OrgRole.OWNER) {
            throw new IllegalArgumentException("Cannot invite with OWNER role");
        }
        if (targetRole == OrgRole.ADMIN && actorMember.getRole() != OrgRole.OWNER) {
            throw new AccessDeniedException("Only the organization OWNER can create ADMIN invites");
        }

        OrganizationInvite invite = new OrganizationInvite();
        invite.setOrganization(actorMember.getOrganization());
        invite.setToken(UUID.randomUUID().toString());
        invite.setRole(targetRole);
        invite.setCreatedBy(actor);
        invite.setExpiresAt(LocalDateTime.now().plusDays(7));
        return OrganizationInviteResponse.from(organizationInviteRepo.save(invite));
    }

    @Transactional(readOnly = true)
    public List<OrganizationInviteResponse> listInvites(User actor, Long orgId) {
        requireMembership(actor, orgId, OrgRole.ADMIN);
        return organizationInviteRepo.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .map(OrganizationInviteResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationInviteResponse getInviteByToken(String token) {
        OrganizationInvite invite = organizationInviteRepo.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invite link not found"));
        return OrganizationInviteResponse.from(invite);
    }

    @Transactional
    public OrganizationResponse acceptInvite(User user, String token) {
        OrganizationInvite invite = organizationInviteRepo.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Invite link not found"));

        if (invite.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("This invite link has expired");
        }
        if (invite.getAcceptedAt() != null && invite.getAcceptedBy() != null
                && !invite.getAcceptedBy().getId().equals(user.getId())) {
            throw new IllegalArgumentException("This invite link has already been used");
        }

        Organization org = invite.getOrganization();
        OrganizationMember existing = organizationMemberRepo
                .findByOrganizationIdAndUserId(org.getId(), user.getId())
                .orElse(null);

        OrgRole role;
        if (existing != null) {
            role = existing.getRole();
        } else {
            OrganizationMember member = new OrganizationMember();
            member.setOrganization(org);
            member.setUser(user);
            member.setRole(invite.getRole());
            organizationMemberRepo.save(member);
            role = invite.getRole();
        }

        if (invite.getAcceptedAt() == null) {
            invite.setAcceptedBy(user);
            invite.setAcceptedAt(LocalDateTime.now());
            organizationInviteRepo.save(invite);
        }

        int memberCount = organizationMemberRepo.findByOrganizationIdOrderByCreatedAtAsc(org.getId()).size();
        return OrganizationResponse.from(org, role, memberCount);
    }

    /**
     * Resolves workspace organization or returns null for Personal Vault when orgId is null.
     */
    @Transactional(readOnly = true)
    public Organization resolveWorkspace(User user, Long orgId, OrgRole minRole) {
        if (orgId == null) {
            return null;
        }
        return requireMembership(user, orgId, minRole).getOrganization();
    }

    @Transactional(readOnly = true)
    public OrganizationMember requireMembership(User user, Long orgId, OrgRole minRole) {
        if (user == null) {
            throw new AccessDeniedException("Authentication required");
        }
        Organization org = organizationRepo.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + orgId));
        OrganizationMember member = organizationMemberRepo.findByOrganizationIdAndUserId(org.getId(), user.getId())
                .orElseThrow(() -> new AccessDeniedException("You are not a member of organization: " + org.getName()));
        if (!member.getRole().hasAtLeast(minRole)) {
            throw new AccessDeniedException("Requires at least " + minRole + " role in " + org.getName());
        }
        return member;
    }

    @Transactional(readOnly = true)
    public boolean isMember(Long orgId, User user) {
        return user != null && orgId != null && organizationMemberRepo.existsByOrganizationIdAndUserId(orgId, user.getId());
    }

    @Transactional(readOnly = true)
    public void checkAssetReadAccess(User assetOwner, Organization org, Visibility visibility, User viewer) {
        if (visibility != Visibility.PRIVATE) {
            return;
        }
        if (viewer == null) {
            throw new AccessDeniedException("This resource is private");
        }
        if (org != null) {
            if (!isMember(org.getId(), viewer)) {
                throw new AccessDeniedException("This resource is private to organization members");
            }
            return;
        }
        if (assetOwner == null || !assetOwner.getId().equals(viewer.getId())) {
            throw new AccessDeniedException("This resource is private to its owner");
        }
    }

    @Transactional(readOnly = true)
    public void checkAssetWriteAccess(User assetOwner, Organization org, User actor, OrgRole requiredOrgRole) {
        if (org != null) {
            requireMembership(actor, org.getId(), requiredOrgRole);
            return;
        }
        if (actor == null || assetOwner == null || !assetOwner.getId().equals(actor.getId())) {
            throw new AccessDeniedException("Access denied");
        }
    }

    public User resolveQuotaOwner(User actor, Organization org) {
        return (org != null && org.getOwner() != null) ? org.getOwner() : actor;
    }

    public String resolveEffectiveEmbedDomains(String assetDomains, Organization org) {
        String normalizedAsset = normalizeDomains(assetDomains);
        if (normalizedAsset != null) {
            return normalizedAsset;
        }
        return org != null ? normalizeDomains(org.getAllowedEmbedDomains()) : null;
    }

    public String buildFrameAncestorsCsp(Visibility visibility, String assetDomains, Organization org) {
        if (visibility == Visibility.PRIVATE) {
            return "frame-ancestors 'self'";
        }
        String effective = resolveEffectiveEmbedDomains(assetDomains, org);
        if (effective == null || effective.isBlank()) {
            return "frame-ancestors *";
        }
        List<String> origins = Arrays.stream(effective.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
        if (origins.isEmpty()) {
            return "frame-ancestors *";
        }
        return "frame-ancestors 'self' " + String.join(" ", origins);
    }

    public static String normalizeDomains(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        List<String> cleaned = Arrays.stream(raw.split("[,\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
        return cleaned.isEmpty() ? null : String.join(",", cleaned);
    }

    private String normalizeSlug(String input) {
        String slug = input.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.isBlank() ? "org-" + UUID.randomUUID().toString().substring(0, 6) : slug;
    }
}
