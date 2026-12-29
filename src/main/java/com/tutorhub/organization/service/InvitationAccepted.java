package com.tutorhub.organization.service;

import com.tutorhub.auth.entity.User;
import com.tutorhub.organization.entity.Invitation;

/** Published inside the accepting transaction, so a failing listener cancels the acceptance. */
public record InvitationAccepted(Invitation invitation, User user) {
}
