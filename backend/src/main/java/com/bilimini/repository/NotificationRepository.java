package com.bilimini.repository;

import com.bilimini.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    @Override
    @EntityGraph(attributePaths = {"actor"})
    Page<Notification> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"actor"})
    Page<Notification> findByReceiverId(Long receiverId, Pageable pageable);

    long countByReceiverIdAndIsRead(Long receiverId, Boolean isRead);

    Optional<Notification> findByIdAndReceiverId(Long id, Long receiverId);

    @Modifying(flushAutomatically = true)
    @Query("update Notification n set n.isRead = true where n.receiver.id = :receiverId and n.isRead = false")
    void markAllRead(@Param("receiverId") Long receiverId);
}
