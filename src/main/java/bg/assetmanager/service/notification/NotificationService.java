package bg.assetmanager.service.notification;

import bg.assetmanager.domain.notification.Notification;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.notification.NotificationRepository;
import bg.assetmanager.web.dto.notification.NotificationDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repo;

    @Transactional
    public void send(User user, String title, String message) {
        repo.save(Notification.builder()
            .user(user)
            .title(title)
            .message(message)
            .build());
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> listMine(User actor) {
        return repo.findByUserIdOrderByCreatedAtDesc(actor.getId())
            .stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public long countUnread(User actor) {
        return repo.countByUserIdAndReadFalse(actor.getId());
    }

    @Transactional
    public void markRead(Long id, User actor) {
        int updated = repo.markRead(id, actor.getId());
        if (updated == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @Transactional
    public void markAllRead(User actor) {
        repo.markAllRead(actor.getId());
    }

    private NotificationDto toDto(Notification n) {
        return new NotificationDto(n.getId(), n.getTitle(), n.getMessage(), n.isRead(), n.getCreatedAt());
    }
}
