package com.drivegreener.drive_greener_be.reservation.service;

import jakarta.servlet.http.HttpSessionEvent;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.util.HttpSessionMutexListener;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservationOwnerSessionTest {
    @Test
    void givesConcurrentRequestsForAnExistingSessionTheSameOwner() throws Exception {
        var owners = new ReservationOwnerSession();
        var session = new MockHttpSession();
        new HttpSessionMutexListener().sessionCreated(new HttpSessionEvent(session));
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return owners.getOrCreateOwner(session);
            });
            var second = workers.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return owners.getOrCreateOwner(session);
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            var owner = first.get(5, TimeUnit.SECONDS);
            assertEquals(owner, second.get(5, TimeUnit.SECONDS));
            assertEquals(owner, owners.getOrCreateOwner(session));
            assertNotEquals(owner, owners.getOrCreateOwner(new MockHttpSession()));
        } finally {
            workers.shutdownNow();
        }
    }
}
