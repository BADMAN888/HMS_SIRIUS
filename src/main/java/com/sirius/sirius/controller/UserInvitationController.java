package com.sirius.sirius.controller;

import com.sirius.sirius.dto.UserInvitationAcceptRequest;
import com.sirius.sirius.dto.UserInvitationRequest;
import com.sirius.sirius.dto.UserInvitationResponse;
import com.sirius.sirius.service.auth.UserInvitationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Validated
public class UserInvitationController {
    private final UserInvitationService invitationService;

    @GetMapping("/api/hotels/{hotelId}/invitations")
    @PreAuthorize("@hotelAccess.canManageHotelUsers(#hotelId)")
    public List<UserInvitationResponse> list(@PathVariable @Positive Long hotelId) {
        return invitationService.list(hotelId);
    }

    @PostMapping("/api/hotels/{hotelId}/invitations")
    @PreAuthorize("@hotelAccess.canManageHotelUsers(#hotelId)")
    public ResponseEntity<UserInvitationResponse> invite(@PathVariable @Positive Long hotelId,
                                                         @Valid @RequestBody UserInvitationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invitationService.invite(hotelId, request));
    }

    @PostMapping("/auth/invitations/accept")
    public ResponseEntity<Void> accept(@Valid @RequestBody UserInvitationAcceptRequest request) {
        invitationService.accept(request);
        return ResponseEntity.noContent().build();
    }
}