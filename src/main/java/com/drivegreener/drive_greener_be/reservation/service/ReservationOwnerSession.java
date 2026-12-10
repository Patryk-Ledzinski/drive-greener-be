package com.drivegreener.drive_greener_be.reservation.service;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.util.UUID;

@Component
public class ReservationOwnerSession {
    private static final String OWNER_ATTRIBUTE = ReservationOwnerSession.class.getName() + ".ownerId";

    public UUID getOrCreateOwner(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            UUID ownerId = (UUID) session.getAttribute(OWNER_ATTRIBUTE);
            if (ownerId == null) {
                ownerId = UUID.randomUUID();
                session.setAttribute(OWNER_ATTRIBUTE, ownerId);
            }
            return ownerId;
        }
    }
}
