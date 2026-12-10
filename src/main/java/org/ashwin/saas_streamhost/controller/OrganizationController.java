package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.OrganizationInviteResponse;
import org.ashwin.saas_streamhost.dto.OrganizationMemberResponse;
import org.ashwin.saas_streamhost.dto.OrganizationResponse;
import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.OrganizationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orgs")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;

    public record CreateOrgRequest(String name, String slug, String allowedEmbedDomains) {}
    public record UpdateOrgRequest(String name, String allowedEmbedDomains) {}
    public record AddMemberRequest(String email, OrgRole role) {}
    public record UpdateRoleRequest(OrgRole role) {}
    public record CreateInviteRequest(OrgRole role) {}

    @PostMapping
    public ResponseEntity<OrganizationResponse> createOrganization(
            @RequestBody CreateOrgRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.createOrganization(
                user, request.name(), request.slug(), request.allowedEmbedDomains()));
    }

    @GetMapping
    public ResponseEntity<List<OrganizationResponse>> listMyOrganizations(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.listMyOrganizations(user));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrganizationResponse> getOrganization(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.getOrganization(user, id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<OrganizationResponse> updateOrganization(
            @PathVariable Long id,
            @RequestBody UpdateOrgRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.updateOrganization(
                user, id, request.name(), request.allowedEmbedDomains()));
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<List<OrganizationMemberResponse>> listMembers(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.listMembers(user, id));
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<OrganizationMemberResponse> addMember(
            @PathVariable Long id,
            @RequestBody AddMemberRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.addMemberByEmail(
                user, id, request.email(), request.role()));
    }

    @PutMapping("/{id}/members/{memberId}")
    public ResponseEntity<OrganizationMemberResponse> updateMemberRole(
            @PathVariable Long id,
            @PathVariable Long memberId,
            @RequestBody UpdateRoleRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.updateMemberRole(user, id, memberId, request.role()));
    }

    @DeleteMapping("/{id}/members/{memberId}")
    public ResponseEntity<Map<String, String>> removeMember(
            @PathVariable Long id,
            @PathVariable Long memberId,
            @AuthenticationPrincipal User user) {
        organizationService.removeMember(user, id, memberId);
        return ResponseEntity.ok(Map.of("message", "Member removed"));
    }

    @PostMapping("/{id}/invites")
    public ResponseEntity<OrganizationInviteResponse> createInvite(
            @PathVariable Long id,
            @RequestBody(required = false) CreateInviteRequest request,
            @AuthenticationPrincipal User user) {
        OrgRole role = request != null ? request.role() : OrgRole.EDITOR;
        return ResponseEntity.ok(organizationService.createInvite(user, id, role));
    }

    @GetMapping("/{id}/invites")
    public ResponseEntity<List<OrganizationInviteResponse>> listInvites(
            @PathVariable Long id,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.listInvites(user, id));
    }

    @GetMapping("/invites/{token}")
    public ResponseEntity<OrganizationInviteResponse> getInvite(@PathVariable String token) {
        return ResponseEntity.ok(organizationService.getInviteByToken(token));
    }

    @PostMapping("/invites/{token}/accept")
    public ResponseEntity<OrganizationResponse> acceptInvite(
            @PathVariable String token,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(organizationService.acceptInvite(user, token));
    }
}
