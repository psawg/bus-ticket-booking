package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Notification;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.NotificationService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
public class NotificationGraphQlController {

    private final NotificationService notificationService;
    private final CurrentUser currentUser;

    public NotificationGraphQlController(NotificationService notificationService, CurrentUser currentUser) {
        this.notificationService = notificationService;
        this.currentUser = currentUser;
    }

    @QueryMapping
    public NotificationService.NotificationPage notifications() {
        return notificationService.forUser(currentUser.requireLogin().getId());
    }

    @MutationMapping
    public Notification markNotificationRead(@Argument Long id) {
        return notificationService.markRead(id, currentUser.requireLogin().getId());
    }

    @MutationMapping
    public boolean markAllNotificationsRead() {
        return notificationService.markAllRead(currentUser.requireLogin().getId());
    }
}
