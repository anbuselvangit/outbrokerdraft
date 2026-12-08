package com.outbroker.controller;

import com.outbroker.common.ApiExceptions;
import com.outbroker.common.ApiResponse;
import com.outbroker.dto.VerificationDtos;
import com.outbroker.entity.Notification;
import com.outbroker.repository.NotificationRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated customer notification endpoints for verification approvals, rejections, and listing updates.
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class CustomerNotificationController {

    private final NotificationRepository notificationRepository;

    public CustomerNotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<VerificationDtos.CustomerNotificationDto>>> getNotifications(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        List<VerificationDtos.CustomerNotificationDto> items = notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(CustomerNotificationController::toDto)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok("Notifications retrieved.", items));
    }

    @PatchMapping("/{notificationId}/read")
    @Transactional
    public ResponseEntity<ApiResponse<VerificationDtos.CustomerNotificationDto>> markAsRead(
            @PathVariable Long notificationId,
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("Notification not found."));

        if (!notification.getUserId().equals(userId)) {
            throw new ApiExceptions.ForbiddenOperationException("You can only modify your own notifications.");
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.saveAndFlush(notification);
        }

        return ResponseEntity.ok(ApiResponse.ok("Notification marked as read.", toDto(notification)));
    }

    private static VerificationDtos.CustomerNotificationDto toDto(Notification n) {
        return new VerificationDtos.CustomerNotificationDto(
                n.getId(),
                n.getTitle(),
                n.getBody(),
                n.getType(),
                n.getRelatedPropertyId(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}
